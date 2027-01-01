package com.citymesh.poc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.chat.ChatPhone

/** Frame around the chat room and the lab: who I am, who is nearby, and the two tabs. */
@Composable
fun HomeScreen(
    myName: String,
    nearby: List<ChatPhone>,
    unread: Int,
    tab: HomeTab,
    onTabChange: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (HomeTab) -> Unit,
) {
    var isShowingPhones by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.home_title),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.chat_handle, myName),
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NearbyButton(nearby.size, onClick = { isShowingPhones = true })
        }
        Row(Modifier.padding(horizontal = 8.dp)) {
            HomeTab.entries.forEach { entry ->
                TabLabel(
                    entry,
                    entry == tab,
                    if (entry == HomeTab.CHAT) unread else 0,
                    onClick = { onTabChange(entry) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f)) { content(tab) }
    }
    if (isShowingPhones) PhonesDialog(nearby, onClose = { isShowingPhones = false })
}

@Composable
private fun NearbyButton(
    count: Int,
    onClick: () -> Unit,
) {
    val color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(
            pluralStringResource(R.plurals.home_nearby, count, count),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun TabLabel(
    tab: HomeTab,
    isSelected: Boolean,
    unread: Int,
    onClick: () -> Unit,
) {
    val name = stringResource(if (tab == HomeTab.CHAT) R.string.home_chat else R.string.home_lab)
    val label = if (unread > 0) stringResource(R.string.home_unread, name, unread) else name
    val isStrong = isSelected || unread > 0
    Box(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (isSelected) stringResource(R.string.home_tab_selected, label) else label,
            color = if (isStrong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isStrong) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun PhonesDialog(
    nearby: List<ChatPhone>,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.home_phones_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (nearby.isEmpty()) Text(stringResource(R.string.home_phones_none))
                nearby.forEach { PhoneLine(it) }
            }
        },
    )
}

@Composable
private fun PhoneLine(phone: ChatPhone) {
    val signal =
        when (SignalLevel.of(phone.rssiDbm)) {
            SignalLevel.STRONG -> R.string.signal_strong
            SignalLevel.MEDIUM -> R.string.signal_medium
            SignalLevel.WEAK -> R.string.signal_weak
            null -> R.string.signal_relayed
        }
    Column {
        Text(
            stringResource(R.string.home_phone_line, senderName(phone.name, phone.originId), phone.originId),
            color = senderColor(phone.originId),
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(signal), style = MaterialTheme.typography.bodySmall)
    }
}
