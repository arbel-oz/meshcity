package com.citymesh.poc.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.chat.ChatKind
import com.citymesh.poc.chat.ChatLine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DARK_SENDERS =
    listOf(0xFF5CD6FF, 0xFFFF8FC7, 0xFFFFE066, 0xFFB79CFF, 0xFF63F0C3, 0xFFFF9E80, 0xFF9CC4FF, 0xFFD4F06A).map(::Color)
private val LIGHT_SENDERS =
    listOf(0xFF00658A, 0xFFA3216B, 0xFF735C00, 0xFF6039B5, 0xFF006B52, 0xFFA63A17, 0xFF2456B0, 0xFF4B6600).map(::Color)

/** A phone keeps the same colour everywhere. */
@Composable
internal fun senderColor(originId: Int): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = if (isDark) DARK_SENDERS else LIGHT_SENDERS
    return colors[originId.mod(colors.size)]
}

/** The name to show for a phone that may not have said its name yet. */
@Composable
internal fun senderName(
    name: String?,
    originId: Int,
): String = name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_unnamed, originId)

/** One line of the chat room: a message with its details under it, or a run marker. */
@Composable
internal fun ChatLineView(
    line: ChatLine,
    sender: String,
    modifier: Modifier = Modifier,
) {
    if (line.kind == ChatKind.RUN_STARTED || line.kind == ChatKind.RUN_ENDED) {
        val text = if (line.kind == ChatKind.RUN_STARTED) R.string.chat_run_started else R.string.chat_run_ended
        Text(
            stringResource(text, timeOf(line.atMs)),
            modifier.fillMaxWidth().padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    val nameColor = if (line.isMine) colors.secondary else senderColor(line.originId)
    val handle = stringResource(R.string.chat_sender, sender)
    val text = if (line.kind == ChatKind.TEST) testText(line) else line.text
    val time = timeOf(line.atMs)
    Column(modifier.fillMaxWidth()) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = nameColor, fontWeight = FontWeight.Bold)) { append(handle) }
                append(' ')
                // Isolated, so a Hebrew message does not reorder the name and the time around it.
                append('\u2068')
                append(text)
                append('\u2069')
            },
            color = colors.onBackground,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.chat_details, time, details(line)),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** DATA carries no text (SPEC §4.1), so a fixed phrase stands in for it; the details say "test". */
@Composable
private fun testText(line: ChatLine): String {
    val phrases = stringArrayResource(R.array.test_phrases)
    return phrases[(line.originId * 5 + line.seq).mod(phrases.size)]
}

@Composable
private fun details(line: ChatLine): String {
    val path =
        when {
            line.isMine && line.kind == ChatKind.TEST -> stringResource(R.string.chat_sent)
            line.isMine && line.heardByIds.isEmpty() -> stringResource(R.string.chat_no_relay_yet)
            line.isMine ->
                pluralStringResource(R.plurals.chat_heard_by, line.heardByIds.size, line.heardByIds.size)
            line.hops == 0 -> stringResource(R.string.chat_direct)
            else -> pluralStringResource(R.plurals.chat_relays, line.hops, line.hops)
        }
    val signal = line.rssiDbm?.let { stringResource(R.string.chat_signal, path, it) } ?: path
    return if (line.kind == ChatKind.TEST) stringResource(R.string.chat_test, line.seq, signal) else signal
}

@Composable
private fun timeOf(atMs: Long): String {
    val format = remember { SimpleDateFormat("HH:mm:ss", Locale.ROOT) }
    return remember(atMs) { format.format(Date(atMs)) }
}
