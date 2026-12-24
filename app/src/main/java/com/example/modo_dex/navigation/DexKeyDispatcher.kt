package com.example.modo_dex.navigation

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

/**
 * Normalized hardware remote/keyboard commands consumed by Modo DEX screens and player.
 */
enum class DexKeyCommand {
    PLAY_PAUSE,
    SEEK_BACKWARD,
    SEEK_FORWARD,
    VOLUME_UP,
    VOLUME_DOWN,
    TOGGLE_MUTE,
    TOGGLE_FULLSCREEN,
    TOGGLE_COMMENTS,
    TOGGLE_EPISODES,
    NEXT_EPISODE,
    PREV_EPISODE,
    BACK,
    CONFIRM,
}

object DexKeyDispatcher {
    fun parseDownCommand(event: KeyEvent): DexKeyCommand? {
        if (event.type != KeyEventType.KeyDown) return null
        return parseKeyCode(event.nativeKeyEvent.keyCode)
    }

    fun parseKeyCode(keyCode: Int): DexKeyCommand? = when (keyCode) {
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        AndroidKeyEvent.KEYCODE_SPACE,
        -> DexKeyCommand.PLAY_PAUSE

        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> DexKeyCommand.SEEK_BACKWARD
        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> DexKeyCommand.SEEK_FORWARD
        AndroidKeyEvent.KEYCODE_MEDIA_NEXT -> DexKeyCommand.NEXT_EPISODE
        AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS -> DexKeyCommand.PREV_EPISODE
        AndroidKeyEvent.KEYCODE_M -> DexKeyCommand.TOGGLE_MUTE
        AndroidKeyEvent.KEYCODE_F -> DexKeyCommand.TOGGLE_FULLSCREEN
        AndroidKeyEvent.KEYCODE_C -> DexKeyCommand.TOGGLE_COMMENTS
        AndroidKeyEvent.KEYCODE_E -> DexKeyCommand.TOGGLE_EPISODES
        AndroidKeyEvent.KEYCODE_ESCAPE,
        AndroidKeyEvent.KEYCODE_BACK,
        -> DexKeyCommand.BACK

        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
        AndroidKeyEvent.KEYCODE_ENTER,
        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
        -> DexKeyCommand.CONFIRM

        else -> null
    }
}
