use std::collections::VecDeque;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU32, AtomicU64, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use rusqlite::{OptionalExtension as _, params};
use serde::{Deserialize, Serialize};

use crate::SonoraError;
use crate::equalizer::{
    Curve, Edit, EqualizerWriter, FREQUENCY_RANGE, Filter, FilterStage, GAIN_RANGE, Kind, Limiter,
    MAX_FILTERS, PREAMP_RANGE, Preamp, Preset, Response, Tone, Width, apo,
};
use crate::spectrum::{Analyzer, Listening, Probe, Spectrum, Tap, Watch};

const STATE_KEY: &str = "equalizer_state";
const DEFAULT_RATE: u32 = 48_000;
const UNDO_LIMIT: usize = 50;
const GRAPH_LOW_HZ: f64 = 20.0;
const GRAPH_HIGH_HZ: f64 = 20_000.0;
const GRAPH_POINTS: usize = 256;
const SKETCH_POINTS: usize = 48;
const GAIN_SPANS: [f32; 5] = [6.0, 9.0, 12.0, 18.0, 24.0];
const HEADROOM_DB: f32 = 1.5;
const FREQUENCY_FIGURES: i32 = 3;

const TARGET_LUFS: f32 = -14.0;
const REPLAYGAIN_LUFS: f32 = -18.0;
const BOOST_CAP: f32 = 4.0;
const RAMP_SECS: f64 = 0.025;

const METER_FLOOR: f32 = -60.0;
const METER_FALL: f32 = 24.0;
const METER_PEAK_HOLD: Duration = Duration::from_millis(1500);
const METER_HOLD: Duration = Duration::from_secs(2);
const METER_STEP: f32 = 0.5;
const OVERLOAD_HOLD: Duration = Duration::from_secs(2);
const OVERLOAD_REFRESH: Duration = Duration::from_secs(1);
const OVERLOAD_SETTLE: Duration = Duration::from_millis(250);
const OVERLOAD_MARGIN: f64 = 0.5;
const OVERLOAD_EPSILON: f64 = 1e-6;

