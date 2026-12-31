package nl.jordy.iptv.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.media3.common.util.UnstableApi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import nl.jordy.iptv.data.settings.FrameRateMatch

/**
 * Asks the tv for a display mode that fits the video's frame rate while the player is open, and gives
 * the tv its own choice back when it closes. [fallbackFps] stands in while the stream doesn't say.
 */
@OptIn(UnstableApi::class)
@Composable
fun MatchFrameRate(player: ExoPlayer, enabled: Boolean, fallbackFps: Float?) {
    val view = LocalView.current
    DisposableEffect(player, enabled, fallbackFps) {
        val window = view.context.findActivity()?.window
        if (!enabled || window == null) return@DisposableEffect onDispose { }
        val original = window.attributes.preferredDisplayModeId
        fun apply() {
            val known = player.videoFormat?.frameRate?.takeIf { it > 0f }
            val fps = known ?: fallbackFps ?: return
            val display = view.display ?: return
            val modes = display.supportedModes.map { FrameRateMatch.Mode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
            val current = display.mode.let { FrameRateMatch.Mode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
            val target = FrameRateMatch.pick(modes, current, fps)
            Log.i("FrameRate", "video ${known ?: "?"} fps (using $fps), screen ${current.refresh} Hz → ${target?.refresh?.let { "$it Hz" } ?: "stays"}")
            if (target == null || target.id == window.attributes.preferredDisplayModeId) return
            window.attributes = window.attributes.also { it.preferredDisplayModeId = target.id }
        }
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) = apply()
            override fun onVideoSizeChanged(videoSize: VideoSize) = apply()
        }
        player.addListener(listener)
        apply()
        onDispose {
            player.removeListener(listener)
            if (window.attributes.preferredDisplayModeId != original) {
                window.attributes = window.attributes.also { it.preferredDisplayModeId = original }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
