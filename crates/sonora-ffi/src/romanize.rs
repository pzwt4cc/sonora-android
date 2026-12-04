use deunicode::deunicode_char;
use pinyin::ToPinyin as _;

use crate::lyrics::LyricsLine;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) enum WritingSystem {
    Japanese,
    Chinese,
    Korean,
    Cyrillic,
    Greek,
    Arabic,
    Other,
}

impl WritingSystem {
    const ALL: [Self; 7] = [
        Self::Japanese,
        Self::Chinese,
        Self::Korean,
        Self::Cyrillic,
        Self::Greek,
        Self::Arabic,
        Self::Other,
    ];

    pub(crate) fn as_str(self) -> &'static str {
        match self {
            Self::Japanese => "Japanese",
            Self::Chinese => "Chinese",
            Self::Korean => "Korean",
            Self::Cyrillic => "Cyrillic",
            Self::Greek => "Greek",
            Self::Arabic => "Arabic",
            Self::Other => "Other",
        }
    }
}

pub(crate) fn apply(lines: &mut [LyricsLine]) {
    let system = detect(lines.iter().flat_map(|line| {
        std::iter::once(line.text.as_str())
            .chain(line.secondary_lines.iter().map(|lane| lane.text.as_str()))
    }));
    let Some(system) = system else {
        return;
    };

    for line in lines {
        if let Some((text, ws)) = convert(&line.text, system) {
            line.romanized = Some(text);
            line.writing_system = Some(ws.as_str().to_owned());
        }
        for lane in &mut line.secondary_lines {
            if let Some((text, ws)) = convert(&lane.text, system) {
                lane.romanized = Some(text);
                lane.writing_system = Some(ws.as_str().to_owned());
            }
        }
    }
}

fn detect<'a>(texts: impl Iterator<Item = &'a str>) -> Option<WritingSystem> {
    let text = texts.collect::<Vec<_>>().join("\n");
    if text.chars().any(japanese::kana) {
        return Some(WritingSystem::Japanese);
    }
    dominant_system(&text)
}

fn convert(text: &str, system: WritingSystem) -> Option<(String, WritingSystem)> {
    if !text.chars().any(non_latin_letter) {
        return None;
    }

    let romanized = match system {
        WritingSystem::Japanese => japanese::romanize(text),
        WritingSystem::Chinese => chinese(text),
        _ => universal(text),
    };
    let romanized = tidy(&romanized);
    (!romanized.is_empty() && romanized != tidy(text)).then_some((romanized, system))
}

fn dominant_system(text: &str) -> Option<WritingSystem> {
    let mut counts = [0usize; WritingSystem::ALL.len()];
    for letter in text.chars().filter(|letter| non_latin_letter(*letter)) {
        counts[system_index(system_of(letter))] += 1;
    }
    counts
        .into_iter()
        .enumerate()
        .filter(|(_, count)| *count > 0)
        .max_by_key(|(_, count)| *count)
        .map(|(index, _)| WritingSystem::ALL[index])
}

fn system_of(letter: char) -> WritingSystem {
    match letter as u32 {
        0x3400..=0x4dbf | 0x4e00..=0x9fff | 0xf900..=0xfaff | 0x20000..=0x323af => {
            WritingSystem::Chinese
        }
        0x1100..=0x11ff | 0x3130..=0x318f | 0xa960..=0xa97f | 0xac00..=0xd7af | 0xd7b0..=0xd7ff => {
            WritingSystem::Korean
        }
        0x0400..=0x052f | 0x1c80..=0x1c8f | 0x2de0..=0x2dff | 0xa640..=0xa69f => {
            WritingSystem::Cyrillic
        }
        0x0370..=0x03ff | 0x1f00..=0x1fff => WritingSystem::Greek,
        0x0600..=0x06ff | 0x0750..=0x077f | 0x08a0..=0x08ff | 0xfb50..=0xfdff | 0xfe70..=0xfeff => {
            WritingSystem::Arabic
        }
        _ => WritingSystem::Other,
    }
}