pub const PCM_16BIT: u32 = 1;
pub const PCM_FLOAT: u32 = 2;
pub const PCM_24BIT: u32 = 3;
pub const PCM_32BIT: u32 = 4;

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqFilterRecord {
    pub kind_id: String,
    pub frequency: f64,
    pub gain: f64,
    pub width_value: f64,
    pub is_octaves: bool,
    pub enabled: bool,
    pub has_gain: bool,
    pub allows_octaves: bool,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqResponsePoint {
    pub frequency: f64,
    pub db: f64,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqGraphNode {
    pub index: u32,
    pub frequency: f64,
    pub position_db: f64,
    pub readout_db: f64,
    pub gain_adjustable: bool,
    pub enabled: bool,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqPresetItem {
    pub id: String,
    pub sketch_points: Vec<EqResponsePoint>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqProfileItem {
    pub index: u32,
    pub name: String,
    pub sketch_points: Vec<EqResponsePoint>,
}

#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct EqDeviceRuleItem {
    pub device_id: Option<String>,
    pub device_name: String,
    pub sound_preset_id: Option<String>,
    pub sound_profile_name: Option<String>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqAnalyzerLevel {
    pub frequency: f32,
    pub dbfs: f32,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqSpectrumFrame {
    pub left: Vec<f32>,
    pub right: Vec<f32>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqMeterSnapshot {
    pub level_db: f32,
    pub peak_db: f32,
    pub overload_db: Option<f64>,
    pub overload_fixable: bool,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqLoudnessInfo {
    pub lufs: f32,
    pub peak: Option<f32>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqStateSnapshot {
    pub enabled: bool,
    pub limiter: bool,
    pub advanced: bool,
    pub bass: f64,
    pub treble: f64,
    pub active_profile_index: u32,
    pub active_profile_name: String,
    pub matching_preset_id: Option<String>,
    pub can_undo: bool,
    pub can_redo: bool,
    pub preamp_auto: bool,
    pub manual_preamp_db: f64,
    pub resolved_preamp_db: f64,
    pub sample_rate: u32,
    pub filters: Vec<EqFilterRecord>,
    pub nodes: Vec<EqGraphNode>,
    pub response_points: Vec<EqResponsePoint>,
    pub recommended_span: f32,
    pub profiles: Vec<EqProfileItem>,
    pub normalised: bool,
    pub rules: Vec<EqDeviceRuleItem>,
}

#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct EqImportResult {
    pub state: EqStateSnapshot,
    pub skipped_count: u32,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(untagged)]
enum StoredPreamp {
    Decibels(f64),
    Word(String),
}

impl Default for StoredPreamp {
    fn default() -> Self {
        Self::Word("auto".to_owned())
    }
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(default)]
struct StoredFilter {
    kind: String,
    frequency: f64,
    gain: f64,
    #[serde(skip_serializing_if = "Option::is_none")]
    q: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    octaves: Option<f64>,
    enabled: bool,
}

impl Default for StoredFilter {
    fn default() -> Self {
        Self {
            kind: Kind::Peak.id().to_owned(),
            frequency: 1_000.0,
            gain: 0.0,
            q: Some(1.0),
            octaves: None,
            enabled: true,
        }
    }
}

impl StoredFilter {
    fn of(filter: &Filter) -> Self {
        let (q, octaves) = match filter.width() {
            Width::Q(q) => (Some(q), None),
            Width::Octaves(octaves) => (None, Some(octaves)),
        };
        Self {
            kind: filter.kind().id().to_owned(),
            frequency: filter.frequency(),
            gain: filter.gain(),
            q,
            octaves,
            enabled: filter.enabled(),
        }
    }

    fn parse(&self) -> Option<Filter> {
        let kind = Kind::from_id(&self.kind)?;
        let width = match (self.q, self.octaves) {
            (Some(q), _) => Width::Q(q),
            (None, Some(octaves)) => Width::Octaves(octaves),
            (None, None) => return None,
        };
        Filter::new(kind, self.frequency, self.gain, width, self.enabled).ok()
    }
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
struct StoredProfile {
    name: String,
    preamp: StoredPreamp,
    filters: Vec<StoredFilter>,
}

impl StoredProfile {
    fn of(name: String, curve: &Curve) -> Self {
        let mut profile = Self {
            name,
            preamp: StoredPreamp::default(),
            filters: Vec::new(),
        };
        profile.store(curve);
        profile
    }

    fn store(&mut self, curve: &Curve) {
        self.preamp = match curve.preamp() {
            Preamp::Auto => StoredPreamp::default(),
            Preamp::Manual(db) => StoredPreamp::Decibels(db),
        };
        self.filters = curve.filters().iter().map(StoredFilter::of).collect();
    }

    fn curve(&self) -> Curve {
        let preamp = match self.preamp {
            StoredPreamp::Decibels(db) if PREAMP_RANGE.contains(&db) => Preamp::Manual(db),
            _ => Preamp::Auto,
        };
        let filters = self
            .filters
            .iter()
            .filter_map(StoredFilter::parse)
            .take(MAX_FILTERS)
            .collect();
        Curve::new(preamp, filters).unwrap_or_else(|_| Preset::Flat.curve())
    }
}

#[derive(Clone, Debug, Default, Serialize, Deserialize, PartialEq, Eq)]
#[serde(default)]
struct StoredDeviceRule {
    device_id: Option<String>,
    device_name: String,
    sound_preset_id: Option<String>,
    sound_profile_name: Option<String>,
}

impl StoredDeviceRule {
    fn normalized(
        device_id: Option<String>,
        device_name: String,
        sound_preset_id: Option<String>,
        sound_profile_name: Option<String>,
    ) -> Option<Self> {
        let clean_id = device_id.filter(|id| !id.trim().is_empty());
        let preset = sound_preset_id
            .as_deref()
            .and_then(|id| Preset::ALL.into_iter().find(|p| p.id() == id))
            .map(|p| p.id().to_owned());
        let profile = if preset.is_none() {
            sound_profile_name.filter(|name| !name.trim().is_empty())
        } else {
            None
        };
        if preset.is_none() && profile.is_none() {
            return None;
        }
        Some(Self {
            device_id: clean_id,
            device_name,
            sound_preset_id: preset,
            sound_profile_name: profile,
        })
    }

    fn to_item(&self) -> EqDeviceRuleItem {
        EqDeviceRuleItem {
            device_id: self.device_id.clone(),
            device_name: self.device_name.clone(),
            sound_preset_id: self.sound_preset_id.clone(),
            sound_profile_name: self.sound_profile_name.clone(),
        }
    }
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
struct StoredEqState {
    enabled: bool,
    limiter: bool,
    advanced: bool,
    bass: f64,
    treble: f64,
    active_profile: usize,
    profiles: Vec<StoredProfile>,
    normalised: bool,
    rules: Vec<StoredDeviceRule>,
}

impl StoredEqState {
    fn settle(&mut self) {
        if self.profiles.is_empty() {
            self.profiles
                .push(StoredProfile::of(String::new(), &Preset::Flat.curve()));
        }
        self.active_profile = self.active_profile.min(self.profiles.len() - 1);
        let tone = Tone::new(self.bass, self.treble);
        self.bass = tone.bass();
        self.treble = tone.treble();
        let mut specific = Vec::new();
        let mut other: Option<StoredDeviceRule> = None;
        for rule in std::mem::take(&mut self.rules) {
            let Some(clean) = StoredDeviceRule::normalized(
                rule.device_id,
                rule.device_name,
                rule.sound_preset_id,
                rule.sound_profile_name,
            ) else {
                continue;
            };
            if clean.device_id.is_some() {
                if !specific
                    .iter()
                    .any(|r: &StoredDeviceRule| r.device_id == clean.device_id)
                {
                    specific.push(clean);
                }
            } else if other.is_none() {
                other = Some(clean);
            }
        }
        if let Some(other_rule) = other {
            specific.push(other_rule);
        }
        self.rules = specific;
    }
}

struct EqStore {
    data_dir: Option<PathBuf>,
    writer: EqualizerWriter,
    advanced: bool,
    profiles: Vec<StoredProfile>,
    active_profile: usize,
    undo: Vec<Curve>,
    redo: Vec<Curve>,
    sample_rate: u32,
    normalised: bool,
    rules: Vec<StoredDeviceRule>,
    current_output_id: Option<String>,
}

impl EqStore {
    fn new(data_dir: Option<&str>) -> Self {
        let mut stored = data_dir
            .filter(|d| !d.is_empty())
            .and_then(load_stored_state)
            .unwrap_or_default();
        stored.settle();
        let curve = stored.profiles[stored.active_profile].curve();
        let mut writer = EqualizerWriter::new(stored.enabled, curve);
        writer.set_limiter(stored.limiter);
        writer.set_tone(Tone::new(stored.bass, stored.treble), Edit::Replace);
        Self {
            data_dir: data_dir.filter(|d| !d.is_empty()).map(PathBuf::from),
            writer,
            advanced: stored.advanced,
            profiles: stored.profiles,
            active_profile: stored.active_profile,
            undo: Vec::new(),
            redo: Vec::new(),
            sample_rate: DEFAULT_RATE,
            normalised: stored.normalised,
            rules: stored.rules,
            current_output_id: None,
        }
    }

    fn ensure_data_dir(&mut self, data_dir: &str) -> Option<bool> {
        if self.data_dir.is_none() && !data_dir.is_empty() {
            let mut loaded_norm = None;
            if let Some(mut stored) = load_stored_state(data_dir) {
                stored.settle();
                let curve = stored.profiles[stored.active_profile].curve();
                self.writer.set_curve(curve, Edit::Replace);
                self.writer
                    .set_tone(Tone::new(stored.bass, stored.treble), Edit::Replace);
                self.writer.set_limiter(stored.limiter);
                self.writer.set_enabled(stored.enabled);
                self.advanced = stored.advanced;
                self.profiles = stored.profiles;
                self.active_profile = stored.active_profile;
                self.normalised = stored.normalised;
                self.rules = stored.rules;
                self.undo.clear();
                self.redo.clear();
                loaded_norm = Some(stored.normalised);
            }
            self.data_dir = Some(PathBuf::from(data_dir));
            return loaded_norm;
        }
        None
    }

    fn persist(&self) {
        let Some(dir) = self.data_dir.as_ref() else {
            return;
        };
        let state = StoredEqState {
            enabled: self.writer.enabled(),
            limiter: self.writer.limiter(),
            advanced: self.advanced,
            bass: self.writer.tone().bass(),
            treble: self.writer.tone().treble(),
            active_profile: self.active_profile,
            profiles: self.profiles.clone(),
            normalised: self.normalised,
            rules: self.rules.clone(),
        };
        if let Ok(conn) = crate::open_database(&dir.to_string_lossy())
            && let Ok(json) = serde_json::to_string(&state)
        {
            let _ = conn.execute(
                "INSERT INTO app_state (key, value) VALUES (?1, ?2)
                 ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                params![STATE_KEY, json],
            );
        }
    }

    fn record_undo(&mut self, curve: &Curve) {
        if self.undo.len() == UNDO_LIMIT {
            self.undo.remove(0);
        }
        self.undo.push(curve.clone());
        self.redo.clear();
    }

    fn sync_active_profile(&mut self) {
        let curve = self.writer.curve().clone();
        if let Some(profile) = self.profiles.get_mut(self.active_profile) {
            profile.store(&curve);
        }
    }

    fn apply_curve(&mut self, curve: Curve, edit: Edit, record_history: bool, persist: bool) {
        if curve != *self.writer.curve() {
            if record_history {
                let prev = self.writer.curve().clone();
                self.record_undo(&prev);
            }
            self.writer.set_curve(curve, edit);
            self.sync_active_profile();
        }
        if persist {
            self.persist();
        }
    }

    fn scratch_index(&self) -> Option<usize> {
        self.profiles.iter().position(|p| p.name.is_empty())
    }

    fn free_profile_name(&self, name: &str, except: Option<usize>) -> String {
        let taken = |candidate: &str| {
            self.profiles
                .iter()
                .enumerate()
                .any(|(i, p)| Some(i) != except && p.name == candidate)
        };
        (1..)
            .map(|n| match n {
                1 => name.to_owned(),
                n => format!("{name} {n}"),
            })
            .find(|c| !taken(c))
            .unwrap_or_else(|| name.to_owned())
    }

    fn set_enabled(&mut self, enabled: bool) -> EqStateSnapshot {
        self.writer.set_enabled(enabled);
        self.persist();
        self.snapshot()
    }

    fn set_advanced(&mut self, advanced: bool) -> EqStateSnapshot {
        self.advanced = advanced;
        self.persist();
        self.snapshot()
    }

    fn set_tone(&mut self, bass: f64, treble: f64, glide: bool, persist: bool) -> EqStateSnapshot {
        let tone = Tone::new(bass, treble);
        let edit = if glide { Edit::Glide } else { Edit::Replace };
        self.writer.set_tone(tone, edit);
        if !tone.is_flat() && !self.writer.enabled() {
            self.writer.set_enabled(true);
        }
        if persist {
            self.persist();
        }
        self.snapshot()
    }

    fn load_preset_curve(&mut self, preset: Preset) {
        let curve = preset.curve();
        match self.scratch_index() {
            Some(idx) if idx == self.active_profile => {
                self.apply_curve(curve, Edit::Replace, true, false);
            }
            Some(idx) => {
                self.active_profile = idx;
                self.undo.clear();
                self.redo.clear();
                self.writer.set_curve(curve, Edit::Replace);
                self.sync_active_profile();
            }
            None => {
                self.active_profile = self.profiles.len();
                self.profiles.push(StoredProfile::of(String::new(), &curve));
                self.undo.clear();
                self.redo.clear();
                self.writer.set_curve(curve, Edit::Replace);
            }
        }
    }

    fn select_preset(&mut self, preset_id: &str) -> EqStateSnapshot {
        let Some(preset) = Preset::ALL.into_iter().find(|p| p.id() == preset_id) else {
            return self.snapshot();
        };
        self.load_preset_curve(preset);
        if !self.writer.enabled() {
            self.writer.set_enabled(true);
        }
        self.persist();
        self.snapshot()
    }

    fn select_profile(&mut self, index: usize) -> EqStateSnapshot {
        if let Some(profile) = self.profiles.get(index) {
            if self.active_profile != index {
                self.active_profile = index;
                self.undo.clear();
                self.redo.clear();
                let curve = profile.curve();
                self.writer.set_curve(curve, Edit::Replace);
            }
            if !self.writer.enabled() {
                self.writer.set_enabled(true);
            }
            self.persist();
        }
        self.snapshot()
    }

    fn save_profile_as(&mut self, name: &str) -> EqStateSnapshot {
        let trimmed = name.trim();
        let base = if trimmed.is_empty() {
            "Profile"
        } else {
            trimmed
        };
        let unique = self.free_profile_name(base, None);
        let curve = self.writer.curve().clone();
        if let Some(scratch) = self.scratch_index()
            && scratch == self.active_profile
        {
            self.profiles[scratch].store(&Preset::Flat.curve());
        }
        self.active_profile = self.profiles.len();
        self.profiles.push(StoredProfile::of(unique, &curve));
        self.undo.clear();
        self.redo.clear();
        self.persist();
        self.snapshot()
    }

    fn rename_profile(&mut self, index: usize, name: &str) -> EqStateSnapshot {
        let trimmed = name.trim();
        if trimmed.is_empty() || index >= self.profiles.len() {
            return self.snapshot();
        }
        let unique = self.free_profile_name(trimmed, Some(index));
        let old = std::mem::replace(&mut self.profiles[index].name, unique.clone());
        if !old.is_empty() {
            for rule in &mut self.rules {
                if rule.sound_profile_name.as_deref() == Some(&old) {
                    rule.sound_profile_name = Some(unique.clone());
                }
            }
        }
        self.persist();
        self.snapshot()
    }

    fn delete_profile(&mut self, index: usize) -> EqStateSnapshot {
        if self.profiles.len() < 2 || index >= self.profiles.len() {
            return self.snapshot();
        }
        let was_active = index == self.active_profile;
        let removed = self.profiles.remove(index);
        if !removed.name.is_empty() {
            self.rules
                .retain(|rule| rule.sound_profile_name.as_deref() != Some(&removed.name));
        }
        if index < self.active_profile {
            self.active_profile -= 1;
        }
        self.active_profile = self.active_profile.min(self.profiles.len() - 1);
        self.undo.clear();
        self.redo.clear();
        let curve = self.profiles[self.active_profile].curve();
        self.writer.set_curve(curve, Edit::Replace);
        if was_active
            && let Some(id) = self.current_output_id.clone()
            && let Some(rule) = self.rule_for_output(&id).cloned()
        {
            self.load_rule_sound(&rule, false);
        }
        self.persist();
        self.snapshot()
    }

    fn set_limiter(&mut self, enabled: bool) -> EqStateSnapshot {
        self.writer.set_limiter(enabled);
        self.persist();
        self.snapshot()
    }

    fn set_preamp(&mut self, auto: bool, manual_db: f64) -> Result<EqStateSnapshot, SonoraError> {
        let preamp = match auto {
            true => Preamp::Auto,
            false => Preamp::Manual(manual_db),
        };
        let curve = Curve::new(preamp, self.writer.curve().filters().to_vec()).map_err(|e| {
            SonoraError::Parse {
                reason: e.to_string(),
            }
        })?;
        self.apply_curve(curve, Edit::Replace, true, true);
        Ok(self.snapshot())
    }

    fn add_filter(
        &mut self,
        kind_id: &str,
        frequency: f64,
        gain: f64,
        width_value: f64,
        is_octaves: bool,
    ) -> Result<EqStateSnapshot, SonoraError> {
        let kind = Kind::from_id(kind_id).ok_or_else(|| SonoraError::Parse {
            reason: format!("unknown filter kind: {kind_id}"),
        })?;
        let width = match is_octaves {
            true => Width::Octaves(width_value),
            false => Width::Q(width_value),
        };
        let filter =
            Filter::new(kind, frequency, gain, width, true).map_err(|e| SonoraError::Parse {
                reason: e.to_string(),
            })?;
        let mut filters = self.writer.curve().filters().to_vec();
        filters.push(filter);
        let curve =
            Curve::new(self.writer.curve().preamp(), filters).map_err(|e| SonoraError::Parse {
                reason: e.to_string(),
            })?;
        self.apply_curve(curve, Edit::Replace, true, true);
        Ok(self.snapshot())
    }

    #[allow(clippy::too_many_arguments)]
    fn update_filter(
        &mut self,
        index: usize,
        kind_id: &str,
        frequency: f64,
        gain: f64,
        width_value: f64,
        is_octaves: bool,
        enabled: bool,
        glide: bool,
        persist: bool,
        record_history: bool,
    ) -> Result<EqStateSnapshot, SonoraError> {
        let kind = Kind::from_id(kind_id).ok_or_else(|| SonoraError::Parse {
            reason: format!("unknown filter kind: {kind_id}"),
        })?;
        let width = match is_octaves {
            true => Width::Octaves(width_value),
            false => Width::Q(width_value),
        };
        let current_curve = self.writer.curve().clone();
        if index >= current_curve.filters().len() {
            return Err(SonoraError::Parse {
                reason: format!("filter index {index} out of range"),
            });
        }
        let prev = current_curve.filters()[index];
        let next = if prev.kind() != kind && prev.width() == width {
            let base = Filter::new(prev.kind(), frequency, gain, width, enabled).map_err(|e| {
                SonoraError::Parse {
                    reason: e.to_string(),
                }
            })?;
            base.with_kind(kind)
        } else {
            Filter::new(kind, frequency, gain, width, enabled).map_err(|e| SonoraError::Parse {
                reason: e.to_string(),
            })?
        };
        let mut filters = current_curve.filters().to_vec();
        filters[index] = next;
        let curve =
            Curve::new(current_curve.preamp(), filters).map_err(|e| SonoraError::Parse {
                reason: e.to_string(),
            })?;
        let edit = if glide { Edit::Glide } else { Edit::Replace };
        self.apply_curve(curve, edit, record_history, persist);
        Ok(self.snapshot())
    }

    fn move_graph_node(
        &mut self,
        index: usize,
        frequency_hz: f64,
        target_db: f64,
        span: f32,
        record_history: bool,
        persist: bool,
    ) -> Result<EqStateSnapshot, SonoraError> {
        let current_curve = self.writer.curve().clone();
        if index >= current_curve.filters().len() {
            return Err(SonoraError::Parse {
                reason: format!("filter index {index} out of range"),
            });
        }
        let filter = current_curve.filters()[index];
        let frequency = placed_frequency(frequency_hz);
        let tone_response = self.writer.tone().response(self.sample_rate);
        let gain = if filter.kind().has_gain() {
            let lift = filter_lift(filter.kind());
            let own = target_db - tone_response.db(frequency);
            placed_gain(own / lift, f64::from(span))
        } else {
            filter.gain()
        };
        let updated = Filter::new(
            filter.kind(),
            frequency,
            gain,
            filter.width(),
            filter.enabled(),
        )
        .map_err(|e| SonoraError::Parse {
            reason: e.to_string(),
        })?;
        let mut filters = current_curve.filters().to_vec();
        filters[index] = updated;
        let curve =
            Curve::new(current_curve.preamp(), filters).map_err(|e| SonoraError::Parse {
                reason: e.to_string(),
            })?;
        self.apply_curve(curve, Edit::Glide, record_history, persist);
        Ok(self.snapshot())
    }

    fn remove_filter(&mut self, index: usize) -> EqStateSnapshot {
        let current = self.writer.curve();
        if index < current.filters().len() {
            let mut filters = current.filters().to_vec();
            filters.remove(index);
            if let Ok(curve) = Curve::new(current.preamp(), filters) {
                self.apply_curve(curve, Edit::Replace, true, true);
            }
        }
        self.snapshot()
    }

    fn undo(&mut self) -> EqStateSnapshot {
        if let Some(curve) = self.undo.pop() {
            self.redo.push(self.writer.curve().clone());
            self.writer.set_curve(curve, Edit::Replace);
            self.sync_active_profile();
            self.persist();
        }
        self.snapshot()
    }

    fn redo(&mut self) -> EqStateSnapshot {
        if let Some(curve) = self.redo.pop() {
            self.undo.push(self.writer.curve().clone());
            self.writer.set_curve(curve, Edit::Replace);
            self.sync_active_profile();
            self.persist();
        }
        self.snapshot()
    }

    fn import_apo(&mut self, name: &str, text: &str) -> Result<EqImportResult, SonoraError> {
        let parsed = apo::parse(text).map_err(|refused| {
            let reason = match refused {
                apo::Refused::TooLarge => "import-too-large".to_owned(),
                apo::Refused::TooMany(n) => format!("import-too-many:{n}"),
                apo::Refused::Nothing(_) => "import-nothing".to_owned(),
            };
            SonoraError::Parse { reason }
        })?;
        let skipped_count = parsed.skipped.len() as u32;
        let trimmed = name.trim();
        let base = if trimmed.is_empty() {
            "Imported"
        } else {
            trimmed
        };
        let unique = self.free_profile_name(base, None);
        self.active_profile = self.profiles.len();
        self.profiles.push(StoredProfile::of(unique, &parsed.curve));
        self.undo.clear();
        self.redo.clear();
        self.writer.set_curve(parsed.curve, Edit::Replace);
        if !self.writer.enabled() {
            self.writer.set_enabled(true);
        }
        self.persist();
        Ok(EqImportResult {
            state: self.snapshot(),
            skipped_count,
        })
    }

    fn export_apo(&self) -> String {
        apo::export(self.writer.curve())
    }

    fn rule_for_output(&self, id: &str) -> Option<&StoredDeviceRule> {
        self.rules
            .iter()
            .find(|r| r.device_id.as_deref() == Some(id))
            .or_else(|| self.rules.iter().find(|r| r.device_id.is_none()))
    }

    fn load_rule_sound(&mut self, rule: &StoredDeviceRule, enable: bool) -> bool {
        if let Some(preset_id) = rule.sound_preset_id.as_deref()
            && let Some(preset) = Preset::ALL.into_iter().find(|p| p.id() == preset_id)
        {
            let curve = preset.curve();
            if let Some(scratch) = self.scratch_index() {
                if self.active_profile != scratch {
                    self.active_profile = scratch;
                    self.undo.clear();
                    self.redo.clear();
                }
                self.writer.set_curve(curve, Edit::Replace);
                self.sync_active_profile();
            } else {
                self.active_profile = self.profiles.len();
                self.profiles.push(StoredProfile::of(String::new(), &curve));
                self.undo.clear();
                self.redo.clear();
                self.writer.set_curve(curve, Edit::Replace);
            }
            if enable && !self.writer.enabled() {
                self.writer.set_enabled(true);
            }
            return true;
        }
        if let Some(name) = rule.sound_profile_name.as_deref()
            && let Some(index) = self
                .profiles
                .iter()
                .position(|p| !p.name.is_empty() && p.name == name)
        {
            if self.active_profile != index {
                self.active_profile = index;
                self.undo.clear();
                self.redo.clear();
                let curve = self.profiles[index].curve();
                self.writer.set_curve(curve, Edit::Replace);
            }
            if enable && !self.writer.enabled() {
                self.writer.set_enabled(true);
            }
            return true;
        }
        false
    }

    fn set_device_rule(
        &mut self,
        device_id: Option<String>,
        device_name: String,
        sound_preset_id: Option<String>,
        sound_profile_name: Option<String>,
    ) -> EqStateSnapshot {
        let Some(rule) = StoredDeviceRule::normalized(
            device_id,
            device_name,
            sound_preset_id,
            sound_profile_name,
        ) else {
            return self.snapshot();
        };
        if let Some(ref prof_name) = rule.sound_profile_name
            && !self
                .profiles
                .iter()
                .any(|p| !p.name.is_empty() && p.name == *prof_name)
        {
            return self.snapshot();
        }
        let key = rule.device_id.clone();
        if let Some(held) = self.rules.iter_mut().find(|r| r.device_id == key) {
            *held = rule;
        } else {
            let at = self
                .rules
                .iter()
                .position(|r| r.device_id.is_none())
                .unwrap_or(self.rules.len());
            self.rules.insert(at, rule);
        }
        if let Some(output_id) = self.current_output_id.clone()
            && let Some(governing) = self.rule_for_output(&output_id).cloned()
            && governing.device_id == key
        {
            self.load_rule_sound(&governing, true);
        }
        self.persist();
        self.snapshot()
    }

    fn remove_device_rule(&mut self, device_id: Option<String>) -> EqStateSnapshot {
        let key = device_id.filter(|id| !id.trim().is_empty());
        let before = self.rules.len();
        self.rules.retain(|r| r.device_id != key);
        if self.rules.len() < before {
            self.persist();
        }
        self.snapshot()
    }

    fn on_output_device_changed(&mut self, device_id: &str) -> Option<EqStateSnapshot> {
        if device_id.trim().is_empty() || self.current_output_id.as_deref() == Some(device_id) {
            return None;
        }
        self.current_output_id = Some(device_id.to_owned());
        let rule = self.rule_for_output(device_id).cloned()?;
        if !self.load_rule_sound(&rule, true) {
            return None;
        }
        self.persist();
        Some(self.snapshot())
    }

    fn set_normalised(&mut self, normalised: bool) -> EqStateSnapshot {
        self.normalised = normalised;
        self.persist();
        self.snapshot()
    }

    fn snapshot(&self) -> EqStateSnapshot {
        let curve = self.writer.curve();
        let played = self.writer.played();
        let tone = self.writer.tone();
        let rate = self.sample_rate.max(8_000);
        let played_response = played.response(rate);
        let tone_response = tone.response(rate);
        let response_points = sample_curve(played, &played_response, rate, GRAPH_POINTS);
        let resolved_preamp_db = self.writer.preamp_db();
        let (preamp_auto, manual_preamp_db) = match curve.preamp() {
            Preamp::Auto => (true, resolved_preamp_db),
            Preamp::Manual(db) => (false, db),
        };
        let nodes: Vec<EqGraphNode> = curve
            .filters()
            .iter()
            .enumerate()
            .map(|(i, filter)| {
                let (readout_db, position_db) = match filter.kind().has_gain() {
                    true => (
                        filter.gain(),
                        filter.gain() * filter_lift(filter.kind())
                            + tone_response.db(filter.frequency()),
                    ),
                    false => {
                        let gain = plotted_db(played_response.db(filter.frequency()));
                        (gain, gain)
                    }
                };
                EqGraphNode {
                    index: i as u32,
                    frequency: filter.frequency(),
                    position_db: plotted_db(position_db),
                    readout_db: plotted_db(readout_db),
                    gain_adjustable: filter.kind().has_gain(),
                    enabled: self.writer.enabled() && filter.enabled(),
                }
            })
            .collect();
        let mut reach =
            curve_reach(played, rate, &response_points).max(resolved_preamp_db.abs() as f32);
        for node in &nodes {
            if node.gain_adjustable {
                reach = reach.max(node.position_db.abs() as f32);
            }
        }
        let recommended_span = fitted_span(reach);
        let filters = curve
            .filters()
            .iter()
            .map(|filter| {
                let (width_value, is_octaves) = match filter.width() {
                    Width::Q(q) => (q, false),
                    Width::Octaves(octaves) => (octaves, true),
                };
                EqFilterRecord {
                    kind_id: filter.kind().id().to_owned(),
                    frequency: filter.frequency(),
                    gain: filter.gain(),
                    width_value,
                    is_octaves,
                    enabled: filter.enabled(),
                    has_gain: filter.kind().has_gain(),
                    allows_octaves: !matches!(filter.kind(), Kind::LowShelf | Kind::HighShelf),
                }
            })
            .collect();
        let profiles = self
            .profiles
            .iter()
            .enumerate()
            .map(|(index, profile)| {
                let c = profile.curve();
                let resp = c.response(DEFAULT_RATE);
                EqProfileItem {
                    index: index as u32,
                    name: profile.name.clone(),
                    sketch_points: sample_curve(&c, &resp, DEFAULT_RATE, SKETCH_POINTS),
                }
            })
            .collect();
        EqStateSnapshot {
            enabled: self.writer.enabled(),
            limiter: self.writer.limiter(),
            advanced: self.advanced,
            bass: tone.bass(),
            treble: tone.treble(),
            active_profile_index: self.active_profile as u32,
            active_profile_name: self
                .profiles
                .get(self.active_profile)
                .map_or_else(String::new, |p| p.name.clone()),
            matching_preset_id: Preset::matching(curve).map(|p| p.id().to_owned()),
            can_undo: !self.undo.is_empty(),
            can_redo: !self.redo.is_empty(),
            preamp_auto,
            manual_preamp_db,
            resolved_preamp_db,
            sample_rate: rate,
            filters,
            nodes,
            response_points,
            recommended_span,
            profiles,
            normalised: self.normalised,
            rules: self.rules.iter().map(StoredDeviceRule::to_item).collect(),
        }
    }
}

struct LoudnessControl {
    normalised: AtomicBool,
    has_lufs: AtomicBool,
    lufs_bits: AtomicU32,
    has_peak: AtomicBool,
    peak_bits: AtomicU32,
    generation: AtomicU64,
}

impl LoudnessControl {
    fn new(normalised: bool) -> Self {
        Self {
            normalised: AtomicBool::new(normalised),
            has_lufs: AtomicBool::new(false),
            lufs_bits: AtomicU32::new(0),
            has_peak: AtomicBool::new(false),
            peak_bits: AtomicU32::new(0),
            generation: AtomicU64::new(1),
        }
    }

    fn set_normalised(&self, enabled: bool) {
        self.normalised.store(enabled, Ordering::Relaxed);
        self.generation.fetch_add(1, Ordering::Release);
    }

    fn set_track(&self, lufs: Option<f32>, peak: Option<f32>) {
        match lufs.filter(|v| v.is_finite()) {
            Some(v) => {
                self.lufs_bits.store(v.to_bits(), Ordering::Relaxed);
                self.has_lufs.store(true, Ordering::Relaxed);
            }
            None => {
                self.has_lufs.store(false, Ordering::Relaxed);
            }
        }
        match peak.filter(|v| v.is_finite() && *v > 0.0) {
            Some(p) => {
                self.peak_bits.store(p.to_bits(), Ordering::Relaxed);
                self.has_peak.store(true, Ordering::Relaxed);
            }
            None => {
                self.has_peak.store(false, Ordering::Relaxed);
            }
        }
        self.generation.fetch_add(1, Ordering::Release);
    }

    fn gain(&self) -> f32 {
        if !self.normalised.load(Ordering::Relaxed) || !self.has_lufs.load(Ordering::Relaxed) {
            return 1.0;
        }
        let lufs = f32::from_bits(self.lufs_bits.load(Ordering::Relaxed));
        let peak = if self.has_peak.load(Ordering::Relaxed) {
            Some(f32::from_bits(self.peak_bits.load(Ordering::Relaxed)))
        } else {
            None
        };
        normalisation_gain(true, Some(lufs), peak)
    }
}

fn normalisation_gain(enabled: bool, lufs: Option<f32>, peak: Option<f32>) -> f32 {
    let Some(lufs) = lufs.filter(|v| enabled && v.is_finite()) else {
        return 1.0;
    };
    let wanted = 10f32.powf((TARGET_LUFS - lufs) / 20.0);
    let headroom = peak
        .filter(|p| p.is_finite() && *p > 0.0)
        .map_or(1.0, |p| (1.0 / p).clamp(1.0, BOOST_CAP));
    wanted.min(headroom)
}

#[derive(Default)]
struct OverloadState {
    overs: VecDeque<(Instant, f64)>,
    settling: Option<Instant>,
    shown: Option<(f64, Instant)>,
}

impl OverloadState {
    fn observe(&mut self, peak: f32, now: Instant) {
        self.overs
            .retain(|(seen, _)| now.duration_since(*seen) < OVERLOAD_HOLD);
        let settling = self.settling.is_some_and(|until| now < until);
        if !settling && peak > 1.0 {
            self.overs.push_back((now, 20.0 * f64::from(peak).log10()));
        }
        let worst = self.worst().map(tenth_db);
        self.shown = match (worst, self.shown) {
            (None, _) => None,
            (Some(w), None) => Some((w, now)),
            (Some(w), Some((shown, since)))
                if w != shown && now.duration_since(since) >= OVERLOAD_REFRESH =>
            {
                Some((w, now))
            }
            (Some(_), shown) => shown,
        };
    }

    fn settle(&mut self, now: Instant) {
        self.overs.clear();
        self.shown = None;
        self.settling = Some(now + OVERLOAD_SETTLE);
    }

    fn db(&self) -> Option<f64> {
        self.shown.map(|(db, _)| db)
    }

    fn lowered(&self, preamp_db: f64) -> Option<f64> {
        let target = preamp_db - self.worst()? - OVERLOAD_MARGIN;
        let target = ((target * 10.0 + OVERLOAD_EPSILON).floor() / 10.0).max(*PREAMP_RANGE.start());
        (target < preamp_db).then_some(target)
    }

    fn worst(&self) -> Option<f64> {
        self.overs.iter().map(|(_, db)| *db).reduce(f64::max)
    }
}

struct MonitorState {
    level_db: f32,
    peak_db: f32,
    peaked: Option<Instant>,
    read: Option<Instant>,
    overload: OverloadState,
}

impl Default for MonitorState {
    fn default() -> Self {
        Self {
            level_db: METER_FLOOR,
            peak_db: METER_FLOOR,
            peaked: None,
            read: None,
            overload: OverloadState::default(),
        }
    }
}

impl MonitorState {
    fn observe(&mut self, peak: f32, now: Instant) {
        let fallen = self.read.map_or(0.0, |read| {
            now.duration_since(read).as_secs_f32() * METER_FALL
        });
        self.read = Some(now);
        let heard = stepped_db(20.0 * peak.max(f32::MIN_POSITIVE).log10());
        let level = heard.max(stepped_db(self.level_db - fallen));
        let held = self
            .peaked
            .is_some_and(|peaked| now.duration_since(peaked) < METER_PEAK_HOLD);
        let peak_db = if heard >= self.peak_db {
            self.peaked = Some(now);
            heard
        } else if held {
            self.peak_db
        } else {
            level.max(stepped_db(self.peak_db - fallen))
        };
        self.level_db = level;
        self.peak_db = peak_db;
        self.overload.observe(peak, now);
    }

    fn reset(&mut self) {
        *self = Self::default();
    }
}

fn tenth_db(db: f64) -> f64 {
    (db * 10.0).round() / 10.0
}

fn stepped_db(db: f32) -> f32 {
    ((db / METER_STEP).round() * METER_STEP).max(METER_FLOOR)
}

#[inline]
fn record_meter(meter: &AtomicU32, sample: f32) {
    let abs = sample.abs();
    let bits = abs.to_bits();
    if sample.is_finite() && bits > meter.load(Ordering::Relaxed) {
        meter.fetch_max(bits, Ordering::Relaxed);
    }
}

struct AudioPipeline {
    stage: FilterStage,
    limiter: Limiter,
    probe: Probe,
    tap: Tap,
    meter: Arc<AtomicU32>,
    meter_reads: Arc<AtomicU32>,
    last_meter_reads: u32,
    meter_left: u32,
    meter_hold: u32,
    metering: bool,
    analyzer_watching: Arc<AtomicBool>,
    spectrum_listening: Arc<AtomicBool>,
    eq_enabled: Arc<AtomicBool>,
    audio_active: Arc<AtomicBool>,
    active_lock: Arc<Mutex<()>>,
    probing: bool,
    tapping: bool,
    unscaled: bool,
    prev_eq_enabled: bool,
    eq_cooldown_frames: u32,
    loudness: Arc<LoudnessControl>,
    spectrum_volume: Arc<AtomicU32>,
    norm_current: f32,
    norm_target: f32,
    norm_step: f32,
    norm_frames_left: u32,
    vol_current: f32,
    vol_target: f32,
    vol_step: f32,
    vol_frames_left: u32,
    ramp_frames: u32,
    norm_gen: u64,
    configured: bool,
}

impl AudioPipeline {
    fn configure(&mut self, sample_rate: u32, channels: u16) {
        self.stage.set_format(sample_rate, channels);
        self.limiter.set_format(sample_rate, channels);
        self.probe.format(sample_rate, channels);
        self.tap.format(sample_rate, channels);
        if sample_rate > 0 {
            self.ramp_frames = (RAMP_SECS * f64::from(sample_rate)).round().max(1.0) as u32;
            self.norm_frames_left = self.norm_frames_left.min(self.ramp_frames);
            self.vol_frames_left = self.vol_frames_left.min(self.ramp_frames);
            self.meter_hold = (METER_HOLD.as_secs_f64() * f64::from(sample_rate)) as u32;
            self.meter_left = self.meter_left.min(self.meter_hold);
            self.configured = true;
        }
    }

    fn reset(&mut self) {
        self.stage.reset();
        self.limiter.reset();
        self.norm_current = self.norm_target;
        self.norm_frames_left = 0;
        self.vol_current = self.vol_target;
        self.vol_frames_left = 0;
        self.meter_left = 0;
        self.metering = false;
        self.eq_cooldown_frames = 0;
        self.meter.store(0, Ordering::Relaxed);
    }

    #[inline]
    fn metered(&mut self) -> bool {
        let reads = self.meter_reads.load(Ordering::Relaxed);
        if reads != self.last_meter_reads {
            self.last_meter_reads = reads;
            self.meter_left = self.meter_hold;
        }
        let active = self.meter_left > 0;
        self.meter_left = self.meter_left.saturating_sub(1);
        active
    }

    #[inline]
    fn sync_norm(&mut self) {
        let generation = self.loudness.generation.load(Ordering::Acquire);
        if generation != self.norm_gen {
            self.norm_gen = generation;
            let next_target = self.loudness.gain();
            if next_target.to_bits() != self.norm_target.to_bits() {
                self.norm_target = next_target;
                if self.configured {
                    self.norm_frames_left = self.ramp_frames;
                    self.norm_step =
                        (self.norm_target - self.norm_current) / self.ramp_frames as f32;
                } else {
                    self.norm_current = self.norm_target;
                    self.norm_frames_left = 0;
                }
            }
        }
    }

    #[inline]
    fn needs_processing(&self) -> bool {
        self.eq_enabled.load(Ordering::Acquire)
            || self.prev_eq_enabled
            || self.eq_cooldown_frames > 0
            || self.loudness.normalised.load(Ordering::Acquire)
            || self.norm_frames_left > 0
            || (self.norm_current - 1.0).abs() > 1e-6
            || self.analyzer_watching.load(Ordering::Acquire)
            || self.spectrum_listening.load(Ordering::Acquire)
            || self.meter_left > 0
            || self.meter_reads.load(Ordering::Acquire) != self.last_meter_reads
    }

    fn clear_audio_active_if_idle(&self) {
        if self.audio_active.load(Ordering::Acquire) {
            let _guard = self
                .active_lock
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner);
            if !self.needs_processing() {
                self.audio_active.store(false, Ordering::Release);
            }
        }
    }

    #[inline]
    fn begin_frame(&mut self) {
        let eq_on = self.eq_enabled.load(Ordering::Relaxed);
        if !eq_on && self.prev_eq_enabled {
            self.eq_cooldown_frames = self.ramp_frames.max(2048);
        } else if eq_on {
            self.eq_cooldown_frames = 0;
        }
        self.prev_eq_enabled = eq_on;
        if self.eq_cooldown_frames > 0 {
            self.eq_cooldown_frames -= 1;
        }

        self.stage.begin();
        self.limiter.set(self.stage.limiting());
        self.sync_norm();
        if self.norm_frames_left > 0 {
            self.norm_current += self.norm_step;
            self.norm_frames_left -= 1;
            if self.norm_frames_left == 0 {
                self.norm_current = self.norm_target;
            }
        }

        self.probing = self.analyzer_watching.load(Ordering::Relaxed);
        self.unscaled = self.tap.begin();
        self.tapping = self.spectrum_listening.load(Ordering::Relaxed);
        if self.tapping {
            let requested_vol =
                f32::from_bits(self.spectrum_volume.load(Ordering::Relaxed)).clamp(0.0, 1.0);
            if requested_vol.to_bits() != self.vol_target.to_bits() {
                self.vol_target = requested_vol;
                if self.configured {
                    self.vol_frames_left = self.ramp_frames;
                    self.vol_step = (self.vol_target - self.vol_current) / self.ramp_frames as f32;
                } else {
                    self.vol_current = self.vol_target;
                    self.vol_frames_left = 0;
                }
            }
            if self.vol_frames_left > 0 {
                self.vol_current += self.vol_step;
                self.vol_frames_left -= 1;
                if self.vol_frames_left == 0 {
                    self.vol_current = self.vol_target;
                }
            }
        }
        self.metering = self.metered();
    }

    #[inline]
    fn process_sample(&mut self, channel: usize, raw: f32) -> f32 {
        let ch = channel as u16;
        let normalized = if (self.norm_current - 1.0).abs() > 1e-6 {
            raw * self.norm_current
        } else {
            raw
        };
        if self.probing {
            self.probe.hear(ch, normalized);
        }
        let equalized = self.stage.process(channel, normalized);
        let out = self.limiter.process(channel, equalized);
        if self.metering {
            record_meter(&self.meter, out);
        }
        if self.tapping {
            let heard = if self.unscaled {
                normalized
            } else if (self.vol_current - 1.0).abs() > 1e-6 {
                out * self.vol_current
            } else {
                out
            };
            self.tap.push(ch, heard);
        }
        out
    }
}

struct EqRuntime {
    store: Mutex<EqStore>,
    pipeline: Mutex<AudioPipeline>,
    analyzer: Analyzer,
    spectrum: Spectrum,
    loudness: Arc<LoudnessControl>,
    spectrum_volume: Arc<AtomicU32>,
    meter: Arc<AtomicU32>,
    meter_reads: Arc<AtomicU32>,
    data_dir_ready: AtomicBool,
    configured_sample_rate: AtomicU32,
    eq_enabled: Arc<AtomicBool>,
    analyzer_watching: Arc<AtomicBool>,
    spectrum_listening: Arc<AtomicBool>,
    audio_active: Arc<AtomicBool>,
    active_lock: Arc<Mutex<()>>,
    monitor: Mutex<MonitorState>,
    watch: Mutex<Option<Watch>>,
    listening: Mutex<Option<Listening>>,
}

static EQ_RUNTIME: OnceLock<EqRuntime> = OnceLock::new();

fn refresh_audio_active(rt: &EqRuntime, eq_enabled: bool) {
    let _guard = rt
        .active_lock
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    rt.eq_enabled.store(eq_enabled, Ordering::Release);
    let active = eq_enabled
        || rt.loudness.normalised.load(Ordering::Acquire)
        || rt.analyzer_watching.load(Ordering::Acquire)
        || rt.spectrum_listening.load(Ordering::Acquire);
    if active {
        rt.audio_active.store(true, Ordering::Release);
    }
}

fn runtime(data_dir: &str) -> &'static EqRuntime {
    let rt = EQ_RUNTIME.get_or_init(|| {
        let store = EqStore::new(if data_dir.is_empty() {
            None
        } else {
            Some(data_dir)
        });
        let reader = store.writer.reader();
        let initial_eq = store.writer.enabled();
        let initial_norm = store.normalised;
        let initial_rate = store.sample_rate;
        let initial_dir_ready = !data_dir.is_empty();
        let analyzer = Analyzer::default();
        let spectrum = Spectrum::new();
        let loudness = Arc::new(LoudnessControl::new(initial_norm));
        let norm = loudness.gain();
        let norm_gen = loudness.generation.load(Ordering::Acquire);
        let spectrum_volume = Arc::new(AtomicU32::new(1.0f32.to_bits()));
        let meter = Arc::new(AtomicU32::new(0));
        let meter_reads = Arc::new(AtomicU32::new(0));
        let analyzer_watching = Arc::new(AtomicBool::new(false));
        let spectrum_listening = Arc::new(AtomicBool::new(false));
        let eq_enabled = Arc::new(AtomicBool::new(initial_eq));
        let audio_active = Arc::new(AtomicBool::new(initial_eq || initial_norm));
        let active_lock = Arc::new(Mutex::new(()));
        let pipeline = AudioPipeline {
            stage: FilterStage::new(reader),
            limiter: Limiter::new(),
            probe: analyzer.probe(),
            tap: spectrum.attach(),
            meter: meter.clone(),
            meter_reads: meter_reads.clone(),
            last_meter_reads: 0,
            meter_left: 0,
            meter_hold: (METER_HOLD.as_secs_f64() * f64::from(DEFAULT_RATE)) as u32,
            metering: false,
            analyzer_watching: analyzer_watching.clone(),
            spectrum_listening: spectrum_listening.clone(),
            eq_enabled: eq_enabled.clone(),
            audio_active: audio_active.clone(),
            active_lock: active_lock.clone(),
            probing: false,
            tapping: false,
            unscaled: false,
            prev_eq_enabled: initial_eq,
            eq_cooldown_frames: 0,
            loudness: loudness.clone(),
            spectrum_volume: spectrum_volume.clone(),
            norm_current: norm,
            norm_target: norm,
            norm_step: 0.0,
            norm_frames_left: 0,
            vol_current: 1.0,
            vol_target: 1.0,
            vol_step: 0.0,
            vol_frames_left: 0,
            ramp_frames: (RAMP_SECS * f64::from(DEFAULT_RATE)).round().max(1.0) as u32,
            norm_gen,
            configured: false,
        };
        EqRuntime {
            store: Mutex::new(store),
            pipeline: Mutex::new(pipeline),
            analyzer,
            spectrum,
            loudness,
            spectrum_volume,
            meter,
            meter_reads,
            data_dir_ready: AtomicBool::new(initial_dir_ready),
            configured_sample_rate: AtomicU32::new(initial_rate),
            eq_enabled,
            analyzer_watching,
            spectrum_listening,
            audio_active,
            active_lock,
            monitor: Mutex::new(MonitorState::default()),
            watch: Mutex::new(None),
            listening: Mutex::new(None),
        }
    });
    if !data_dir.is_empty() && !rt.data_dir_ready.load(Ordering::Acquire) {
        let (loaded_norm, eq_on) = {
            let mut store = rt
                .store
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner);
            let loaded_norm = store.ensure_data_dir(data_dir);
            (loaded_norm, store.writer.enabled())
        };
        if let Some(norm) = loaded_norm {
            rt.loudness.set_normalised(norm);
        }
        refresh_audio_active(rt, eq_on);
        rt.data_dir_ready.store(true, Ordering::Release);
    }
    rt
}

fn settle_monitor(rt: &EqRuntime) {
    let mut monitor = rt
        .monitor
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    monitor.overload.settle(Instant::now());
}

fn load_stored_state(data_dir: &str) -> Option<StoredEqState> {
    let conn = crate::open_database(data_dir).ok()?;
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM app_state WHERE key = ?1",
            params![STATE_KEY],
            |row| row.get(0),
        )
        .optional()
        .ok()
        .flatten();
    raw.and_then(|json| serde_json::from_str::<StoredEqState>(&json).ok())
}

fn sample_curve(
    curve: &Curve,
    response: &Response,
    rate: u32,
    count: usize,
) -> Vec<EqResponsePoint> {
    let low = GRAPH_LOW_HZ;
    let high = GRAPH_HIGH_HZ.min(f64::from(rate) / 2.0).max(low * 1.1);
    let ratio = high / low;
    let denom = (count.max(2) - 1) as f64;
    let grid = (0..count).map(|point| low * ratio.powf(point as f64 / denom));
    let centres = curve
        .filters()
        .iter()
        .filter(|filter| filter.enabled())
        .map(Filter::frequency)
        .filter(|frequency| (low..=high).contains(frequency));
    let mut frequencies: Vec<f64> = grid.chain(centres).collect();
    frequencies.sort_by(f64::total_cmp);
    frequencies.dedup();
    frequencies
        .into_iter()
        .map(|frequency| EqResponsePoint {
            frequency,
            db: plotted_db(response.db(frequency)),
        })
        .collect()
}

fn curve_reach(curve: &Curve, rate: u32, points: &[EqResponsePoint]) -> f32 {
    let filters = curve
        .filters()
        .iter()
        .filter(|filter| filter.kind().has_gain())
        .copied()
        .collect();
    let gains = Curve::new(curve.preamp(), filters)
        .ok()
        .map(|c| c.response(rate));
    points
        .iter()
        .map(|point| {
            let cut = gains.as_ref().map_or(0.0, |g| g.db(point.frequency).abs());
            (point.db as f32).max(cut as f32)
        })
        .fold(0.0_f32, f32::max)
}

fn fitted_span(reach: f32) -> f32 {
    GAIN_SPANS
        .into_iter()
        .find(|span| reach + HEADROOM_DB <= *span)
        .unwrap_or(GAIN_SPANS[GAIN_SPANS.len() - 1])
}

fn placed_frequency(frequency_hz: f64) -> f64 {
    let clamped = frequency_hz.clamp(*FREQUENCY_RANGE.start(), *FREQUENCY_RANGE.end());
    let scale = 10f64.powi(FREQUENCY_FIGURES - 1 - clamped.log10().floor() as i32);
    ((clamped * scale).round() / scale).clamp(*FREQUENCY_RANGE.start(), *FREQUENCY_RANGE.end())
}

fn placed_gain(gain_db: f64, span: f64) -> f64 {
    ((gain_db * 10.0).round() / 10.0)
        .clamp(-span, span)
        .clamp(*GAIN_RANGE.start(), *GAIN_RANGE.end())
}

fn filter_lift(kind: Kind) -> f64 {
    match kind {
        Kind::LowShelf | Kind::HighShelf => 0.5,
        _ => 1.0,
    }
}

fn plotted_db(db: f64) -> f64 {
    db.max(*GAIN_RANGE.start())
}

fn process_pcm_bytes(
    pipeline: &mut AudioPipeline,
    bytes: &mut [u8],
    encoding: u32,
    channels: usize,
) {
    if channels == 0 || bytes.is_empty() {
        return;
    }
    pipeline.sync_norm();
    if !pipeline.needs_processing() {
        pipeline.clear_audio_active_if_idle();
        return;
    }
    match encoding {
        PCM_16BIT => {
            let frame_bytes = channels * 2;
            for frame in bytes.chunks_exact_mut(frame_bytes) {
                pipeline.begin_frame();
                for (ch, sample_bytes) in frame.as_chunks_mut::<2>().0.iter_mut().enumerate() {
                    let raw = i16::from_ne_bytes(*sample_bytes);
                    let processed = pipeline.process_sample(ch, f32::from(raw) / 32768.0);
                    let out = (processed * 32768.0).clamp(-32768.0, 32767.0).round() as i16;
                    *sample_bytes = out.to_ne_bytes();
                }
            }
        }
        PCM_FLOAT => {
            let frame_bytes = channels * 4;
            for frame in bytes.chunks_exact_mut(frame_bytes) {
                pipeline.begin_frame();
                for (ch, sample_bytes) in frame.as_chunks_mut::<4>().0.iter_mut().enumerate() {
                    let raw = f32::from_ne_bytes(*sample_bytes);
                    let processed = pipeline.process_sample(ch, raw);
                    let safe = if processed.is_finite() {
                        processed
                    } else {
                        0.0
                    };
                    *sample_bytes = safe.to_ne_bytes();
                }
            }
        }
        PCM_24BIT => {
            let frame_bytes = channels * 3;
            for frame in bytes.chunks_exact_mut(frame_bytes) {
                pipeline.begin_frame();
                for (ch, sample_bytes) in frame.as_chunks_mut::<3>().0.iter_mut().enumerate() {
                    let raw = if cfg!(target_endian = "little") {
                        i32::from(sample_bytes[0])
                            | (i32::from(sample_bytes[1]) << 8)
                            | (i32::from(sample_bytes[2] as i8) << 16)
                    } else {
                        (i32::from(sample_bytes[0] as i8) << 16)
                            | (i32::from(sample_bytes[1]) << 8)
                            | i32::from(sample_bytes[2])
                    };
                    let processed =
                        pipeline.process_sample(ch, (f64::from(raw) / 8_388_608.0) as f32);
                    let out = (f64::from(processed) * 8_388_608.0)
                        .clamp(-8_388_608.0, 8_388_607.0)
                        .round() as i32;
                    if cfg!(target_endian = "little") {
                        sample_bytes[0] = (out & 0xFF) as u8;
                        sample_bytes[1] = ((out >> 8) & 0xFF) as u8;
                        sample_bytes[2] = ((out >> 16) & 0xFF) as u8;
                    } else {
                        sample_bytes[0] = ((out >> 16) & 0xFF) as u8;
                        sample_bytes[1] = ((out >> 8) & 0xFF) as u8;
                        sample_bytes[2] = (out & 0xFF) as u8;
                    }
                }
            }
        }
        PCM_32BIT => {
            let frame_bytes = channels * 4;
            for frame in bytes.chunks_exact_mut(frame_bytes) {
                pipeline.begin_frame();
                for (ch, sample_bytes) in frame.as_chunks_mut::<4>().0.iter_mut().enumerate() {
                    let raw = i32::from_ne_bytes(*sample_bytes);
                    let processed =
                        pipeline.process_sample(ch, (f64::from(raw) / 2_147_483_648.0) as f32);
                    let out = (f64::from(processed) * 2_147_483_648.0)
                        .clamp(-2_147_483_648.0, 2_147_483_647.0)
                        .round() as i32;
                    *sample_bytes = out.to_ne_bytes();
                }
            }
        }
        _ => {}
    }
    if !pipeline.needs_processing() {
        pipeline.clear_audio_active_if_idle();
    }
}

fn parse_rg_db(value: &str) -> Option<f32> {
    value
        .trim()
        .trim_end_matches(|c: char| c.is_ascii_alphabetic())
        .trim()
        .parse()
        .ok()
        .filter(|n: &f32| n.is_finite())
}

fn loudness_from_tagged(tagged: &lofty::file::TaggedFile) -> Option<EqLoudnessInfo> {
    use lofty::file::TaggedFileExt as _;
    use lofty::prelude::ItemKey;

    tagged.tags().iter().find_map(|tag| {
        let read = |key| tag.get_string(key).and_then(parse_rg_db);
        let (gain, peak_key) = match read(ItemKey::ReplayGainTrackGain) {
            Some(gain) => (gain, ItemKey::ReplayGainTrackPeak),
            None => (
                read(ItemKey::ReplayGainAlbumGain)?,
                ItemKey::ReplayGainAlbumPeak,
            ),
        };
        let peak = tag
            .get_string(peak_key)
            .and_then(|s| s.trim().parse::<f32>().ok())
            .filter(|p| *p > 0.0 && p.is_finite());
        Some(EqLoudnessInfo {
            lufs: REPLAYGAIN_LUFS - gain,
            peak,
        })
    })
}

pub(crate) fn eq_get_state_impl(data_dir: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.snapshot()
}

pub(crate) fn eq_get_presets_impl() -> Vec<EqPresetItem> {
    Preset::ALL
        .into_iter()
        .map(|preset| {
            let curve = preset.curve();
            let resp = curve.response(DEFAULT_RATE);
            EqPresetItem {
                id: preset.id().to_owned(),
                sketch_points: sample_curve(&curve, &resp, DEFAULT_RATE, SKETCH_POINTS),
            }
        })
        .collect()
}

pub(crate) fn eq_set_enabled_impl(data_dir: &str, enabled: bool) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_enabled(enabled)
    };
    refresh_audio_active(rt, snap.enabled);
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_set_advanced_impl(data_dir: &str, advanced: bool) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let mut store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.set_advanced(advanced)
}

pub(crate) fn eq_set_tone_impl(
    data_dir: &str,
    bass: f64,
    treble: f64,
    glide: bool,
    persist: bool,
) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_tone(bass, treble, glide, persist)
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_select_preset_impl(data_dir: &str, preset_id: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.select_preset(preset_id)
    };
    refresh_audio_active(rt, snap.enabled);
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_select_profile_impl(data_dir: &str, index: u32) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.select_profile(index as usize)
    };
    refresh_audio_active(rt, snap.enabled);
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_save_profile_as_impl(data_dir: &str, name: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let mut store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.save_profile_as(name)
}

pub(crate) fn eq_rename_profile_impl(data_dir: &str, index: u32, name: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let mut store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.rename_profile(index as usize, name)
}

pub(crate) fn eq_delete_profile_impl(data_dir: &str, index: u32) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.delete_profile(index as usize)
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_set_limiter_impl(data_dir: &str, enabled: bool) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_limiter(enabled)
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_set_preamp_impl(
    data_dir: &str,
    auto: bool,
    manual_db: f64,
) -> Result<EqStateSnapshot, SonoraError> {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_preamp(auto, manual_db)?
    };
    settle_monitor(rt);
    Ok(snap)
}

pub(crate) fn eq_add_filter_impl(
    data_dir: &str,
    kind_id: &str,
    frequency: f64,
    gain: f64,
    width_value: f64,
    is_octaves: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.add_filter(kind_id, frequency, gain, width_value, is_octaves)?
    };
    settle_monitor(rt);
    Ok(snap)
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn eq_update_filter_impl(
    data_dir: &str,
    index: u32,
    kind_id: &str,
    frequency: f64,
    gain: f64,
    width_value: f64,
    is_octaves: bool,
    enabled: bool,
    glide: bool,
    persist: bool,
    record_history: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.update_filter(
            index as usize,
            kind_id,
            frequency,
            gain,
            width_value,
            is_octaves,
            enabled,
            glide,
            persist,
            record_history,
        )?
    };
    settle_monitor(rt);
    Ok(snap)
}

