package io.github.pzwt4cc.sonora_android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import io.github.pzwt4cc.sonora_android.MainActivity
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.localizedContext
import io.github.pzwt4cc.sonora_android.player.PlaybackService

internal data class WidgetSnapshot(
    val hasTrack: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val canToggleFavorite: Boolean = false,
    val isFavorite: Boolean = false,
    val artwork: Bitmap? = null,
)

abstract class BaseSonoraWidgetProvider(
    private val layoutRes: Int,
    private val hasShuffleButton: Boolean = false,
    private val hasSeparateArtClick: Boolean = false,
) : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val snapshot = PlaybackService.currentWidgetSnapshot()
        SonoraWidgetProvider.updateProviderWidgets(
            context = context,
            manager = appWidgetManager,
            appWidgetIds = appWidgetIds,
            snapshot = snapshot,
            layoutRes = layoutRes,
            hasShuffleButton = hasShuffleButton,
            hasSeparateArtClick = hasSeparateArtClick,
            partial = false,
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in SonoraWidgetProvider.CONTROL_ACTIONS) return
        if (!PlaybackService.handleWidgetAction(action)) {
            val openApp = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(openApp)
        }
    }
}

class SonoraWidgetProvider : BaseSonoraWidgetProvider(
    layoutRes = R.layout.sonora_widget,
) {
    companion object {
        internal const val ACTION_PREV = "io.github.pzwt4cc.sonora_android.widget.PREV"
        internal const val ACTION_PLAY_PAUSE = "io.github.pzwt4cc.sonora_android.widget.PLAY_PAUSE"
        internal const val ACTION_NEXT = "io.github.pzwt4cc.sonora_android.widget.NEXT"
        internal const val ACTION_TOGGLE_FAVORITE = "io.github.pzwt4cc.sonora_android.widget.TOGGLE_FAVORITE"
        internal const val ACTION_TOGGLE_SHUFFLE = "io.github.pzwt4cc.sonora_android.widget.TOGGLE_SHUFFLE"

        internal val CONTROL_ACTIONS = setOf(
            ACTION_PREV,
            ACTION_PLAY_PAUSE,
            ACTION_NEXT,
            ACTION_TOGGLE_FAVORITE,
            ACTION_TOGGLE_SHUFFLE,
        )

        private const val WIDGET_ART_PX = 288
        private const val WIDGET_ART_RADIUS_PX = 42f

        internal fun updateAll(
            context: Context,
            snapshot: WidgetSnapshot,
            partialControlsOnly: Boolean = false,
        ) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            updateClass(context, manager, SonoraWidgetProvider::class.java, snapshot, R.layout.sonora_widget, false, false, partialControlsOnly)
            updateClass(context, manager, SonoraSquareWidgetProvider::class.java, snapshot, R.layout.sonora_widget_square, false, false, partialControlsOnly)
            updateClass(context, manager, SonoraLargeWidgetProvider::class.java, snapshot, R.layout.sonora_widget_large, true, true, partialControlsOnly)
        }

        private fun updateClass(
            context: Context,
            manager: AppWidgetManager,
            cls: Class<out AppWidgetProvider>,
            snapshot: WidgetSnapshot,
            layoutRes: Int,
            hasShuffleButton: Boolean,
            hasSeparateArtClick: Boolean,
            partial: Boolean,
        ) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isEmpty()) return
            updateProviderWidgets(context, manager, ids, snapshot, layoutRes, hasShuffleButton, hasSeparateArtClick, partial)
        }

        internal fun updateProviderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            snapshot: WidgetSnapshot,
            layoutRes: Int,
            hasShuffleButton: Boolean,
            hasSeparateArtClick: Boolean,
            partial: Boolean,
        ) {
            val views = RemoteViews(context.packageName, layoutRes)
            if (!partial) {
                val title = if (snapshot.hasTrack && snapshot.title.isNotBlank()) snapshot.title else "Sonora"
                val artist = when {
                    snapshot.hasTrack && snapshot.artist.isNotBlank() -> snapshot.artist
                    snapshot.hasTrack -> "Sonora"
                    else -> localizedContext(context).getString(R.string.widget_empty_subtitle)
                }
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)

                if (snapshot.artwork != null && !snapshot.artwork.isRecycled) {
                    views.setImageViewBitmap(R.id.widget_artwork, snapshot.artwork)
                    views.setViewVisibility(R.id.widget_artwork, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_artwork_placeholder, View.GONE)
                } else {
                    views.setViewVisibility(R.id.widget_artwork, View.GONE)
                    views.setViewVisibility(R.id.widget_artwork_placeholder, View.VISIBLE)
                }
            }

            views.setImageViewResource(
                R.id.widget_play_pause,
                if (snapshot.isPlaying) R.drawable.ic_sonora_pause else R.drawable.ic_sonora_play,
            )

            if (snapshot.hasTrack && snapshot.canToggleFavorite) {
                views.setViewVisibility(R.id.widget_heart, View.VISIBLE)
                views.setImageViewResource(
                    R.id.widget_heart,
                    if (snapshot.isFavorite) R.drawable.ic_sonora_heart_filled else R.drawable.ic_sonora_heart,
                )
            } else {
                views.setViewVisibility(R.id.widget_heart, View.GONE)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (snapshot.hasTrack) {
                    putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
                }
            }
            val openPending = PendingIntent.getActivity(
                context,
                100,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            if (!partial) {
                views.setOnClickPendingIntent(R.id.widget_open_area, openPending)
                if (hasSeparateArtClick) {
                    views.setOnClickPendingIntent(R.id.widget_art_container, openPending)
                }
            }

            // Route controls directly to PlaybackService so Flyme's broadcast freezer cannot skip them.
            val playPausePending = if (snapshot.hasTrack) {
                servicePendingIntent(
                    context = context,
                    action = ACTION_PLAY_PAUSE,
                    requestCode = if (snapshot.isPlaying) 112 else 102,
                    foregroundService = !snapshot.isPlaying,
                )
            } else {
                openPending
            }
            views.setOnClickPendingIntent(R.id.widget_play_pause, playPausePending)

            if (!partial) {
                views.setOnClickPendingIntent(
                    R.id.widget_prev,
                    if (snapshot.hasTrack) servicePendingIntent(context, ACTION_PREV, 101, false) else openPending,
                )
                views.setOnClickPendingIntent(
                    R.id.widget_next,
                    if (snapshot.hasTrack) servicePendingIntent(context, ACTION_NEXT, 103, false) else openPending,
                )
                views.setOnClickPendingIntent(
                    R.id.widget_heart,
                    if (snapshot.hasTrack) servicePendingIntent(context, ACTION_TOGGLE_FAVORITE, 104, false) else openPending,
                )
            }

            if (hasShuffleButton) {
                views.setInt(
                    R.id.widget_shuffle,
                    "setImageAlpha",
                    if (snapshot.shuffleEnabled) 255 else 120,
                )
                if (!partial) {
                    views.setOnClickPendingIntent(
                        R.id.widget_shuffle,
                        if (snapshot.hasTrack) servicePendingIntent(context, ACTION_TOGGLE_SHUFFLE, 105, false) else openPending,
                    )
                }
            }

            if (partial) {
                manager.partiallyUpdateAppWidget(appWidgetIds, views)
            } else {
                manager.updateAppWidget(appWidgetIds, views)
            }
        }

        private fun servicePendingIntent(
            context: Context,
            action: String,
            requestCode: Int,
            foregroundService: Boolean,
        ): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).setAction(action)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (foregroundService) {
                PendingIntent.getForegroundService(context, requestCode, intent, flags)
            } else {
                PendingIntent.getService(context, requestCode, intent, flags)
            }
        }

        // Scale and round artwork once so all 3 widgets stay crisp and safely under Binder IPC limits.
        internal fun roundArtworkForWidget(source: Bitmap): Bitmap {
            val safeSource = if (source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                source
            }
            val out = Bitmap.createBitmap(WIDGET_ART_PX, WIDGET_ART_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val shader = BitmapShader(safeSource, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val srcW = safeSource.width.toFloat().coerceAtLeast(1f)
            val srcH = safeSource.height.toFloat().coerceAtLeast(1f)
            val scale = maxOf(WIDGET_ART_PX / srcW, WIDGET_ART_PX / srcH)
            val dx = (WIDGET_ART_PX - srcW * scale) * 0.5f
            val dy = (WIDGET_ART_PX - srcH * scale) * 0.5f
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, dy)
            }
            shader.setLocalMatrix(matrix)
            paint.shader = shader
            canvas.drawRoundRect(
                RectF(0f, 0f, WIDGET_ART_PX.toFloat(), WIDGET_ART_PX.toFloat()),
                WIDGET_ART_RADIUS_PX,
                WIDGET_ART_RADIUS_PX,
                paint,
            )
            return out
        }
    }
}

class SonoraSquareWidgetProvider : BaseSonoraWidgetProvider(
    layoutRes = R.layout.sonora_widget_square,
)

class SonoraLargeWidgetProvider : BaseSonoraWidgetProvider(
    layoutRes = R.layout.sonora_widget_large,
    hasShuffleButton = true,
    hasSeparateArtClick = true,
)