const fn system_index(system: WritingSystem) -> usize {
    match system {
        WritingSystem::Japanese => 0,
        WritingSystem::Chinese => 1,
        WritingSystem::Korean => 2,
        WritingSystem::Cyrillic => 3,
        WritingSystem::Greek => 4,
        WritingSystem::Arabic => 5,
        WritingSystem::Other => 6,
    }
}

fn universal(text: &str) -> String {
    let mut romanized = String::new();
    for letter in text.chars() {
        match non_latin_letter(letter) {
            true => romanized.push_str(deunicode_char(letter).unwrap_or("")),
            false => romanized.push(letter),
        }
    }
    romanized
}

const HUGS_NEXT: &str = "([{<\"'“‘";
const OPENS: &str = "([{<“‘";

fn chinese(text: &str) -> String {
    let mut romanized = String::new();
    let mut after_break = false;
    for letter in text.chars() {
        if let Some(syllable) = letter.to_pinyin() {
            if romanized
                .chars()
                .next_back()
                .is_some_and(|last| !last.is_whitespace() && !HUGS_NEXT.contains(last))
            {
                romanized.push(' ');
            }
            romanized.push_str(syllable.with_tone());
            after_break = true;
            continue;
        }
        let punctuation = is_full_width_punctuation(letter) && !letter.is_whitespace();
        let mut buffer = [0; 4];
        let written = match (punctuation, non_latin_letter(letter)) {
            (true, _) => deunicode_char(letter).unwrap_or("").trim(),
            (false, true) => deunicode_char(letter).unwrap_or(""),
            (false, false) => letter.encode_utf8(&mut buffer),
        };
        if after_break
            && written
                .chars()
                .next()
                .is_some_and(|first| first.is_alphanumeric() || OPENS.contains(first))
        {
            romanized.push(' ');
        }
        after_break = (punctuation || letter == '”' || (after_break && letter == '’'))
            && written
                .chars()
                .next_back()
                .is_some_and(|last| !HUGS_NEXT.contains(last));
        romanized.push_str(written);
    }
    romanized
}

fn is_full_width_punctuation(letter: char) -> bool {
    matches!(
        letter as u32,
        0x3000..=0x303f | 0xff01..=0xff0f | 0xff1a..=0xff20 | 0xff3b..=0xff40 | 0xff5b..=0xff65
    )
}

fn non_latin_letter(letter: char) -> bool {
    letter.is_alphabetic() && !latin(letter)
}

fn latin(letter: char) -> bool {
    matches!(
        letter as u32,
        0x0041..=0x024f | 0x1d00..=0x1eff | 0x2c60..=0x2c7f | 0xa720..=0xa7ff | 0xab30..=0xab6f
    )
}

fn tidy(text: &str) -> String {
    text.lines()
        .map(|line| line.split_whitespace().collect::<Vec<_>>().join(" "))
        .collect::<Vec<_>>()
        .join("\n")
}

mod japanese {
    const READINGS: &[(&str, &str, &str)] = &[
        ("君", "", "きみ"),
        ("月", "", "つき"),
        ("人", "", "ひと"),
        ("名", "", "な"),
        ("日", "", "ひ"),
        ("愛", "して", "あい"),
        ("愛", "した", "あい"),
        ("愛", "しま", "あい"),
        ("降", "っ", "ふ"),
    ];

    const CASE: &[&str] = &[
        "から", "まで", "より", "では", "には", "とは", "は", "が", "を", "に", "へ", "と", "の",
    ];

    const AUX: &[&str] = &[
        "なんだ",
        "なんて",
        "なんか",
        "だから",
        "だけど",
        "だけ",
        "でも",
        "ので",
        "のに",
        "けど",
        "です",
        "だ",
        "で",
    ];

    const FINALS: &[char] = &['よ', 'ね'];

    const LONE: &[&str] = &[
        "も", "や", "か", "ね", "よ", "さ", "な", "わ", "ぞ", "ば", "ら",
    ];

