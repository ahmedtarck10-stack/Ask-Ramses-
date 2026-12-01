package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/**
 * Tactile haptic feedback controller for Ramses AI chat, 3D statue swipes,
 * and resizable split-sheet interactions. Uses View.performHapticFeedback when
 * available and falls back safely to Compose HapticFeedback.
 */
class RamsesHapticController(
    private val view: View,
    private val composeHaptic: HapticFeedback
) {
    fun performLightTap() {
        val handled = runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                HapticFeedbackConstants.KEYBOARD_PRESS
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            view.performHapticFeedback(constant)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun performToggleTick() {
        val handled = runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun performSendPulse() {
        val handled = runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            view.performHapticFeedback(constant)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }

    fun performModelSwipeDetent() {
        val handled = runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun performSheetDragStart() {
        val handled = runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_START
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            view.performHapticFeedback(constant)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }

    fun performSheetSnapDetent() {
        val handled = runCatching {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_END
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            view.performHapticFeedback(constant)
        }.getOrDefault(false)
        if (!handled) {
            runCatching { composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }
}

@Composable
fun rememberRamsesHaptics(): RamsesHapticController {
    val view = LocalView.current
    val composeHaptic = LocalHapticFeedback.current
    return remember(view, composeHaptic) {
        RamsesHapticController(view = view, composeHaptic = composeHaptic)
    }
}
