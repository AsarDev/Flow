package io.github.aedev.flow.player.audio

import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import io.github.aedev.flow.service.Media3MusicService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * MeeTune-style music volume boost (100%–300%) backed by Android's [LoudnessEnhancer]
 * on the active [Media3MusicService] audio session. Releases the effect when disabled.
 */
object MusicVolumeBoost {
    private const val TAG = "MusicVolumeBoost"
    private const val MAX_BOOST_PERCENT = 300
    private const val MIN_BOOST_PERCENT = 100

    private val _percent = MutableStateFlow(MIN_BOOST_PERCENT)
    val percent: StateFlow<Int> = _percent.asStateFlow()

    private var enhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    fun setPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_BOOST_PERCENT, MAX_BOOST_PERCENT)
        _percent.value = clamped
        apply(clamped)
    }

    private fun apply(percent: Int) {
        val gainMb = boostGainMillibels(percent / 100f)
        if (gainMb <= 0) {
            release()
            return
        }
        val sessionId = Media3MusicService.currentAudioSessionId
        if (sessionId == 0) {
            Log.d(TAG, "No active music audio session yet; boost ${percent}% deferred")
            return
        }
        try {
            val current = enhancer
            if (current != null && attachedSessionId == sessionId) {
                current.setTargetGain(gainMb)
                current.enabled = true
            } else {
                release()
                enhancer =
                    LoudnessEnhancer(sessionId).apply {
                        setTargetGain(gainMb)
                        enabled = true
                    }
                attachedSessionId = sessionId
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply LoudnessEnhancer (${gainMb}mB)", e)
            release()
        }
    }

    fun release() {
        runCatching { enhancer?.release() }
        enhancer = null
        attachedSessionId = 0
    }
}
