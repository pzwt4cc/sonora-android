package io.github.pzwt4cc.sonora_android.player

import io.github.pzwt4cc.sonora_android.MainActivity
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.data.LOCAL_ARTWORK_SCHEME
import io.github.pzwt4cc.sonora_android.data.LocalMusicScanner
import io.github.pzwt4cc.sonora_android.i18n.localizedContext
import io.github.pzwt4cc.sonora_android.ui.SonoraPrefs
import io.github.pzwt4cc.sonora_android.widget.SonoraWidgetProvider
import io.github.pzwt4cc.sonora_android.widget.WidgetSnapshot

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackProvider
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.core.app.NotificationCompat
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.collect.ImmutableList
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import android.graphics.drawable.BitmapDrawable
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.runBlocking
import com.sun.jna.Native
import com.sun.jna.Pointer
import uniffi.sonora_ffi.deezerDecryptStripes
import uniffi.sonora_ffi.eqAudioConfigure
import uniffi.sonora_ffi.eqAudioIsPassthrough
import uniffi.sonora_ffi.eqAudioProcessPcmPtr
import uniffi.sonora_ffi.eqAudioReset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal sealed interface SleepTimerMode {
    data object Off : SleepTimerMode
    data class Countdown(val endElapsedMs: Long) : SleepTimerMode
    data object EndOfTrack : SleepTimerMode
}

internal data class AudioSignalStatus(
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channels: Int = 0,
    val encodingLabel: String = "",
    val bitPerfectMixerActive: Boolean = false,
    val highResDirectPath: Boolean = false,
    val active: Boolean = false,
)

internal interface RemoteTransportDelegate {
    fun hasRemoteQueue(): Boolean
    fun canSkipNext(): Boolean
    fun canSkipPrevious(): Boolean
    fun isRemoteShuffleEnabled(): Boolean
    fun canToggleFavorite(): Boolean
    fun isCurrentFavorite(): Boolean
    fun onSkipNext()
    fun onSkipPrevious()
    fun onToggleShuffle()
    fun onToggleFavorite()
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var exoPlayer: ExoPlayer? = null
    private var sessionPlayer: SonoraSessionPlayer? = null
    private var mediaSession: MediaSession? = null
    private var bitmapLoader: SonoraBitmapLoader? = null
    private var widgetArtworkKey: String? = null
    private var widgetArtworkBitmap: Bitmap? = null
    private var lastButtonSignature: String? = null
    private var cachedAppLanguage: String? = null
    private var cachedAppLanguageAtMs: Long = 0L

    private inner class SonoraSessionPlayer(delegate: Player) : ForwardingPlayer(delegate) {
        private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            sessionListeners.add(listener)
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            sessionListeners.remove(listener)
            super.removeListener(listener)
        }

        private fun canShuffleNextLocal(): Boolean =
            super.getShuffleModeEnabled() && super.getMediaItemCount() > 1