    const KEEP: &[&str] = &[
        "こと", "もの", "ひと", "あと", "そと", "おと", "もと", "なに", "みの", "その",
    ];

    const TAILS: &[(&str, &str)] = &[("では", "dewa"), ("には", "niwa"), ("とは", "towa")];

    const WORDS: &[(&str, &str)] = &[
        ("は", "wa"),
        ("へ", "e"),
        ("を", "o"),
        ("こんにちは", "konnichiwa"),
        ("こんばんは", "konbanwa"),
    ];

    const MARKS: &[(char, &str)] = &[
        ('、', ","),
        ('。', "."),
        ('，', ","),
        ('．', "."),
        ('！', "!"),
        ('？', "?"),
        ('：', ":"),
        ('；', ";"),
        ('（', "("),
        ('）', ")"),
        ('「', "\""),
        ('」', "\""),
        ('『', "\""),
        ('』', "\""),
        ('・', " "),
    ];

    const HEPBURN: &[(&str, &str)] = &[
        ("きゃ", "kya"),
        ("きゅ", "kyu"),
        ("きょ", "kyo"),
        ("しゃ", "sha"),
        ("しゅ", "shu"),
        ("しょ", "sho"),
        ("ちゃ", "cha"),
        ("ちゅ", "chu"),
        ("ちょ", "cho"),
        ("にゃ", "nya"),
        ("にゅ", "nyu"),
        ("にょ", "nyo"),
        ("ひゃ", "hya"),
        ("ひゅ", "hyu"),
        ("ひょ", "hyo"),
        ("みゃ", "mya"),
        ("みゅ", "myu"),
        ("みょ", "myo"),
        ("りゃ", "rya"),
        ("りゅ", "ryu"),
        ("りょ", "ryo"),
        ("ぎゃ", "gya"),
        ("ぎゅ", "gyu"),
        ("ぎょ", "gyo"),
        ("じゃ", "ja"),
        ("じゅ", "ju"),
        ("じょ", "jo"),
        ("ぢゃ", "ja"),
        ("ぢゅ", "ju"),
        ("ぢょ", "jo"),
        ("びゃ", "bya"),
        ("びゅ", "byu"),
        ("びょ", "byo"),
        ("ぴゃ", "pya"),
        ("ぴゅ", "pyu"),
        ("ぴょ", "pyo"),
        ("ふぁ", "fa"),
        ("ふぃ", "fi"),
        ("ふぇ", "fe"),
        ("ふぉ", "fo"),
        ("ふゅ", "fyu"),
        ("うぃ", "wi"),
        ("うぇ", "we"),
        ("うぉ", "wo"),
        ("ゔぁ", "va"),
        ("ゔぃ", "vi"),
        ("ゔぇ", "ve"),
        ("ゔぉ", "vo"),
        ("てぃ", "ti"),
        ("でぃ", "di"),
        ("とぅ", "tu"),
        ("どぅ", "du"),
        ("しぇ", "she"),
        ("じぇ", "je"),
        ("ちぇ", "che"),
        ("つぁ", "tsa"),
        ("つぃ", "tsi"),
        ("つぇ", "tse"),
        ("つぉ", "tso"),
        ("あ", "a"),
        ("い", "i"),
        ("う", "u"),
        ("え", "e"),
        ("お", "o"),
        ("か", "ka"),
        ("き", "ki"),
        ("く", "ku"),
        ("け", "ke"),
        ("こ", "ko"),
        ("さ", "sa"),
        ("し", "shi"),
        ("す", "su"),
        ("せ", "se"),
        ("そ", "so"),
        ("た", "ta"),
        ("ち", "chi"),
        ("つ", "tsu"),
        ("て", "te"),
        ("と", "to"),
        ("な", "na"),
        ("に", "ni"),
        ("ぬ", "nu"),
        ("ね", "ne"),
        ("の", "no"),
        ("は", "ha"),
        ("ひ", "hi"),
        ("ふ", "fu"),
        ("へ", "he"),
        ("ほ", "ho"),
        ("ま", "ma"),
        ("み", "mi"),
        ("む", "mu"),
        ("め", "me"),
        ("も", "mo"),
        ("や", "ya"),
        ("ゆ", "yu"),
        ("よ", "yo"),
        ("ら", "ra"),
        ("り", "ri"),
        ("る", "ru"),
        ("れ", "re"),
        ("ろ", "ro"),
        ("わ", "wa"),
        ("ゐ", "i"),
        ("ゑ", "e"),
        ("を", "o"),
        ("が", "ga"),
        ("ぎ", "gi"),
        ("ぐ", "gu"),
        ("げ", "ge"),
        ("ご", "go"),
        ("ざ", "za"),
        ("じ", "ji"),
        ("ず", "zu"),
        ("ぜ", "ze"),
        ("ぞ", "zo"),
        ("だ", "da"),
        ("ぢ", "ji"),
        ("づ", "zu"),
        ("で", "de"),
        ("ど", "do"),
        ("ば", "ba"),
        ("び", "bi"),
        ("ぶ", "bu"),
        ("べ", "be"),
        ("ぼ", "bo"),
        ("ぱ", "pa"),
        ("ぴ", "pi"),
        ("ぷ", "pu"),
        ("ぺ", "pe"),
        ("ぽ", "po"),
        ("ゔ", "vu"),
        ("ぁ", "a"),
        ("ぃ", "i"),
        ("ぅ", "u"),
        ("ぇ", "e"),
        ("ぉ", "o"),
        ("ゃ", "ya"),
        ("ゅ", "yu"),
        ("ょ", "yo"),
        ("ゎ", "wa"),
    ];

