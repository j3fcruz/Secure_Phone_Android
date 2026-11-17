package com.patronhubdevs.securephone.feature.dialer

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Key(val digit: Char, val letters: String, val spoken: String)

private val keys = listOf(
    listOf(Key('1', "", "1"), Key('2', "ABC", "2, A B C"), Key('3', "DEF", "3, D E F")),
    listOf(Key('4', "GHI", "4, G H I"), Key('5', "JKL", "5, J K L"), Key('6', "MNO", "6, M N O")),
    listOf(Key('7', "PQRS", "7, P Q R S"), Key('8', "TUV", "8, T U V"), Key('9', "WXYZ", "9, W X Y Z")),
    listOf(Key('*', "", "Star"), Key('0', "+", "0, plus on long press"), Key('#', "", "Pound")),
)

private fun tone(c: Char) = when (c) {
    in '0'..'9' -> ToneGenerator.TONE_DTMF_0 + (c - '0'); '*' -> ToneGenerator.TONE_DTMF_S; else -> ToneGenerator.TONE_DTMF_P
}

/**
 * 12-key pad. Long-press: 0 -> '+', 1 -> voicemail. Keys scale with available space (phones/tablets/foldables)
 * and keep a >= 56dp touch target. Local DTMF tones are optional and play through the system tone generator.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialPad(
    onKey: (Char) -> Unit,
    onVoicemail: () -> Unit,
    tones: Boolean,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val gen = remember(tones) { if (tones) runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() else null }
    DisposableEffect(gen) { onDispose { gen?.release() } }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 12.dp
        val fromWidth: Dp = (maxWidth - gap * 2) / 3 - 8.dp
        val fromHeight: Dp = if (maxHeight.value.isFinite()) (maxHeight - gap * 3) / 4 else 88.dp
        val size = minOf(fromWidth, fromHeight, 88.dp).coerceAtLeast(56.dp)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { k ->
                        Column(
                            Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .semantics { contentDescription = k.spoken }
                                .combinedClickable(
                                    onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); gen?.startTone(tone(k.digit), 90); onKey(k.digit) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        when (k.digit) { '0' -> onKey('+'); '1' -> onVoicemail(); else -> onKey(k.digit) }
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(k.digit.toString(), fontSize = (size.value * 0.38f).sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
                            if (k.letters.isNotEmpty()) Text(k.letters, fontSize = (size.value * 0.14f).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