        private fun seekNextLocal() {
            if (super.hasNextMediaItem()) {
                super.seekToNextMediaItem()
            } else if (canShuffleNextLocal()) {
                val cur = super.getCurrentMediaItemIndex()
                val candidates = (0 until super.getMediaItemCount()).filter { it != cur }
                super.seekToDefaultPosition(candidates.random())
                if (super.getPlaybackState() == STATE_ENDED) {
                    super.play()
                }
            }
        }

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands()
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote == null) {
                return if (canShuffleNextLocal()) {
                    base.buildUpon()
                        .add(COMMAND_SEEK_TO_NEXT)
                        .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .build()
                } else {
                    base
                }
            }
            val builder = base.buildUpon()
            if (remote.canSkipNext()) {
                builder.add(COMMAND_SEEK_TO_NEXT).add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            } else {
                builder.remove(COMMAND_SEEK_TO_NEXT).remove(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            if (remote.canSkipPrevious()) {
                builder.add(COMMAND_SEEK_TO_PREVIOUS).add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            builder.add(COMMAND_SET_SHUFFLE_MODE)
            return builder.build()
        }

        override fun isCommandAvailable(command: Int): Boolean =
            availableCommands.contains(command)

        override fun hasNextMediaItem(): Boolean =
            remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }?.canSkipNext()
                ?: (super.hasNextMediaItem() || canShuffleNextLocal())

        override fun hasPreviousMediaItem(): Boolean =
            remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }?.canSkipPrevious()
                ?: super.hasPreviousMediaItem()

        override fun seekToNext() {
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote != null) remote.onSkipNext() else seekNextLocal()
        }

        override fun seekToNextMediaItem() {
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote != null) remote.onSkipNext() else seekNextLocal()
        }

        override fun seekToPrevious() {
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote != null) remote.onSkipPrevious() else super.seekToPrevious()
        }

        override fun seekToPreviousMediaItem() {
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote != null) remote.onSkipPrevious() else super.seekToPreviousMediaItem()
        }

        override fun getShuffleModeEnabled(): Boolean =
            remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }?.isRemoteShuffleEnabled()
                ?: super.getShuffleModeEnabled()

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            val remote = remoteTransportDelegate?.takeIf { it.hasRemoteQueue() }
            if (remote != null) remote.onToggleShuffle() else super.setShuffleModeEnabled(shuffleModeEnabled)
        }

        fun notifyRemoteStateChanged() {
            val cmds = availableCommands
            val shuf = shuffleModeEnabled
            sessionListeners.forEach { listener ->
                listener.onAvailableCommandsChanged(cmds)
                listener.onShuffleModeEnabledChanged(shuf)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        LocalMusicScanner.ensureImageLoader(this)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val prefs = SonoraPrefs.load(this)
        gaplessEnabled.set(prefs.gaplessPlayback)
        val httpFactory = DataSource.Factory {
            HeaderAwareHttpDataSource { uri ->
                streamHeaders[uri.toString()].orEmpty()
            }
        }
        val cachedHttpFactory = SonoraMediaCache.wrapHttpFactory(
            this,
            httpFactory,
            prefs.keepTracks,
            prefs.cacheGb,
        )
        val dataSourceFactory = DefaultDataSource.Factory(this, cachedHttpFactory)
        val eqDataDir = filesDir.absolutePath
        AudioRouteMonitor.ensureStarted(this, eqDataDir)
        val trackProvider = BitPerfectAudioTrackProvider(this)
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val delegate = DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(SonoraEqualizerAudioProcessor(eqDataDir)))
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioTrackProvider(trackProvider)
                    .build()
                return SonoraAudioSink(delegate, eqDataDir, trackProvider)
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(prefs.pauseOnNoisy)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(
                        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                    )
                    .build(),
            )
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    syncSystemSurfaces()
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    syncSystemSurfaces()
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    syncSystemSurfaces()
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    syncSystemSurfaces()
                }

                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                    syncSystemSurfaces()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        sleepStoppedByEndOfTrack.set(true)
                        cancelSleepTimer()
                        player.pause()
                    }
                    syncSystemSurfaces()
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    cancelGaplessGap()
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        cancelSleepTimer()
                        player.pause()
                    } else if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                        !gaplessEnabled.get() &&
                        player.playWhenReady
                    ) {
                        player.pause()
                        val resume = Runnable {
                            gaplessGapRunnable = null
                            activeInstance?.exoPlayer?.play()
                        }
                        gaplessGapRunnable = resume
                        mainHandler.postDelayed(resume, 180L)
                    }
                    syncSystemSurfaces()
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                        _sleepTimerMode.value == SleepTimerMode.EndOfTrack
                    ) {
                        cancelSleepTimer()
                        player.pause()
                    }
                }
            },
        )

        setMediaNotificationProvider(
            SonoraMediaNotificationProvider(this)
                .apply { setSmallIcon(R.drawable.ic_sonora_notification) },
        )
        val loader = SonoraBitmapLoader(this)
        bitmapLoader = loader
        exoPlayer = player
        val wrappedPlayer = SonoraSessionPlayer(player)
        sessionPlayer = wrappedPlayer
        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(COMMAND_TOGGLE_SHUFFLE)
                    .add(COMMAND_CYCLE_REPEAT)
                    .add(COMMAND_TOGGLE_FAVORITE)
                    .build()
                val buttons = buildMediaButtons()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .setCustomLayout(buttons)
                    .setMediaButtonPreferences(buttons)
                    .build()
            }

            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent,
            ): Boolean {
                val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                }
                if (keyEvent != null &&
                    keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE &&
                    keyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.repeatCount == 0
                ) {
                    val sp = sessionPlayer ?: return false
                    // Bypass Media3's 300ms double-tap timeout on Play/Pause buttons.
                    if (shouldShowPauseButton(sp)) sp.pause() else sp.play()
                    syncSystemSurfaces()
                    return true
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_SHUFFLE -> {
                        val sp = sessionPlayer
                        if (sp != null) {
                            sp.setShuffleModeEnabled(!sp.shuffleModeEnabled)
                            syncSystemSurfaces()
                        }
                    }
                    ACTION_CYCLE_REPEAT -> {
                        val sp = sessionPlayer
                        if (sp != null) {
                            sp.repeatMode = when (sp.repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                            syncSystemSurfaces()
                        }
                    }
                    ACTION_TOGGLE_FAVORITE -> {
                        remoteTransportDelegate?.takeIf { it.canToggleFavorite() }?.onToggleFavorite()
                        syncSystemSurfaces()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }
        val initialButtons = buildMediaButtons()
        mediaSession = MediaSession.Builder(this, wrappedPlayer)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(loader)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(initialButtons)
            .build()
            .also { it.setCustomLayout(initialButtons) }
        activeInstance = this
        syncSystemSurfaces()
        AudioRouteMonitor.onPreferredDeviceLost = {
            mainHandler.post {
                activeInstance?.exoPlayer?.setPreferredAudioDevice(null)
            }
        }
        AudioRouteMonitor.preferredDeviceId.value?.let { id ->
            AudioRouteMonitor.audioDeviceInfoFor(id)?.let { info ->
                player.setPreferredAudioDevice(info)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action != null && action in SonoraWidgetProvider.CONTROL_ACTIONS) {
            if (exoPlayer?.currentMediaItem != null) {
                handleWidgetControl(action)
            } else {
                // Satisfy startForegroundService contract if track vanished before tap landed.
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    if (nm?.getNotificationChannel(DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID) == null) {
                        nm?.createNotificationChannel(
                            NotificationChannel(
                                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
                                localizedContext(this).getString(R.string.widget_label),
                                NotificationManager.IMPORTANCE_LOW,
                            ),
                        )
                    }
                    startForeground(
                        DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
                        NotificationCompat.Builder(this, DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_sonora_notification)
                            .setContentTitle("Sonora")
                            .build(),
                    )
                }
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            return START_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun currentButtonSignature(): String {
        val shuffleEnabled = sessionPlayer?.shuffleModeEnabled == true
        val repeatMode = sessionPlayer?.repeatMode ?: Player.REPEAT_MODE_OFF
        val remote = remoteTransportDelegate
        val canFav = remote?.canToggleFavorite() == true
        val isFav = canFav && remote?.isCurrentFavorite() == true
        val nowMs = System.currentTimeMillis()
        val lang = cachedAppLanguage?.takeIf { nowMs - cachedAppLanguageAtMs < 5_000L }
            ?: SonoraPrefs.load(this).appLanguage.also {
                cachedAppLanguage = it
                cachedAppLanguageAtMs = nowMs
            }
        return "$shuffleEnabled|$repeatMode|$canFav|$isFav|$lang"
    }

    private fun buildShuffleButton(): CommandButton {
        val shuffleEnabled = sessionPlayer?.shuffleModeEnabled == true
        return CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
        )
            .setCustomIconResId(
                if (shuffleEnabled) R.drawable.ic_sonora_shuffle else R.drawable.ic_sonora_shuffle_off,
            )
            .setDisplayName(localizedContext(this).getString(R.string.widget_shuffle))
            .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
            .setEnabled(true)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
    }

    private fun buildRepeatButton(): CommandButton {
        val mode = sessionPlayer?.repeatMode ?: Player.REPEAT_MODE_OFF
        val repeatIcon = when (mode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val customIcon = when (mode) {
            Player.REPEAT_MODE_ONE -> R.drawable.ic_sonora_repeat_one
            Player.REPEAT_MODE_ALL -> R.drawable.ic_sonora_repeat
            else -> R.drawable.ic_sonora_repeat_off
        }
        return CommandButton.Builder(repeatIcon)
            .setCustomIconResId(customIcon)
            .setDisplayName(localizedContext(this).getString(R.string.widget_repeat))
            .setSessionCommand(COMMAND_CYCLE_REPEAT)
            .setEnabled(true)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()
    }

    private fun buildMediaButtons(): List<CommandButton> =
        listOf(buildShuffleButton(), buildRepeatButton())

    internal fun buildNotificationButtons(showPauseButton: Boolean): List<CommandButton> {
        val res = localizedContext(this)
        return listOf(
            buildShuffleButton(),
            CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setCustomIconResId(R.drawable.ic_sonora_prev)
                .setDisplayName(res.getString(R.string.widget_prev))
                .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
                .setEnabled(true)
                .build(),
            CommandButton.Builder(
                if (showPauseButton) CommandButton.ICON_PAUSE else CommandButton.ICON_PLAY,
            )
                .setCustomIconResId(
                    if (showPauseButton) R.drawable.ic_sonora_pause else R.drawable.ic_sonora_play,
                )
                .setDisplayName(res.getString(R.string.widget_play_pause))
                .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                .setEnabled(true)
                .build(),
            CommandButton.Builder(CommandButton.ICON_NEXT)
                .setCustomIconResId(R.drawable.ic_sonora_next)
                .setDisplayName(res.getString(R.string.widget_next))
                .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
                .setEnabled(true)
                .build(),
            buildRepeatButton(),
        )
    }

    private class SonoraMediaNotificationProvider(
        private val service: PlaybackService,
    ) : DefaultMediaNotificationProvider(service) {
        override fun getMediaButtons(
            session: MediaSession,
            playerCommands: Player.Commands,
            mediaButtonPreferences: ImmutableList<CommandButton>,
            showPauseButton: Boolean,
        ): ImmutableList<CommandButton> =
            ImmutableList.copyOf(service.buildNotificationButtons(showPauseButton))

        override fun addNotificationActions(
            mediaSession: MediaSession,
            mediaButtons: ImmutableList<CommandButton>,
            builder: NotificationCompat.Builder,
            actionFactory: MediaNotification.ActionFactory,
        ): IntArray {
            super.addNotificationActions(mediaSession, mediaButtons, builder, actionFactory)
            // Keep compact view focused on [Prev, Play/Pause, Next].
            return if (mediaButtons.size >= 5) intArrayOf(1, 2, 3) else intArrayOf(0, 1, 2)
        }
    }

    private fun shouldShowPauseButton(player: Player?): Boolean =
        player != null &&
            player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE

    private fun buildWidgetSnapshot(): WidgetSnapshot {
        val item = exoPlayer?.currentMediaItem ?: return WidgetSnapshot()
        val meta = item.mediaMetadata
        val remote = remoteTransportDelegate
        val canFav = remote?.canToggleFavorite() == true
        val isFav = canFav && remote?.isCurrentFavorite() == true
        return WidgetSnapshot(
            hasTrack = true,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            isPlaying = shouldShowPauseButton(exoPlayer),
            shuffleEnabled = sessionPlayer?.shuffleModeEnabled == true,
            canToggleFavorite = canFav,
            isFavorite = isFav,
            artwork = widgetArtworkBitmap,
        )
    }

    private fun syncSystemSurfaces() {
        val signature = currentButtonSignature()
        if (signature != lastButtonSignature) {
            lastButtonSignature = signature
            val buttons = buildMediaButtons()
            mediaSession?.let { session ->
                session.setCustomLayout(buttons)
                session.setMediaButtonPreferences(buttons)
            }
        }
        val artUri = exoPlayer?.currentMediaItem?.mediaMetadata?.artworkUri
        val artKey = artUri?.toString()
        if (artKey != widgetArtworkKey) {
            widgetArtworkKey = artKey
            widgetArtworkBitmap = null
            if (artUri != null) {
                val loader = bitmapLoader
                if (loader != null) {
                    val future = loader.loadBitmap(artUri)
                    Futures.addCallback(
                        future,
                        object : FutureCallback<Bitmap> {
                            override fun onSuccess(result: Bitmap) {
                                val rounded = runCatching {
                                    SonoraWidgetProvider.roundArtworkForWidget(result)
                                }.getOrNull() ?: return
                                mainHandler.post {
                                    if (activeInstance === this@PlaybackService && widgetArtworkKey == artKey) {
                                        widgetArtworkBitmap = rounded
                                        val snap = buildWidgetSnapshot()
                                        lastWidgetSnapshot = snap
                                        SonoraWidgetProvider.updateAll(this@PlaybackService, snap)
                                    }
                                }
                            }

                            override fun onFailure(t: Throwable) {
                                // Keep placeholder icon when artwork cannot be loaded.
                            }
                        },
                        MoreExecutors.directExecutor(),
                    )
                }
            }
        }
        val prev = lastWidgetSnapshot
        val snap = buildWidgetSnapshot()
        if (snap != prev) {
            lastWidgetSnapshot = snap
            val partial = prev.hasTrack == snap.hasTrack &&
                prev.title == snap.title &&
                prev.artist == snap.artist &&
                prev.artwork === snap.artwork
            SonoraWidgetProvider.updateAll(this, snap, partialControlsOnly = partial)
        }
    }

    private fun handleWidgetControl(action: String) {
        val sp = sessionPlayer ?: return
        when (action) {
            SonoraWidgetProvider.ACTION_PREV -> sp.seekToPrevious()
            SonoraWidgetProvider.ACTION_NEXT -> sp.seekToNext()
            SonoraWidgetProvider.ACTION_PLAY_PAUSE -> {
                if (shouldShowPauseButton(sp)) sp.pause() else sp.play()
            }
            SonoraWidgetProvider.ACTION_TOGGLE_FAVORITE -> {
                remoteTransportDelegate?.takeIf { it.canToggleFavorite() }?.onToggleFavorite()
            }
            SonoraWidgetProvider.ACTION_TOGGLE_SHUFFLE -> {
                sp.setShuffleModeEnabled(!sp.shuffleModeEnabled)
            }
        }
        syncSystemSurfaces()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
            AudioRouteMonitor.onPreferredDeviceLost = null
            AudioRouteMonitor.stop()
        }
        val idleSnapshot = lastWidgetSnapshot.copy(isPlaying = false)
        lastWidgetSnapshot = idleSnapshot
        SonoraWidgetProvider.updateAll(this, idleSnapshot)
        cancelGaplessGap()
        _audioSignalStatus.value = AudioSignalStatus()
        cancelSleepTimer()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        sessionPlayer = null
        exoPlayer = null
        widgetArtworkKey = null
        widgetArtworkBitmap = null
        lastButtonSignature = null
        bitmapLoader?.shutdown()
        bitmapLoader = null
        super.onDestroy()
    }

    companion object {
        private val streamHeaders: MutableMap<String, Map<String, String>> =
            Collections.synchronizedMap(
                object : LinkedHashMap<String, Map<String, String>>(128, 0.75f, true) {
                    override fun removeEldestEntry(
                        eldest: MutableMap.MutableEntry<String, Map<String, String>>?,
                    ): Boolean = size > 128
                },
            )
        private val mainHandler = Handler(Looper.getMainLooper())
        private val _sleepTimerMode = MutableStateFlow<SleepTimerMode>(SleepTimerMode.Off)
        internal val sleepTimerMode: StateFlow<SleepTimerMode> = _sleepTimerMode.asStateFlow()
        private val _audioSignalStatus = MutableStateFlow(AudioSignalStatus())
        internal val audioSignalStatus: StateFlow<AudioSignalStatus> = _audioSignalStatus.asStateFlow()
        private val gaplessEnabled = AtomicBoolean(true)
        private val sleepStoppedByEndOfTrack = AtomicBoolean(false)
        @Volatile
        private var activeInstance: PlaybackService? = null
        @Volatile
        private var remoteTransportDelegate: RemoteTransportDelegate? = null
        @Volatile
        private var lastWidgetSnapshot: WidgetSnapshot = WidgetSnapshot()
        private const val ACTION_TOGGLE_SHUFFLE = "io.github.pzwt4cc.sonora_android.action.TOGGLE_SHUFFLE"
        private const val ACTION_CYCLE_REPEAT = "io.github.pzwt4cc.sonora_android.action.CYCLE_REPEAT"
        private const val ACTION_TOGGLE_FAVORITE = "io.github.pzwt4cc.sonora_android.action.TOGGLE_FAVORITE"
        private val COMMAND_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        private val COMMAND_CYCLE_REPEAT = SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY)
        private val COMMAND_TOGGLE_FAVORITE = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
        @Volatile
        private var sleepRunnable: Runnable? = null
        @Volatile
        private var gaplessGapRunnable: Runnable? = null

        internal fun currentWidgetSnapshot(): WidgetSnapshot = lastWidgetSnapshot

        internal fun handleWidgetAction(action: String): Boolean {
            val svc = activeInstance ?: return false
            if (svc.exoPlayer?.currentMediaItem == null) return false
            if (Looper.myLooper() == Looper.getMainLooper()) {
                svc.handleWidgetControl(action)
            } else {
                mainHandler.post { svc.handleWidgetControl(action) }
            }
            return true
        }

        internal fun updateAudioSignalStatus(transform: (AudioSignalStatus) -> AudioSignalStatus) {
            _audioSignalStatus.value = transform(_audioSignalStatus.value)
        }

        fun setGaplessPlayback(enabled: Boolean) {
            gaplessEnabled.set(enabled)
            if (enabled) cancelGaplessGap()
        }

        private fun cancelGaplessGap() {
            gaplessGapRunnable?.let { mainHandler.removeCallbacks(it) }
            gaplessGapRunnable = null
        }

        internal fun setRemoteTransportDelegate(delegate: RemoteTransportDelegate?) {
            remoteTransportDelegate = delegate
            notifyRemoteTransportChanged()
        }

        fun notifyRemoteTransportChanged() {
            mainHandler.post {
                val svc = activeInstance ?: return@post
                svc.sessionPlayer?.notifyRemoteStateChanged()
                svc.syncSystemSurfaces()
            }
        }

        fun notifyLanguageChanged(context: Context) {
            val appContext = context.applicationContext
            mainHandler.post {
                val svc = activeInstance
                if (svc != null) {
                    svc.lastButtonSignature = null
                    svc.syncSystemSurfaces()
                }
                SonoraWidgetProvider.updateAll(
                    context = appContext,
                    snapshot = currentWidgetSnapshot(),
                    partialControlsOnly = false,
                )
            }
        }

        fun registerStreamHeaders(url: String, headers: Map<String, String>) {
            if (headers.isEmpty()) {
                streamHeaders.remove(url)
            } else {
                streamHeaders[url] = headers.toMap()
            }
        }

        fun setHandleAudioBecomingNoisy(enabled: Boolean) {
            mainHandler.post {
                activeInstance?.exoPlayer?.setHandleAudioBecomingNoisy(enabled)
            }
        }

        fun startSleepCountdown(minutes: Int) {
            val mins = minutes.coerceAtLeast(1)
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            val delayMs = mins.toLong() * 60_000L
            val endElapsed = SystemClock.elapsedRealtime() + delayMs
            val runnable = Runnable {
                sleepRunnable = null
                _sleepTimerMode.value = SleepTimerMode.Off
                activeInstance?.mediaSession?.player?.pause()
            }
            sleepRunnable = runnable
            _sleepTimerMode.value = SleepTimerMode.Countdown(endElapsed)
            mainHandler.postDelayed(runnable, delayMs)
        }

        fun startSleepEndOfTrack() {
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            _sleepTimerMode.value = SleepTimerMode.EndOfTrack
        }

        fun cancelSleepTimer() {
            clearSleepCallback()
            sleepStoppedByEndOfTrack.set(false)
            _sleepTimerMode.value = SleepTimerMode.Off
        }

        fun consumeSleepEndOfTrackStop(): Boolean = sleepStoppedByEndOfTrack.getAndSet(false)

        fun setPreferredOutputDevice(deviceId: String?) {
            val info = deviceId?.let(AudioRouteMonitor::audioDeviceInfoFor)
            val effectiveId = if (info != null) deviceId else null
            AudioRouteMonitor.setPreferredDeviceId(effectiveId)
            mainHandler.post {
                activeInstance?.exoPlayer?.setPreferredAudioDevice(info)
            }
        }

        private fun clearSleepCallback() {
            sleepRunnable?.let { mainHandler.removeCallbacks(it) }
            sleepRunnable = null
        }
    }
}

@OptIn(UnstableApi::class)
private class BitPerfectAudioTrackProvider(
    context: Context,
) : DefaultAudioSink.AudioTrackProvider {
    private val appContext = context.applicationContext
    private val delegate = DefaultAudioTrackProvider()
    @Volatile
    var preferredDevice: AudioDeviceInfo? = null
    private var appliedDevice: AudioDeviceInfo? = null
    private var appliedAttrs: android.media.AudioAttributes? = null

    @Synchronized
    override fun getAudioTrack(
        audioTrackConfig: AudioSink.AudioTrackConfig,
        audioAttributes: AudioAttributes,
        audioSessionId: Int,
    ): AudioTrack {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            applyPreferredMixerAttributes(audioTrackConfig, audioAttributes)
        }
        return try {
            val track = delegate.getAudioTrack(audioTrackConfig, audioAttributes, audioSessionId)
            PlaybackService.updateAudioSignalStatus { cur ->
                cur.copy(
                    sampleRateHz = audioTrackConfig.sampleRate.takeIf { it > 0 } ?: cur.sampleRateHz,
                    bitPerfectMixerActive = appliedDevice != null,
                    active = true,
                )
            }
            track
        } catch (err: RuntimeException) {
            if (appliedDevice != null) {
                Log.w("SonoraPlayback", "AudioTrack failed with bit-perfect mixer; falling back", err)
                clearPreferredMixer()
                PlaybackService.updateAudioSignalStatus { cur -> cur.copy(bitPerfectMixerActive = false) }
                delegate.getAudioTrack(audioTrackConfig, audioAttributes, audioSessionId)
            } else {
                throw err
            }
        }
    }

    @Synchronized
    fun clearPreferredMixer() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val prevDev = appliedDevice
        val prevAttrs = appliedAttrs
        if (prevDev != null && prevAttrs != null) {
            runCatching { manager.clearPreferredMixerAttributes(prevAttrs, prevDev) }
        }
        appliedDevice = null
        appliedAttrs = null
    }

    private fun applyPreferredMixerAttributes(
        config: AudioSink.AudioTrackConfig,
        media3Attrs: AudioAttributes,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val androidAttrs = media3Attrs.audioAttributesV21.audioAttributes
        val targetDevice = preferredDevice
            ?: AudioRouteMonitor.activeOutputDeviceInfo()
            ?: runCatching { manager.getAudioDevicesForAttributes(androidAttrs).firstOrNull() }.getOrNull()

        if (targetDevice == null || config.offload) {
            clearIfDifferent(manager, null, null)
            return
        }

        val matchingAttr = runCatching {
            manager.getSupportedMixerAttributes(targetDevice).firstOrNull { attr ->
                attr.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    mixerFormatMatches(attr.format, config)
            }
        }.getOrNull()

        if (matchingAttr != null) {
            clearIfDifferent(manager, targetDevice, androidAttrs)
            val setOk = runCatching {
                manager.setPreferredMixerAttributes(androidAttrs, targetDevice, matchingAttr)
            }.getOrDefault(false)
            if (setOk) {
                appliedDevice = targetDevice
                appliedAttrs = androidAttrs
            } else {
                appliedDevice = null
                appliedAttrs = null
            }
        } else {
            clearIfDifferent(manager, null, null)
        }
    }

    private fun clearIfDifferent(
        manager: AudioManager,
        nextDevice: AudioDeviceInfo?,
        nextAttrs: android.media.AudioAttributes?,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val prevDev = appliedDevice ?: return
        val prevAttrs = appliedAttrs ?: return
        if (prevDev.id != nextDevice?.id || prevAttrs != nextAttrs) {
            runCatching { manager.clearPreferredMixerAttributes(prevAttrs, prevDev) }
            appliedDevice = null
            appliedAttrs = null
        }
    }

    private fun mixerFormatMatches(
        format: android.media.AudioFormat,
        config: AudioSink.AudioTrackConfig,
    ): Boolean {
        if (format.encoding != config.encoding) return false
        if (format.sampleRate != config.sampleRate) return false
        val configChannels = Integer.bitCount(config.channelConfig)
        return format.channelCount == configChannels ||
            (format.channelMask != 0 && format.channelMask == config.channelConfig)
    }
}