    #[derive(Clone, Copy, PartialEq)]
    enum Script {
        Kanji,
        Kata,
        Kana,
        Mark,
        Open,
        Gap,
    }

    impl Script {
        fn content(self) -> bool {
            matches!(self, Self::Kanji | Self::Kata)
        }
    }

    struct Piece {
        script: Script,
        source: String,
        kana: String,
        bound: bool,
    }

    pub(super) fn romanize(text: &str) -> String {
        let Some(pieces) = pieces(text) else {
            let kana = kakasi::convert(text).hiragana;
            return polish(
                &kana
                    .split_whitespace()
                    .map(roman)
                    .collect::<Vec<_>>()
                    .join(" "),
            );
        };
        let words = words(&pieces);
        polish(
            &words
                .iter()
                .map(|word| roman(word))
                .collect::<Vec<_>>()
                .join(" "),
        )
    }

    fn kanji(letter: char) -> bool {
        matches!(
            letter as u32,
            0x3005 | 0x3400..=0x4dbf | 0x4e00..=0x9fff | 0xf900..=0xfaff
        )
    }

    pub(super) fn kana(letter: char) -> bool {
        hiragana(letter) || katakana(letter)
    }

    fn katakana(letter: char) -> bool {
        matches!(letter as u32, 0x30a1..=0x30fa | 0xff66..=0xff9d)
    }

    fn hiragana(letter: char) -> bool {
        matches!(letter as u32, 0x3041..=0x309f)
    }

    fn script_of(letter: char) -> Script {
        match letter {
            _ if letter.is_whitespace() => Script::Gap,
            '「' | '『' | '（' | '(' | '[' | '［' | '{' | '｛' => Script::Open,
            _ if kanji(letter) => Script::Kanji,
            _ if katakana(letter) || letter == 'ー' => Script::Kata,
            _ if hiragana(letter) => Script::Kana,
            _ => Script::Mark,
        }
    }

    fn runs(source: &str) -> Vec<(usize, usize, Script)> {
        let mut runs: Vec<(usize, usize, Script)> = Vec::new();
        for (index, letter) in source.char_indices() {
            let script = script_of(letter);
            match runs.last_mut() {
                Some((_, end, last)) if *last == script && script != Script::Gap => {
                    *end = index + letter.len_utf8();
                }
                _ => runs.push((index, index + letter.len_utf8(), script)),
            }
        }
        runs
    }