pub(crate) fn eq_move_graph_node_impl(
    data_dir: &str,
    index: u32,
    frequency_hz: f64,
    target_db: f64,
    span: f32,
    record_history: bool,
    persist: bool,
) -> Result<EqStateSnapshot, SonoraError> {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.move_graph_node(
            index as usize,
            frequency_hz,
            target_db,
            span,
            record_history,
            persist,
        )?
    };
    settle_monitor(rt);
    Ok(snap)
}

pub(crate) fn eq_remove_filter_impl(data_dir: &str, index: u32) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.remove_filter(index as usize)
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_undo_impl(data_dir: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.undo()
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_redo_impl(data_dir: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.redo()
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_import_apo_impl(
    data_dir: &str,
    name: &str,
    text: &str,
) -> Result<EqImportResult, SonoraError> {
    let rt = runtime(data_dir);
    let result = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.import_apo(name, text)?
    };
    refresh_audio_active(rt, result.state.enabled);
    settle_monitor(rt);
    Ok(result)
}

pub(crate) fn eq_export_apo_impl(data_dir: &str) -> String {
    let rt = runtime(data_dir);
    let store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.export_apo()
}

pub(crate) fn eq_lower_preamp_impl(data_dir: &str) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let mut store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    let resolved = store.writer.preamp_db();
    let target_resolved = {
        let monitor = rt
            .monitor
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        monitor.overload.lowered(resolved)
    };
    if let Some(lowered) = target_resolved {
        let own = store.writer.curve().preamp_db() - resolved;
        let preamp = (lowered + own).clamp(*PREAMP_RANGE.start(), *PREAMP_RANGE.end());
        let filters = store.writer.curve().filters().to_vec();
        if let Ok(curve) = Curve::new(Preamp::Manual(preamp), filters) {
            store.apply_curve(curve, Edit::Replace, true, true);
            let mut monitor = rt
                .monitor
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner);
            monitor.overload.settle(Instant::now());
        }
    }
    store.snapshot()
}

