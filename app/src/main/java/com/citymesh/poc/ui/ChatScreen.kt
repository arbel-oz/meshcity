package com.citymesh.poc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.chat.ChatKind
import com.citymesh.poc.chat.ChatLine
import com.citymesh.poc.chat.ChatPhone
import com.citymesh.poc.chat.ChatState
import com.citymesh.poc.contract.Constants
import kotlinx.coroutines.launch

private const val MAX_CHAR_BYTES = 4
private const val ALMOST_FULL_BYTES = 30

/**
 * The chat room: messages from people and, live, the messages of test runs. Stateless apart from
 * the scroll position. [canSend] is false during a run, so chat cannot change a measurement.
 */
@Composable
fun ChatScreen(
    chat: ChatState,
    myName: String,
    filter: ChatFilter,
    onFilterChange: (ChatFilter) -> Unit,
    draft: String,
    onDraftChange: (String) -> Unit,
    canSend: Boolean,
    isAlone: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChatFilter.entries.forEach { entry ->
                FilterChip(
                    selected = entry == filter,
                    onClick = { onFilterChange(entry) },
                    label = { Text(stringResource(labelOf(entry))) },
                )
            }
        }
        val lines = remember(chat.lines, filter) { filter.apply(chat.lines) }
        if (lines.isEmpty()) {
            EmptyRoom(filter, Modifier.weight(1f))
        } else {
            Lines(lines, chat.phones, myName, Modifier.weight(1f))
        }
        if (canSend) hintOf(draft, isAlone)?.let { Hint(stringResource(it)) }
        Composer(draft, onDraftChange, canSend, onSend)
    }
}

/** What the writer should know before sending, or null. */
private fun hintOf(
    draft: String,
    isAlone: Boolean,
): Int? {
    val bytesLeft = Constants.MAX_CHAT_BYTES - draft.toByteArray(Charsets.UTF_8).size
    return when {
        bytesLeft < MAX_CHAR_BYTES -> R.string.chat_full
        bytesLeft < ALMOST_FULL_BYTES -> R.string.chat_almost_full
        isAlone -> R.string.chat_alone
        else -> null
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.labelMedium,
    )
}

private fun labelOf(filter: ChatFilter): Int =
    when (filter) {
        ChatFilter.ALL -> R.string.chat_filter_all
        ChatFilter.PEOPLE -> R.string.chat_filter_people
        ChatFilter.TESTS -> R.string.chat_filter_tests
    }

@Composable
private fun EmptyRoom(
    filter: ChatFilter,
    modifier: Modifier = Modifier,
) {
    val isTests = filter == ChatFilter.TESTS
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (isTests) R.string.chat_empty_tests_title else R.string.chat_empty_title),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(if (isTests) R.string.chat_empty_tests_text else R.string.chat_empty_text),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** Newest line at the bottom. Follows new lines unless the reader has scrolled up. */
@Composable
private fun Lines(
    lines: List<ChatLine>,
    phones: Map<Int, ChatPhone>,
    myName: String,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var isFollowing by remember { mutableStateOf(true) }
    var openId by rememberSaveable { mutableLongStateOf(0) }
    val newest = lines.last()
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { isScrolling ->
            if (!isScrolling) isFollowing = listState.firstVisibleItemIndex == 0
        }
    }
    LaunchedEffect(newest.id) {
        val isMyMessage = newest.isMine && newest.kind == ChatKind.PERSON
        if (isFollowing || isMyMessage) listState.scrollToItem(0)
    }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            items(lines.asReversed(), key = { it.id }, contentType = { it.kind }) { line ->
                val name = if (line.isMine) myName else line.name ?: phones[line.originId]?.name
                ChatLineView(
                    line,
                    senderName(name, line.originId),
                    isOpen = line.id == openId,
                    onToggle = { openId = if (line.id == openId) 0 else line.id },
                )
            }
        }
        if (!isFollowing) {
            Text(
                stringResource(R.string.chat_to_newest),
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button) {
                        isFollowing = true
                        scope.launch { listState.scrollToItem(0) }
                    }.padding(horizontal = 20.dp, vertical = 14.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    canSend: Boolean,
    onSend: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (!canSend) {
        Text(
            stringResource(R.string.chat_paused),
            Modifier.fillMaxWidth().background(colors.surfaceVariant).padding(16.dp),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    val isReady = draft.isNotBlank()
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.weight(1f),
            textStyle =
                MaterialTheme.typography.bodyLarge.copy(
                    color = colors.onBackground,
                    textDirection = TextDirection.Content, // Hebrew is typed from the right.
                ),
            cursorBrush = SolidColor(colors.primary),
            maxLines = 4,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (isReady) onSend() }),
            decorationBox = { field ->
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .border(1.dp, colors.outline, RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            stringResource(R.string.chat_hint),
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    field()
                }
            },
        )
        SendButton(isReady, onSend)
    }
}

@Composable
private fun SendButton(
    isReady: Boolean,
    onSend: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.chat_send)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (isReady) colors.primary else colors.surfaceVariant)
            .clickable(enabled = isReady, role = Role.Button, onClick = onSend)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.chat_send_symbol),
            Modifier.clearAndSetSemantics {},
            color = if (isReady) colors.onPrimary else colors.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}
