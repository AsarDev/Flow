package io.github.aedev.flow.ui.screens.playon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Remote linked-device playback was removed along with local Device Sync. */
data class RemotePeer(
    val name: String = "",
)

data class RemoteBarState(
    val session: Boolean = false,
) {
    fun shows(
        activeMiniPlayer: Any?,
        hasActiveVideo: Boolean,
        musicDismissed: Boolean,
        isShortsRoute: Boolean,
    ): Boolean = false
}

@HiltViewModel
class PlayOnViewModel
    @Inject
    constructor() : ViewModel() {
        private val _barState = MutableStateFlow(RemoteBarState())
        val barState: StateFlow<RemoteBarState> = _barState.asStateFlow()

        private val _elsewhere = MutableStateFlow<RemotePeer?>(null)
        val elsewhere: StateFlow<RemotePeer?> = _elsewhere.asStateFlow()

        val hasDevices: StateFlow<Boolean> = MutableStateFlow(false)
        val active: StateFlow<Boolean> = MutableStateFlow(false)
        val musicStarted: kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow()

        fun open() = Unit

        fun openForVideo() = Unit

        fun openForMusic() = Unit

        fun dismiss() = Unit

        fun resumeHere() = Unit
    }

val LocalPlayOn = staticCompositionLocalOf<PlayOnViewModel?> { null }

fun remoteSlot(
    activeMiniPlayer: Any? = null,
    remoteSession: Any? = null,
): RemoteBarState = RemoteBarState()

@Composable
fun PlayOnHost(
    onManageDevices: () -> Unit = {},
) = Unit

@Composable
fun PlayOnButton(
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    buttonSize: Dp = 40.dp,
    iconSize: Dp = 24.dp,
) = Unit

@Composable
fun RemoteMiniBar(
    bounds: Any? = null,
    containerHeightPx: Float = 0f,
    restingBottomPx: () -> Float = { 0f },
    dockShiftPx: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) = Unit

@Composable
fun PlayingElsewhereBanner(
    modifier: Modifier = Modifier,
) = Unit