    fn pieces(source: &str) -> Option<Vec<Piece>> {
        let runs = runs(source);
        let mut suffixes: Vec<String> = runs
            .iter()
            .map(|(start, _, _)| kakasi::convert(&source[*start..]).hiragana)
            .collect();
        suffixes.push(String::new());

        let mut pieces: Vec<Piece> = Vec::with_capacity(runs.len());
        for (index, (start, end, script)) in runs.iter().enumerate() {
            let take = suffixes[index]
                .chars()
                .count()
                .checked_sub(suffixes[index + 1].chars().count())?;
            let source = source[*start..*end].to_owned();
            let kana: String = suffixes[index].chars().take(take).collect();
            let bound = *script == Script::Kanji && kakasi::convert(&source).hiragana != kana;
            pieces.push(Piece {
                script: *script,
                source,
                kana,
                bound,
            });
        }

        let joined: String = pieces.iter().map(|piece| piece.kana.as_str()).collect();
        if joined != kakasi::convert(source).hiragana {
            return None;
        }

        for index in 0..pieces.len() {
            if let Some(reading) = reading(&pieces, index) {
                pieces[index].kana = reading;
            }
        }
        Some(pieces)
    }

    fn reading(pieces: &[Piece], index: usize) -> Option<String> {
        let piece = &pieces[index];
        if piece.script != Script::Kanji {
            return None;
        }
        if pieces
            .get(index.wrapping_sub(1))
            .and_then(|before| before.source.chars().next_back())
            .is_some_and(|letter| letter.is_ascii_digit())
        {
            return None;
        }
        let next = pieces
            .get(index + 1)
            .filter(|next| next.script == Script::Kana)
            .map(|next| next.kana.as_str())
            .unwrap_or_default();
        READINGS
            .iter()
            .find(|(kanji, after, _)| *kanji == piece.source && next.starts_with(after))
            .map(|(_, _, reading)| (*reading).to_owned())
    }

    fn words(pieces: &[Piece]) -> Vec<String> {
        let mut words: Vec<String> = Vec::new();
        let mut previous: Option<&Piece> = None;
        for piece in pieces {
            match piece.script {
                Script::Gap => {}
                Script::Open => words.push(piece.source.clone()),
                Script::Mark => match piece.source.chars().any(char::is_alphanumeric) {
                    true => words.push(piece.source.clone()),
                    false => attach(&mut words, &piece.source),
                },
                Script::Kanji | Script::Kata => words.push(piece.kana.clone()),
                Script::Kana => {
                    let follows = previous.is_some_and(|before| before.script.content());
                    let bound = previous.is_some_and(|before| before.bound);
                    let mut fresh = !follows;
                    for part in around(&piece.kana) {
                        match part == "を" {
                            true => {
                                words.push(part);
                                fresh = true;
                            }
                            false => match fresh {
                                true => words.push(part),
                                false => split(&part, &mut words, bound),
                            },
                        }
                    }
                }
            }
            previous = Some(piece);
        }
        joined(words)
    }

    fn joined(words: Vec<String>) -> Vec<String> {
        let mut merged: Vec<String> = Vec::with_capacity(words.len());
        for word in words {
            match merged.last().is_some_and(|last| opening(last)) {
                true => {
                    let head = merged.pop().unwrap_or_default();
                    merged.push(head + &word);
                }
                false => merged.push(word),
            }
        }
        merged
    }

    fn opening(word: &str) -> bool {
        word.chars().all(|letter| {
            matches!(
                letter,
                '「' | '『' | '（' | '(' | '[' | '［' | '{' | '｛' | '"'
            )
        })
    }

    fn around(run: &str) -> Vec<String> {
        let mut parts: Vec<String> = Vec::new();
        let mut rest = run;
        while let Some(at) = rest.find('を') {
            if at > 0 {
                parts.push(rest[..at].to_owned());
            }
            parts.push("を".to_owned());
            rest = &rest[at + 'を'.len_utf8()..];
        }
        if !rest.is_empty() {
            parts.push(rest.to_owned());
        }
        parts
    }