@OptIn(UnstableApi::class)
private class SonoraAudioSink(
    delegate: AudioSink,
    private val eqDataDir: String,
    private val trackProvider: BitPerfectAudioTrackProvider,
) : ForwardingAudioSink(delegate) {
    private var highResBypassedChain = false
    private var configuredEncodingCode = 0
    private var configuredChannels = 0
    private var directScratch: ByteBuffer? = null
    private var pendingDirectBuffer: ByteBuffer? = null
    private var pendingPassthrough = false

    override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) {
        trackProvider.preferredDevice = audioDeviceInfo
        super.setPreferredDevice(audioDeviceInfo)
    }

    override fun configure(
        inputFormat: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        clearPendingBuffer()
        val isHighResPcm = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            Util.isEncodingHighResolutionPcm(inputFormat.pcmEncoding)
        val (bitDepth, encLabel) = when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_8BIT -> 8 to "PCM 8-bit"
            C.ENCODING_PCM_16BIT -> 16 to "PCM 16-bit"
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24 to "PCM 24-bit"
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32 to "PCM 32-bit"
            C.ENCODING_PCM_FLOAT -> 32 to "PCM 32-bit Float"
            else -> 16 to (inputFormat.sampleMimeType ?: "PCM")
        }
        PlaybackService.updateAudioSignalStatus { cur ->
            cur.copy(
                sampleRateHz = inputFormat.sampleRate.coerceAtLeast(0),
                bitDepth = bitDepth,
                channels = inputFormat.channelCount.coerceAtLeast(0),
                encodingLabel = encLabel,
                highResDirectPath = isHighResPcm,
                active = true,
            )
        }
        if (!isHighResPcm) {
            highResBypassedChain = false
            configuredEncodingCode = 0
            configuredChannels = 0
            return
        }
        highResBypassedChain = true
        configuredChannels = inputFormat.channelCount
        configuredEncodingCode = when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_FLOAT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT -> 4
            else -> 0
        }
        if (configuredEncodingCode != 0 &&
            inputFormat.sampleRate > 0 &&
            configuredChannels > 0
        ) {
            runCatching {
                eqAudioConfigure(
                    dataDir = eqDataDir,
                    sampleRate = inputFormat.sampleRate.toUInt(),
                    channels = configuredChannels.toUInt(),
                )
            }.onFailure { err ->
                Log.e("SonoraPlayback", "eqAudioConfigure failed", err)
                highResBypassedChain = false
                configuredEncodingCode = 0
            }
        }
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        pendingDirectBuffer?.let { directOut ->
            val consumed = super.handleBuffer(directOut, presentationTimeUs, encodedAccessUnitCount)
            if (consumed) {
                buffer.position(buffer.limit())
                clearPendingBuffer()
            }
            return consumed
        }
        if (pendingPassthrough) {
            val consumed = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (consumed) {
                pendingPassthrough = false
            }
            return consumed
        }
        val remaining = buffer.remaining()
        if (remaining == 0) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val code = configuredEncodingCode
        val channels = configuredChannels
        val isPassthrough = !highResBypassedChain ||
            code == 0 ||
            channels <= 0 ||
            isCachedPassthrough()
        if (isPassthrough) {
            pendingPassthrough = true
            val consumed = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (consumed) {
                pendingPassthrough = false
            }
            return consumed
        }
        val scratch = ensureDirectScratch(remaining)
        scratch.clear()
        scratch.put(buffer.duplicate())
        scratch.flip()
        val processed = runCatching {
            val ptr = Pointer.nativeValue(Native.getDirectBufferPointer(scratch)).toULong()
            eqAudioProcessPcmPtr(
                ptr = ptr,
                byteLen = remaining.toUInt(),
                encoding = code.toUInt(),
                channels = channels.toUInt(),
            )
        }.onFailure { err ->
            Log.e("SonoraPlayback", "eqAudioProcessPcmPtr failed", err)
            highResBypassedChain = false
            configuredEncodingCode = 0
        }.isSuccess
        if (!processed) {
            pendingPassthrough = true
            val consumed = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            if (consumed) {
                pendingPassthrough = false
            }
            return consumed
        }
        pendingDirectBuffer = scratch
        val consumed = super.handleBuffer(scratch, presentationTimeUs, encodedAccessUnitCount)
        if (consumed) {
            buffer.position(buffer.limit())
            clearPendingBuffer()
        }
        return consumed
    }

    override fun flush() {
        clearPendingBuffer()
        if (highResBypassedChain) {
            runCatching { eqAudioReset() }
        }
        super.flush()
    }

    override fun reset() {
        clearPendingBuffer()
        if (highResBypassedChain) {
            runCatching { eqAudioReset() }
        }
        highResBypassedChain = false
        configuredEncodingCode = 0
        configuredChannels = 0
        PlaybackService.updateAudioSignalStatus { AudioSignalStatus() }
        super.reset()
    }

    override fun release() {
        clearPendingBuffer()
        trackProvider.clearPreferredMixer()
        super.release()
    }

    private fun ensureDirectScratch(capacity: Int): ByteBuffer {
        val current = directScratch
        if (current != null && current.capacity() >= capacity) {
            return current
        }
        val allocated = ByteBuffer.allocateDirect(capacity).order(ByteOrder.LITTLE_ENDIAN)
        directScratch = allocated
        return allocated
    }

    private var lastSinkPassthrough: Boolean = true
    private var lastSinkPassthroughCheckNs: Long = 0L

    private fun isCachedPassthrough(): Boolean {
        val nowNs = System.nanoTime()
        if (lastSinkPassthrough && nowNs - lastSinkPassthroughCheckNs < 100_000_000L) {
            return true
        }
        lastSinkPassthroughCheckNs = nowNs
        return runCatching { eqAudioIsPassthrough() }.getOrDefault(true).also { lastSinkPassthrough = it }
    }

    private fun clearPendingBuffer() {
        pendingDirectBuffer = null
        pendingPassthrough = false
    }
}