pub(crate) fn eq_poll_meter_impl(data_dir: &str) -> EqMeterSnapshot {
    let rt = runtime(data_dir);
    {
        let _active_guard = rt
            .active_lock
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        rt.meter_reads.fetch_add(1, Ordering::Release);
        rt.audio_active.store(true, Ordering::Release);
    }
    let (enabled, resolved_preamp_db) = {
        let store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        (store.writer.enabled(), store.writer.preamp_db())
    };
    let peak = f32::from_bits(rt.meter.swap(0, Ordering::Relaxed));
    let mut monitor = rt
        .monitor
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    monitor.observe(peak, Instant::now());
    let overload_db = monitor.overload.db();
    let overload_fixable =
        overload_db.is_some() && enabled && monitor.overload.lowered(resolved_preamp_db).is_some();
    EqMeterSnapshot {
        level_db: monitor.level_db,
        peak_db: monitor.peak_db,
        overload_db,
        overload_fixable,
    }
}

pub(crate) fn eq_reset_meter_impl(data_dir: &str) {
    let rt = runtime(data_dir);
    rt.meter.store(0, Ordering::Relaxed);
    let mut monitor = rt
        .monitor
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    monitor.reset();
}

pub(crate) fn eq_set_analyzer_watching_impl(data_dir: &str, watching: bool) {
    let rt = runtime(data_dir);
    let mut guard = rt
        .watch
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    {
        let _active_guard = rt
            .active_lock
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        rt.analyzer_watching.store(watching, Ordering::Release);
        if watching {
            rt.audio_active.store(true, Ordering::Release);
        }
    }
    if watching {
        if guard.is_none() {
            *guard = Some(rt.analyzer.watch());
        }
    } else {
        *guard = None;
    }
}