    fn split(run: &str, words: &mut Vec<String>, bound: bool) {
        if LONE.contains(&run) {
            words.push(run.to_owned());
            return;
        }
        let mut rest = run;
        let mut opened = false;
        if !bound {
            if let Some(particle) = CASE.iter().find(|particle| rest.starts_with(**particle)) {
                words.push((*particle).to_owned());
                rest = &rest[particle.len()..];
                opened = true;
            } else if let Some(particle) = AUX
                .iter()
                .find(|particle| rest.starts_with(**particle))
                .filter(|particle| particle.chars().count() > 1 || detachable(words))
            {
                let finals: String = rest[particle.len()..]
                    .chars()
                    .take_while(|letter| FINALS.contains(letter))
                    .collect();
                words.push(format!("{particle}{finals}"));
                rest = &rest[particle.len() + finals.len()..];
                opened = true;
            }
        }

        let (body, particles) = peeled(rest, opened);
        if !body.is_empty() {
            match opened {
                true => words.push(body.to_owned()),
                false => attach(words, body),
            }
        }
        words.extend(particles);
    }

    fn peeled(run: &str, opened: bool) -> (&str, Vec<String>) {
        let mut body = run;
        let mut particles: Vec<String> = Vec::new();
        while let Some(particle) = peelable(body, opened) {
            body = &body[..body.len() - particle.len()];
            particles.insert(0, particle.to_owned());
            if particle == "だ" || peelable(body, opened) != Some("だ") {
                break;
            }
        }
        (body, particles)
    }

    fn peelable(run: &str, opened: bool) -> Option<&'static str> {
        let particle = CASE
            .iter()
            .chain(std::iter::once(&"だ"))
            .find(|particle| run.ends_with(**particle))?;
        let body = &run[..run.len() - particle.len()];
        let last = body.chars().next_back();
        let joins = matches!(last, Some('ん') | Some('っ'));
        let vowel = last == Some('い') && *particle == "だ";
        let stranded = opened && !body.is_empty() && body.chars().count() < 2;
        let word =
            last.is_some_and(|letter| KEEP.contains(&format!("{letter}{particle}").as_str()));
        (!joins && !vowel && !stranded && !word).then_some(*particle)
    }

    fn attach(words: &mut Vec<String>, text: &str) {
        match words.last_mut() {
            Some(last) => last.push_str(text),
            None => words.push(text.to_owned()),
        }
    }

    fn detachable(words: &[String]) -> bool {
        words
            .last()
            .and_then(|word| word.chars().last())
            .is_some_and(|letter| !matches!(letter, 'ん' | 'っ'))
    }

    fn roman(word: &str) -> String {
        if let Some((_, romaji)) = WORDS.iter().find(|(kana, _)| *kana == word) {
            return (*romaji).to_owned();
        }
        if let Some((tail, romaji)) = TAILS.iter().find(|(tail, _)| word.ends_with(*tail)) {
            return format!("{}{romaji}", roman(&word[..word.len() - tail.len()]));
        }
        let letters: Vec<char> = word.chars().collect();
        let mut romaji = String::with_capacity(word.len());
        let mut index = 0;
        while index < letters.len() {
            match letters[index] {
                'っ' | 'ッ' => {
                    match syllable(&letters, index + 1) {
                        Some(next) if next.starts_with("ch") => romaji.push('t'),
                        Some(next) => {
                            if let Some(letter) = next
                                .chars()
                                .next()
                                .filter(|letter| !matches!(letter, 'a' | 'i' | 'u' | 'e' | 'o'))
                            {
                                romaji.push(letter);
                            }
                        }
                        None => {}
                    }
                    index += 1;
                }
                'ん' | 'ン' => {
                    romaji.push('n');
                    if syllable(&letters, index + 1)
                        .and_then(|next| next.chars().next())
                        .is_some_and(|letter| matches!(letter, 'a' | 'i' | 'u' | 'e' | 'o' | 'y'))
                    {
                        romaji.push('\'');
                    }
                    index += 1;
                }
                'ー' => {
                    if let Some(last) = romaji.chars().last() {
                        romaji.push(last);
                    }
                    index += 1;
                }
                letter => {
                    let pair: String = letters[index..(index + 2).min(letters.len())]
                        .iter()
                        .collect();
                    match HEPBURN.iter().find(|(kana, _)| *kana == pair) {
                        Some((_, sound)) => {
                            romaji.push_str(sound);
                            index += 2;
                        }
                        None => {
                            match HEPBURN.iter().find(|(kana, _)| *kana == letter.to_string()) {
                                Some((_, sound)) => romaji.push_str(sound),
                                None => match MARKS.iter().find(|(mark, _)| *mark == letter) {
                                    Some((_, ascii)) => romaji.push_str(ascii),
                                    None => romaji.push(letter),
                                },
                            }
                            index += 1;
                        }
                    }
                }
            }
        }
        romaji
    }

    fn syllable(letters: &[char], index: usize) -> Option<&'static str> {
        let pair: String = letters
            .get(index..(index + 2).min(letters.len()))?
            .iter()
            .collect();
        let single = letters.get(index)?.to_string();
        HEPBURN
            .iter()
            .find(|(kana, _)| *kana == pair)
            .or_else(|| HEPBURN.iter().find(|(kana, _)| *kana == single))
            .map(|(_, sound)| *sound)
    }

    fn polish(text: &str) -> String {
        text.split_whitespace()
            .collect::<Vec<_>>()
            .join(" ")
            .replace(" ,", ",")
            .replace(" .", ".")
            .replace(" !", "!")
            .replace(" ?", "?")
    }
}