@OptIn(UnstableApi::class)
private class SonoraBitmapLoader(
    private val context: Context,
) : BitmapLoader {
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(3))
    private val delegate = DataSourceBitmapLoader(executor, DefaultDataSource.Factory(context))

    override fun supportsMimeType(mimeType: String): Boolean =
        delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        executor.submit(
            Callable {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(512)
                    .allowHardware(false)
                    .build()
                val result = runBlocking { Coil.imageLoader(context).execute(request) }
                val bmp = (result as? SuccessResult)?.drawable.let { it as? BitmapDrawable }?.bitmap
                if (bmp != null) {
                    return@Callable bmp
                }
                if (uri.scheme == LOCAL_ARTWORK_SCHEME) {
                    LocalMusicScanner.loadLocalArtworkBitmap(context, uri, maxEdgePx = 512)
                        ?: throw IllegalStateException("No local artwork for $uri")
                } else {
                    throw IllegalStateException("Failed to load artwork for $uri")
                }
            },
        )

    fun shutdown() {
        executor.shutdown()
    }
}

@OptIn(UnstableApi::class)
private class HeaderAwareHttpDataSource(
    private val headersForUri: (Uri) -> Map<String, String>,
) : DataSource {
    private var active: HttpDataSource? = null
    private val listeners = mutableListOf<TransferListener>()
    private var deezerKey: String? = null
    private var deezerOffset: Long = 0L
    private var deezerSkipBytes: Int = 0
    private var rawBuf: ByteArray? = null
    private var rawBufLen: Int = 0
    private var clearQueue = ByteArray(0)
    private var clearPos: Int = 0
    private var clearEnd: Int = 0
    private var eofReached: Boolean = false
    private var remainingLength: Long = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        active?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (active != null) {
            runCatching { active?.close() }
            active = null
        }
        val headers = headersForUri(dataSpec.uri)
        val userAgent = headers.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
        val dzKey = headers.entries
            .firstOrNull { it.key.equals(DEEZER_KEY_HEADER, ignoreCase = true) }
            ?.value
            ?.trim()
            ?.takeIf { it.length == 32 }
        val extraProperties = headers.filterKeys {
            !it.equals("User-Agent", ignoreCase = true) &&
                !it.equals(DEEZER_KEY_HEADER, ignoreCase = true)
        }

        val dataSource = if (userAgent == null && extraProperties.isEmpty()) {
            defaultHttpFactory.createDataSource()
        } else {
            DefaultHttpDataSource.Factory()
                // Never forward auth headers/cookies across HTTPS -> HTTP downgrade redirects.
                .setAllowCrossProtocolRedirects(extraProperties.isEmpty())
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(15_000)
                .apply {
                    if (userAgent != null) {
                        setUserAgent(userAgent)
                    }
                    if (extraProperties.isNotEmpty()) {
                        setDefaultRequestProperties(extraProperties)
                    }
                }
                .createDataSource()
        }
        listeners.forEach { dataSource.addTransferListener(it) }
        active = dataSource

        rawBufLen = 0
        clearQueue = ByteArray(0)
        clearPos = 0
        clearEnd = 0
        eofReached = false

        if (dzKey == null) {
            deezerKey = null
            deezerOffset = 0L
            deezerSkipBytes = 0
            remainingLength = C.LENGTH_UNSET.toLong()
            return dataSource.open(dataSpec)
        }

        if (rawBuf == null) {
            rawBuf = ByteArray(DEEZER_BLOCK * 16)
        }
        val alignedPos = (dataSpec.position / DEEZER_BLOCK.toLong()) * DEEZER_BLOCK.toLong()
        val skip = (dataSpec.position - alignedPos).toInt()
        val upstreamLen = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            dataSpec.length + skip.toLong()
        }
        val upstreamSpec = dataSpec.buildUpon()
            .setPosition(alignedPos)
            .setLength(upstreamLen)
            .build()
        val opened = dataSource.open(upstreamSpec)
        deezerKey = dzKey
        deezerOffset = alignedPos
        deezerSkipBytes = skip
        remainingLength = dataSpec.length

        return when {
            opened == C.LENGTH_UNSET.toLong() -> C.LENGTH_UNSET.toLong()
            dataSpec.length != C.LENGTH_UNSET.toLong() ->
                minOf(dataSpec.length, (opened - skip.toLong()).coerceAtLeast(0L))
            else -> (opened - skip.toLong()).coerceAtLeast(0L)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val ds = active ?: return C.RESULT_END_OF_INPUT
        val key = deezerKey ?: return ds.read(buffer, offset, length)
        if (length == 0) return 0
        if (remainingLength == 0L) return C.RESULT_END_OF_INPUT
        val buf = rawBuf ?: ByteArray(DEEZER_BLOCK * 16).also { rawBuf = it }

        while (clearPos >= clearEnd) {
            if (eofReached) return C.RESULT_END_OF_INPUT
            val space = buf.size - rawBufLen
            val n = ds.read(buf, rawBufLen, space)
            if (n == C.RESULT_END_OF_INPUT) {
                eofReached = true
                if (rawBufLen > 0) {
                    val tail = buf.copyOf(rawBufLen)
                    val decrypted = deezerDecryptStripes(
                        key,
                        (deezerOffset / DEEZER_BLOCK.toLong()).toULong(),
                        tail,
                    )
                    deezerOffset += rawBufLen.toLong()
                    rawBufLen = 0
                    if (deezerSkipBytes >= decrypted.size) {
                        deezerSkipBytes -= decrypted.size
                    } else {
                        clearQueue = decrypted
                        clearPos = deezerSkipBytes
                        clearEnd = decrypted.size
                        deezerSkipBytes = 0
                    }
                } else {
                    return C.RESULT_END_OF_INPUT
                }
            } else if (n > 0) {
                rawBufLen += n
                val completeBytes = (rawBufLen / DEEZER_BLOCK) * DEEZER_BLOCK
                if (completeBytes > 0) {
                    val chunk = buf.copyOfRange(0, completeBytes)
                    val decrypted = deezerDecryptStripes(
                        key,
                        (deezerOffset / DEEZER_BLOCK.toLong()).toULong(),
                        chunk,
                    )
                    val leftover = rawBufLen - completeBytes
                    if (leftover > 0) {
                        System.arraycopy(buf, completeBytes, buf, 0, leftover)
                    }
                    rawBufLen = leftover
                    deezerOffset += completeBytes.toLong()
                    if (deezerSkipBytes >= decrypted.size) {
                        deezerSkipBytes -= decrypted.size
                    } else {
                        clearQueue = decrypted
                        clearPos = deezerSkipBytes
                        clearEnd = decrypted.size
                        deezerSkipBytes = 0
                    }
                }
            }
        }

        var toCopy = minOf(length, clearEnd - clearPos)
        if (remainingLength != C.LENGTH_UNSET.toLong()) {
            toCopy = minOf(toCopy.toLong(), remainingLength).toInt()
        }
        System.arraycopy(clearQueue, clearPos, buffer, offset, toCopy)
        clearPos += toCopy
        if (remainingLength != C.LENGTH_UNSET.toLong()) {
            remainingLength -= toCopy.toLong()
        }
        return toCopy
    }

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
            deezerKey = null
            clearQueue = ByteArray(0)
            rawBufLen = 0
        }
    }

    companion object {
        private const val DEEZER_BLOCK = 2048
        private const val DEEZER_KEY_HEADER = "X-Sonora-Deezer-Key"
        private val defaultHttpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
    }
}