pub(crate) fn eq_get_analyzer_levels_impl(data_dir: &str) -> Vec<EqAnalyzerLevel> {
    let rt = runtime(data_dir);
    let guard = rt
        .watch
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    let Some(watch) = guard.as_ref() else {
        return Vec::new();
    };
    watch
        .read()
        .unwrap_or_default()
        .into_iter()
        .map(|level| EqAnalyzerLevel {
            frequency: level.frequency,
            dbfs: level.dbfs,
        })
        .collect()
}

pub(crate) fn eq_set_spectrum_listening_impl(data_dir: &str, listening: bool) {
    let rt = runtime(data_dir);
    let mut guard = rt
        .listening
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    {
        let _active_guard = rt
            .active_lock
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        rt.spectrum_listening.store(listening, Ordering::Release);
        if listening {
            rt.audio_active.store(true, Ordering::Release);
        }
    }
    if listening {
        if guard.is_none() {
            *guard = Some(rt.spectrum.listen());
        }
    } else {
        *guard = None;
    }
}

pub(crate) fn eq_get_spectrum_bands_impl(data_dir: &str) -> EqSpectrumFrame {
    let rt = runtime(data_dir);
    EqSpectrumFrame {
        left: rt.spectrum.left(),
        right: rt.spectrum.right(),
    }
}