#[cfg(test)]
mod tests {
    use crate::lyrics::{LyricsLane, LyricsLine};

    use super::*;

    fn line(text: &str) -> LyricsLine {
        LyricsLine {
            time_ms: 0,
            end_ms: None,
            text: text.to_owned(),
            romanized: None,
            writing_system: None,
            words: Vec::new(),
            voice_counter: false,
            secondary_lines: Vec::new(),
        }
    }

    #[test]
    fn romanizes_japanese_with_song_wide_script_detection() {
        let mut lines = vec![line("こんにちは世界"), line("君のそばにいるよ")];
        apply(&mut lines);
        assert_eq!(lines[0].romanized.as_deref(), Some("konnichiwa sekai"));
        assert_eq!(lines[0].writing_system.as_deref(), Some("Japanese"));
    }

    #[test]
    fn generates_primary_and_background_romanization() {
        let mut entry = line("Привет");
        entry.secondary_lines.push(LyricsLane {
            time_ms: 0,
            end_ms: None,
            text: "мир".to_owned(),
            romanized: None,
            writing_system: None,
            words: Vec::new(),
        });
        let mut lines = vec![entry];
        apply(&mut lines);
        assert_eq!(lines[0].romanized.as_deref(), Some("Privet"));
        assert_eq!(lines[0].writing_system.as_deref(), Some("Cyrillic"));
        assert_eq!(
            lines[0].secondary_lines[0].romanized.as_deref(),
            Some("mir")
        );
    }

    #[test]
    fn distinguishes_writing_systems_and_skips_latin() {
        let cases = [
            ("你好", "Chinese"),
            ("안녕하세요", "Korean"),
            ("Γειά", "Greek"),
            ("مرحبا", "Arabic"),
            ("שלום", "Other"),
        ];
        for (text, expected) in cases {
            let mut lines = vec![line(text)];
            apply(&mut lines);
            assert_eq!(lines[0].writing_system.as_deref(), Some(expected));
        }

        let mut latin_lines = vec![line("Déjà vu")];
        apply(&mut latin_lines);
        assert_eq!(latin_lines[0].romanized, None);
    }
}
