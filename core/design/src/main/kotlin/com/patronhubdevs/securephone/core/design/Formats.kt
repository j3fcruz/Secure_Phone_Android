package com.patronhubdevs.securephone.core.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.ui.graphics.vector.ImageVector
import com.patronhubdevs.securephone.core.common.model.CallType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object Formats {
    fun dateTime(ms: Long): String {
        val z = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(z)
        val today = LocalDate.now()
        return when (z.toLocalDate()) {
            today -> time
            today.minusDays(1) -> "Yesterday, $time"
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(z) + ", " + time
        }
    }

    fun duration(totalSec: Long): String {
        val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun typeLabel(t: CallType) = when (t) {
        CallType.INCOMING -> "Incoming"; CallType.OUTGOING -> "Outgoing"; CallType.MISSED -> "Missed"
        CallType.REJECTED -> "Declined"; CallType.BLOCKED -> "Blocked"
    }

    fun typeIcon(t: CallType): ImageVector = when (t) {
        CallType.INCOMING -> Icons.AutoMirrored.Filled.CallReceived; CallType.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        CallType.MISSED -> Icons.AutoMirrored.Filled.CallMissed; CallType.REJECTED -> Icons.Filled.CallEnd; CallType.BLOCKED -> Icons.Filled.Block
    }
}