pub(crate) fn eq_set_spectrum_volume_impl(data_dir: &str, gain: f32) {
    let rt = runtime(data_dir);
    let clamped = if gain.is_finite() {
        gain.clamp(0.0, 1.0)
    } else {
        1.0
    };
    rt.spectrum_volume
        .store(clamped.to_bits(), Ordering::Relaxed);
}

pub(crate) fn eq_set_normalisation_impl(data_dir: &str, enabled: bool) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    {
        let _active_guard = rt
            .active_lock
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        rt.loudness.set_normalised(enabled);
        rt.audio_active.store(true, Ordering::Release);
    }
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_normalised(enabled)
    };
    refresh_audio_active(rt, snap.enabled);
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_set_track_loudness_impl(data_dir: &str, lufs: Option<f32>, peak: Option<f32>) {
    let rt = runtime(data_dir);
    {
        let _active_guard = rt
            .active_lock
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        rt.loudness.set_track(lufs, peak);
        if rt.loudness.normalised.load(Ordering::Acquire) {
            rt.audio_active.store(true, Ordering::Release);
        }
    }
    settle_monitor(rt);
}

#[cfg(unix)]
pub(crate) fn eq_read_fd_loudness_impl(fd: i32) -> Option<EqLoudnessInfo> {
    use std::os::fd::{FromRawFd, OwnedFd};

    if fd < 0 {
        return None;
    }
    let file = std::fs::File::from(unsafe { OwnedFd::from_raw_fd(fd) });
    let mut reader = std::io::BufReader::new(file);
    let tagged = lofty::probe::Probe::new(&mut reader)
        .options(
            lofty::config::ParseOptions::new()
                .read_properties(false)
                .read_cover_art(false),
        )
        .guess_file_type()
        .ok()?
        .read()
        .ok()?;
    loudness_from_tagged(&tagged)
}

