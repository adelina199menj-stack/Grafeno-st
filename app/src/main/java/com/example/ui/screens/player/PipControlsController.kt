package com.example.ui.screens.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import com.example.R

/**
 * Shared control contract allowing Picture-in-Picture RemoteActions to drive
 * either the native ExoPlayer instance or the WebEmbed bridge without duplicating logic.
 */
data class PipPlaybackActions(
    val onTogglePlayPause: () -> Unit,
    val onSeekBySeconds: (Int) -> Unit,
)

data class PipControlState(
    val isPlaying: Boolean,
    val canSeek: Boolean,
    val seekSeconds: Int,
    val title: String,
    val subtitle: String,
)

object PipControlsController {
    const val ACTION_PIP_CONTROL = "com.example.player.ACTION_PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "control_type"

    const val CONTROL_REWIND = 1
    const val CONTROL_PLAY_PAUSE = 2
    const val CONTROL_FORWARD = 3

    private const val REQ_CODE_REWIND = 3101
    private const val REQ_CODE_PLAY_PAUSE = 3102
    private const val REQ_CODE_FORWARD = 3103

    fun buildClampedAspectRatio(rawRatio: Float): Rational {
        val clamped = if (rawRatio.isFinite()) rawRatio.coerceIn(1f / 2.3f, 2.3f) else (16f / 9f)
        return Rational((clamped * 1000).toInt().coerceAtLeast(1), 1000)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildParams(
        context: Context,
        aspectRatio: Float,
        sourceRect: Rect?,
        state: PipControlState,
        autoEnterEnabled: Boolean,
    ): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(buildClampedAspectRatio(aspectRatio))
            .setActions(buildRemoteActions(context, state))

        sourceRect?.takeIf { !it.isEmpty }?.let { builder.setSourceRectHint(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (state.title.isNotBlank()) builder.setTitle(state.title)
            if (state.subtitle.isNotBlank()) builder.setSubtitle(state.subtitle)
        }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildRemoteActions(
        context: Context,
        state: PipControlState,
    ): List<RemoteAction> {
        val safeSeek = state.seekSeconds.coerceIn(5, 60)

        val rewindAction = RemoteAction(
            Icon.createWithResource(context, R.drawable.ic_pip_replay),
            "Retroceder ${safeSeek}s",
            "Retroceder $safeSeek segundos",
            createBroadcastIntent(context, REQ_CODE_REWIND, CONTROL_REWIND),
        ).apply {
            isEnabled = state.canSeek
        }

        val playPauseLabel = if (state.isPlaying) "Pausar" else "Reproducir"
        val playPauseIcon = if (state.isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
        val playPauseAction = RemoteAction(
            Icon.createWithResource(context, playPauseIcon),
            playPauseLabel,
            playPauseLabel,
            createBroadcastIntent(context, REQ_CODE_PLAY_PAUSE, CONTROL_PLAY_PAUSE),
        ).apply {
            isEnabled = true
        }

        val forwardAction = RemoteAction(
            Icon.createWithResource(context, R.drawable.ic_pip_forward),
            "Adelantar ${safeSeek}s",
            "Adelantar $safeSeek segundos",
            createBroadcastIntent(context, REQ_CODE_FORWARD, CONTROL_FORWARD),
        ).apply {
            isEnabled = state.canSeek
        }

        return listOf(rewindAction, playPauseAction, forwardAction)
    }

    private fun createBroadcastIntent(
        context: Context,
        requestCode: Int,
        controlType: Int,
    ): PendingIntent {
        val intent = Intent(ACTION_PIP_CONTROL).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