#[cfg(not(unix))]
pub(crate) fn eq_read_fd_loudness_impl(_fd: i32) -> Option<EqLoudnessInfo> {
    None
}

pub(crate) fn eq_set_device_rule_impl(
    data_dir: &str,
    device_id: Option<String>,
    device_name: &str,
    sound_preset_id: Option<String>,
    sound_profile_name: Option<String>,
) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.set_device_rule(
            device_id,
            device_name.to_owned(),
            sound_preset_id,
            sound_profile_name,
        )
    };
    settle_monitor(rt);
    snap
}

pub(crate) fn eq_remove_device_rule_impl(
    data_dir: &str,
    device_id: Option<String>,
) -> EqStateSnapshot {
    let rt = runtime(data_dir);
    let mut store = rt
        .store
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    store.remove_device_rule(device_id)
}

pub(crate) fn eq_on_output_device_changed_impl(
    data_dir: &str,
    device_id: &str,
) -> Option<EqStateSnapshot> {
    let rt = runtime(data_dir);
    let snap = {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.on_output_device_changed(device_id)
    };
    if let Some(ref s) = snap {
        refresh_audio_active(rt, s.enabled);
        settle_monitor(rt);
    }
    snap
}

pub(crate) fn eq_audio_configure_impl(data_dir: &str, sample_rate: u32, channels: u32) {
    let rt = runtime(data_dir);
    if sample_rate > 0
        && rt
            .configured_sample_rate
            .swap(sample_rate, Ordering::Relaxed)
            != sample_rate
    {
        let mut store = rt
            .store
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        store.sample_rate = sample_rate;
    }
    let ch = channels.min(u32::from(u16::MAX)) as u16;
    let mut pipeline = rt
        .pipeline
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    pipeline.configure(sample_rate, ch);
}

pub(crate) fn eq_audio_is_passthrough_impl() -> bool {
    !EQ_RUNTIME
        .get()
        .is_some_and(|rt| rt.audio_active.load(Ordering::Acquire))
}

pub(crate) fn eq_audio_reset_impl() {
    if let Some(rt) = EQ_RUNTIME.get() {
        let mut pipeline = rt
            .pipeline
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        pipeline.reset();
    }
}

pub(crate) fn eq_audio_process_pcm_ptr_impl(ptr: u64, byte_len: u32, encoding: u32, channels: u32) {
    if ptr == 0 || byte_len == 0 || channels == 0 {
        return;
    }
    let Some(rt) = EQ_RUNTIME.get() else {
        return;
    };
    let slice =
        unsafe { std::slice::from_raw_parts_mut(ptr as usize as *mut u8, byte_len as usize) };
    let mut pipeline = rt
        .pipeline
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner);
    process_pcm_bytes(&mut pipeline, slice, encoding, channels as usize);
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::{AtomicU64, Ordering};

    use super::*;

    static TEST_DIR_SEQ: AtomicU64 = AtomicU64::new(1);

    struct TempDir(PathBuf);

    impl TempDir {
        fn new() -> Self {
            let seq = TEST_DIR_SEQ.fetch_add(1, Ordering::Relaxed);
            let dir =
                std::env::temp_dir().join(format!("sonora-eq-test-{}-{seq}", std::process::id()));
            let _ = std::fs::remove_dir_all(&dir);
            std::fs::create_dir_all(&dir).unwrap();
            Self(dir)
        }

        fn path_str(&self) -> String {
            self.0.to_string_lossy().into_owned()
        }
    }

    impl Drop for TempDir {
        fn drop(&mut self) {
            let _ = std::fs::remove_dir_all(&self.0);
        }
    }

    fn make_test_pipeline(
        store: &EqStore,
        loudness: Arc<LoudnessControl>,
        spectrum_volume: Arc<AtomicU32>,
    ) -> AudioPipeline {
        let analyzer = Analyzer::default();
        let spectrum = Spectrum::new();
        let meter = Arc::new(AtomicU32::new(0));
        let eq_on = store.writer.enabled();
        let norm = loudness.gain();
        let mut pipeline = AudioPipeline {
            stage: FilterStage::new(store.writer.reader()),
            limiter: Limiter::new(),
            probe: analyzer.probe(),
            tap: spectrum.attach(),
            meter,
            meter_reads: Arc::new(AtomicU32::new(1)),
            last_meter_reads: 0,
            meter_left: 0,
            meter_hold: 96_000,
            metering: false,
            analyzer_watching: Arc::new(AtomicBool::new(false)),
            spectrum_listening: Arc::new(AtomicBool::new(false)),
            eq_enabled: Arc::new(AtomicBool::new(eq_on)),
            audio_active: Arc::new(AtomicBool::new(true)),
            active_lock: Arc::new(Mutex::new(())),
            probing: false,
            tapping: false,
            unscaled: false,
            prev_eq_enabled: eq_on,
            eq_cooldown_frames: 0,
            loudness: loudness.clone(),
            spectrum_volume,
            norm_current: norm,
            norm_target: norm,
            norm_step: 0.0,
            norm_frames_left: 0,
            vol_current: 1.0,
            vol_target: 1.0,
            vol_step: 0.0,
            vol_frames_left: 0,
            ramp_frames: 4,
            norm_gen: loudness.generation.load(Ordering::Acquire),
            configured: true,
        };
        pipeline.configure(48_000, 2);
        pipeline
    }

    #[test]
    fn store_persists_profiles_tone_and_undo_redo() {
        let dir = TempDir::new();
        let path = dir.path_str();
        let mut store = EqStore::new(Some(&path));
        assert!(!store.snapshot().enabled);
        assert_eq!(store.snapshot().profiles.len(), 1);

        let snap = store.select_preset("bass-boost");
        assert!(snap.enabled);
        assert_eq!(snap.matching_preset_id.as_deref(), Some("bass-boost"));
        assert!(snap.can_undo);

        let snap = store.undo();
        assert_eq!(snap.matching_preset_id.as_deref(), Some("flat"));
        assert!(snap.can_redo);

        let snap = store.redo();
        assert_eq!(snap.matching_preset_id.as_deref(), Some("bass-boost"));

        let snap = store.save_profile_as("My Headphones");
        assert_eq!(snap.active_profile_name, "My Headphones");
        assert_eq!(snap.profiles.len(), 2);

        store.set_tone(3.5, -1.5, false, true);
        let reloaded = EqStore::new(Some(&path));
        let re = reloaded.snapshot();
        assert!(re.enabled);
        assert_eq!(re.active_profile_name, "My Headphones");
        assert!((re.bass - 3.5).abs() < 1e-6);
        assert!((re.treble - (-1.5)).abs() < 1e-6);
    }

    #[test]
    fn apo_import_export_and_filter_edits() {
        let dir = TempDir::new();
        let path = dir.path_str();
        let mut store = EqStore::new(Some(&path));
        let imported = store
            .import_apo(
                "Oratory",
                "Preamp: -4.2 dB\nFilter 1: ON PK Fc 1000 Hz Gain 4.0 dB Q 1.41\n",
            )
            .unwrap();
        assert_eq!(imported.skipped_count, 0);
        assert_eq!(imported.state.filters.len(), 1);
        assert!(!imported.state.preamp_auto);
        assert!((imported.state.manual_preamp_db - (-4.2)).abs() < 1e-6);
        assert!(store.export_apo().contains("Fc 1000 Hz"));

        let moved = store
            .move_graph_node(0, 2000.0, 6.0, 12.0, true, true)
            .unwrap();
        assert!((moved.filters[0].frequency - 2000.0).abs() < 1e-6);
        assert!((moved.filters[0].gain - 6.0).abs() < 1e-6);
    }

    #[test]
    fn pcm_processing_handles_16_24_32_and_float() {
        let mut store = EqStore::new(None);
        store.set_enabled(true);
        store.set_preamp(false, -6.0).unwrap();
        let loudness = Arc::new(LoudnessControl::new(false));
        let spectrum_volume = Arc::new(AtomicU32::new(1.0f32.to_bits()));
        let mut pipeline = make_test_pipeline(&store, loudness, spectrum_volume);

        let mut i16_buf = Vec::new();
        for _ in 0..64 {
            i16_buf.extend_from_slice(&16_000i16.to_ne_bytes());
            i16_buf.extend_from_slice(&(-16_000i16).to_ne_bytes());
        }
        process_pcm_bytes(&mut pipeline, &mut i16_buf, PCM_16BIT, 2);
        let last_i16 = i16::from_ne_bytes([i16_buf[252], i16_buf[253]]);
        assert!(
            last_i16 > 4_000 && last_i16 < 10_000,
            "unexpected 16-bit attenuated sample: {last_i16}"
        );

        pipeline.configure(48_000, 1);
        let mut f32_buf = Vec::new();
        for _ in 0..32 {
            f32_buf.extend_from_slice(&0.8f32.to_ne_bytes());
        }
        process_pcm_bytes(&mut pipeline, &mut f32_buf, PCM_FLOAT, 1);
        let last_f32 = f32::from_ne_bytes([f32_buf[124], f32_buf[125], f32_buf[126], f32_buf[127]]);
        assert!(
            (last_f32 - 0.4).abs() < 0.05,
            "unexpected float attenuated sample: {last_f32}"
        );

        let mut i24_buf = Vec::new();
        let val24: i32 = 4_000_000;
        for _ in 0..32 {
            if cfg!(target_endian = "little") {
                i24_buf.push((val24 & 0xFF) as u8);
                i24_buf.push(((val24 >> 8) & 0xFF) as u8);
                i24_buf.push(((val24 >> 16) & 0xFF) as u8);
            } else {
                i24_buf.push(((val24 >> 16) & 0xFF) as u8);
                i24_buf.push(((val24 >> 8) & 0xFF) as u8);
                i24_buf.push((val24 & 0xFF) as u8);
            }
        }
        process_pcm_bytes(&mut pipeline, &mut i24_buf, PCM_24BIT, 1);
        let off = i24_buf.len() - 3;
        let last_i24 = if cfg!(target_endian = "little") {
            i32::from(i24_buf[off])
                | (i32::from(i24_buf[off + 1]) << 8)
                | (i32::from(i24_buf[off + 2] as i8) << 16)
        } else {
            (i32::from(i24_buf[off] as i8) << 16)
                | (i32::from(i24_buf[off + 1]) << 8)
                | i32::from(i24_buf[off + 2])
        };
        assert!(
            (last_i24 - 2_000_000).abs() < 150_000,
            "unexpected 24-bit attenuated sample: {last_i24}"
        );

        let mut i32_buf = Vec::new();
        for _ in 0..32 {
            i32_buf.extend_from_slice(&1_000_000_000i32.to_ne_bytes());
        }
        process_pcm_bytes(&mut pipeline, &mut i32_buf, PCM_32BIT, 1);
        let off = i32_buf.len() - 4;
        let last_i32 = i32::from_ne_bytes([
            i32_buf[off],
            i32_buf[off + 1],
            i32_buf[off + 2],
            i32_buf[off + 3],
        ]);
        assert!(
            (last_i32 - 500_000_000).abs() < 30_000_000,
            "unexpected 32-bit attenuated sample: {last_i32}"
        );
    }

    #[test]
    fn device_rules_order_and_rename_delete_sync() {
        let dir = TempDir::new();
        let path = dir.path_str();
        let mut store = EqStore::new(Some(&path));
        store.save_profile_as("IEM");
        store.save_profile_as("Speakers");

        store.set_device_rule(None, String::new(), Some("flat".to_owned()), None);
        let snap = store.set_device_rule(
            Some("type:7:AirPods".to_owned()),
            "AirPods".to_owned(),
            None,
            Some("IEM".to_owned()),
        );
        assert_eq!(snap.rules.len(), 2);
        assert_eq!(snap.rules[0].device_id.as_deref(), Some("type:7:AirPods"));
        assert!(snap.rules[1].device_id.is_none());

        let snap = store.rename_profile(1, "Moondrop");
        assert_eq!(
            snap.rules[0].sound_profile_name.as_deref(),
            Some("Moondrop")
        );

        let switched = store.on_output_device_changed("type:7:AirPods").unwrap();
        assert!(switched.enabled);
        assert_eq!(switched.active_profile_name, "Moondrop");

        let fallback = store.on_output_device_changed("type:2:Speaker").unwrap();
        assert_eq!(fallback.matching_preset_id.as_deref(), Some("flat"));

        let after_del = store.delete_profile(1);
        assert_eq!(after_del.rules.len(), 1);
        assert!(after_del.rules[0].device_id.is_none());
    }

    #[test]
    fn overload_tracks_peaks_and_computes_lowered_preamp() {
        let mut monitor = MonitorState::default();
        let now = Instant::now();
        monitor.observe(2.0, now);
        assert!((monitor.level_db - 6.0).abs() <= 0.5);
        assert!((monitor.peak_db - 6.0).abs() <= 0.5);
        assert!(monitor.overload.db().is_some());
        let lowered = monitor.overload.lowered(0.0).unwrap();
        assert!(lowered < -6.4 && lowered > -6.7);

        monitor.overload.settle(now);
        assert!(monitor.overload.db().is_none());
        monitor.observe(2.0, now + Duration::from_millis(50));
        assert!(monitor.overload.db().is_none());
    }

    #[test]
    fn normalisation_math_matches_headroom_and_boost_cap() {
        let atten = normalisation_gain(true, Some(-8.0), None);
        assert!((atten - 10f32.powf(-6.0 / 20.0)).abs() < 1e-4);
        assert!((normalisation_gain(true, Some(-17.0), None) - 1.0).abs() < 1e-6);
        assert!((normalisation_gain(true, Some(-26.0), Some(0.5)) - 2.0).abs() < 1e-4);
        assert!((normalisation_gain(true, Some(-40.0), Some(0.05)) - 4.0).abs() < 1e-4);
        assert!((normalisation_gain(false, Some(-8.0), None) - 1.0).abs() < 1e-6);
    }

    #[cfg(unix)]
    #[test]
    fn reads_replaygain_from_fd_flac() {
        use std::os::fd::IntoRawFd;

        let dir = TempDir::new();
        let file_path = dir.0.join("rg.flac");
        let comments = [
            "REPLAYGAIN_TRACK_GAIN=-6.50 dB",
            "REPLAYGAIN_TRACK_PEAK=0.9123",
        ];

        let mut info = vec![0x10, 0x00, 0x10, 0x00, 0, 0, 0, 0, 0, 0];
        let packed: u64 = (44_100u64 << 44) | (1u64 << 41) | (15u64 << 36);
        info.extend_from_slice(&packed.to_be_bytes());
        info.extend_from_slice(&[0; 16]);

        let vendor = b"sonora";
        let mut block = Vec::new();
        block.extend_from_slice(&(vendor.len() as u32).to_le_bytes());
        block.extend_from_slice(vendor);
        block.extend_from_slice(&(comments.len() as u32).to_le_bytes());
        for comment in comments {
            block.extend_from_slice(&(comment.len() as u32).to_le_bytes());
            block.extend_from_slice(comment.as_bytes());
        }

        let mut bytes = b"fLaC".to_vec();
        bytes.push(0x00);
        bytes.extend_from_slice(&(info.len() as u32).to_be_bytes()[1..]);
        bytes.extend_from_slice(&info);
        bytes.push(0x84);
        bytes.extend_from_slice(&(block.len() as u32).to_be_bytes()[1..]);
        bytes.extend_from_slice(&block);
        std::fs::write(&file_path, bytes).unwrap();

        let fd = std::fs::File::open(&file_path).unwrap().into_raw_fd();
        let parsed = eq_read_fd_loudness_impl(fd).unwrap();
        assert!((parsed.lufs - (-11.5)).abs() < 1e-4);
        assert!((parsed.peak.unwrap() - 0.9123).abs() < 1e-4);
    }

    #[test]
    fn spectrum_volume_scales_tap_without_attenuating_pcm_or_meter() {
        let store = EqStore::new(None);
        let analyzer = Analyzer::default();
        let spectrum = Spectrum::new();
        let _listening = spectrum.listen();
        let loudness = Arc::new(LoudnessControl::new(false));
        let spectrum_volume = Arc::new(AtomicU32::new(0.0f32.to_bits()));
        let meter = Arc::new(AtomicU32::new(0));
        let mut pipeline = AudioPipeline {
            stage: FilterStage::new(store.writer.reader()),
            limiter: Limiter::new(),
            probe: analyzer.probe(),
            tap: spectrum.attach(),
            meter: meter.clone(),
            meter_reads: Arc::new(AtomicU32::new(1)),
            last_meter_reads: 0,
            meter_left: 0,
            meter_hold: 96_000,
            metering: false,
            analyzer_watching: Arc::new(AtomicBool::new(false)),
            spectrum_listening: Arc::new(AtomicBool::new(true)),
            eq_enabled: Arc::new(AtomicBool::new(false)),
            audio_active: Arc::new(AtomicBool::new(true)),
            active_lock: Arc::new(Mutex::new(())),
            probing: false,
            tapping: false,
            unscaled: false,
            prev_eq_enabled: false,
            eq_cooldown_frames: 0,
            loudness,
            spectrum_volume: spectrum_volume.clone(),
            norm_current: 1.0,
            norm_target: 1.0,
            norm_step: 0.0,
            norm_frames_left: 0,
            vol_current: 0.0,
            vol_target: 0.0,
            vol_step: 0.0,
            vol_frames_left: 0,
            ramp_frames: 4,
            norm_gen: 1,
            configured: true,
        };
        pipeline.configure(48_000, 2);

        for i in 0..4096 {
            let s = (2.0 * std::f32::consts::PI * 1000.0 * i as f32 / 48_000.0).sin() * 0.5;
            pipeline.begin_frame();
            let out_l = pipeline.process_sample(0, s);
            let out_r = pipeline.process_sample(1, s);
            assert!((out_l - s).abs() < 1e-5);
            assert!((out_r - s).abs() < 1e-5);
        }
        assert!(f32::from_bits(meter.load(Ordering::Relaxed)) > 0.45);
        std::thread::sleep(Duration::from_millis(40));
        let muted_max = spectrum.left().into_iter().fold(0.0f32, f32::max);
        assert!(muted_max < 1e-4, "muted spectrum leaked: {muted_max}");

        spectrum_volume.store(1.0f32.to_bits(), Ordering::Relaxed);
        for i in 0..4096 {
            let s = (2.0 * std::f32::consts::PI * 1000.0 * i as f32 / 48_000.0).sin() * 0.5;
            pipeline.begin_frame();
            let _ = pipeline.process_sample(0, s);
            let _ = pipeline.process_sample(1, s);
        }
        std::thread::sleep(Duration::from_millis(40));
        let loud_max = spectrum.left().into_iter().fold(0.0f32, f32::max);
        assert!(loud_max > 0.1, "unmuted spectrum stayed empty: {loud_max}");
    }

    #[test]
    fn passthrough_clears_audio_active_when_all_features_idle() {
        let store = EqStore::new(None);
        let loudness = Arc::new(LoudnessControl::new(false));
        let spectrum_volume = Arc::new(AtomicU32::new(1.0f32.to_bits()));
        let mut pipeline = make_test_pipeline(&store, loudness, spectrum_volume);
        // Simulate no active meter read pending.
        pipeline.last_meter_reads = 1;
        pipeline.meter_left = 0;

        let mut buf = vec![0u8; 64];
        process_pcm_bytes(&mut pipeline, &mut buf, PCM_16BIT, 2);
        assert!(!pipeline.audio_active.load(Ordering::Acquire));

        pipeline.eq_enabled.store(true, Ordering::Release);
        pipeline.audio_active.store(true, Ordering::Release);
        process_pcm_bytes(&mut pipeline, &mut buf, PCM_16BIT, 2);
        assert!(pipeline.audio_active.load(Ordering::Acquire));
    }

    #[test]
    fn clear_audio_active_if_idle_keeps_active_when_enabled_under_lock() {
        let store = EqStore::new(None);
        let loudness = Arc::new(LoudnessControl::new(false));
        let spectrum_volume = Arc::new(AtomicU32::new(1.0f32.to_bits()));
        let mut pipeline = make_test_pipeline(&store, loudness, spectrum_volume);
        pipeline.last_meter_reads = 1;
        pipeline.meter_left = 0;

        let active_lock = pipeline.active_lock.clone();
        let eq_enabled = pipeline.eq_enabled.clone();
        let audio_active = pipeline.audio_active.clone();

        {
            let _guard = active_lock.lock().unwrap();
            eq_enabled.store(true, Ordering::Release);
            audio_active.store(true, Ordering::Release);
        }
        pipeline.clear_audio_active_if_idle();
        assert!(pipeline.audio_active.load(Ordering::Acquire));
    }
}
