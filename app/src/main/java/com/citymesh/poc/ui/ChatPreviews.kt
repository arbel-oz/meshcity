package com.citymesh.poc.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.citymesh.poc.chat.ChatKind
import com.citymesh.poc.chat.ChatLine
import com.citymesh.poc.chat.ChatPhone
import com.citymesh.poc.chat.ChatState
import com.citymesh.poc.chat.RunTally
import com.citymesh.poc.contract.Capabilities

private const val T0 = 1_798_600_000_000

private val PHONES = listOf(ChatPhone(2, "dana", T0, -58), ChatPhone(3, "yossi", T0, -87), ChatPhone(5, null, T0))

private val LINES =
    listOf(
        ChatLine(1, ChatKind.PERSON, T0, 2, 1, "dana", "Anyone near the park gate?", hops = 0, rssiDbm = -58),
        ChatLine(2, ChatKind.PERSON, T0 + 9_000, 1, 1, "noam", "Yes, by the fountain", true, heardByIds = setOf(2, 3)),
        ChatLine(3, ChatKind.PERSON, T0 + 21_000, 3, 1, "yossi", "אני בדרך, חמש דקות", hops = 2, rssiDbm = -87),
        ChatLine(4, ChatKind.RUN_STARTED, T0 + 40_000),
        ChatLine(5, ChatKind.TEST, T0 + 41_000, 2, 1, hops = 0, rssiDbm = -61),
        ChatLine(6, ChatKind.TEST, T0 + 42_000, 1, 1, isMine = true),
        ChatLine(7, ChatKind.TEST, T0 + 43_000, 5, 1, hops = 1, rssiDbm = -84),
        ChatLine(8, ChatKind.RUN_ENDED, T0 + 60_000, tally = RunTally(sent = 1, received = 2, relayed = 1)),
        ChatLine(9, ChatKind.PERSON, T0 + 71_000, 1, 2, "noam", "Test done, that worked well", true),
    )

@Composable
private fun Sample(
    isDark: Boolean,
    lines: List<ChatLine>,
    draft: String = "",
    canSend: Boolean = true,
    phones: List<ChatPhone> = PHONES,
) {
    MeshTheme(isDark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreen("noam", phones, unread = 0, HomeTab.CHAT, onTabChange = {}) {
                ChatScreen(
                    chat = ChatState(lines, PHONES.associateBy { it.originId }),
                    myName = "noam",
                    filter = ChatFilter.ALL,
                    onFilterChange = {},
                    draft = draft,
                    onDraftChange = {},
                    canSend = canSend,
                    isAlone = phones.isEmpty(),
                    onSend = {},
                )
            }
        }
    }
}

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun ChatDarkPreview() = Sample(isDark = true, LINES, draft = "See you there")

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun ChatLightPreview() = Sample(isDark = false, LINES)

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun ChatPausedPreview() = Sample(isDark = true, LINES.take(7), canSend = false)

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun ChatEmptyPreview() = Sample(isDark = true, emptyList(), phones = emptyList())

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun SetupPreview() =
    MeshTheme(isDark = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SetupScreen(
                SetupState(
                    nameText = "noam",
                    originIdText = "1",
                    capabilities = Capabilities(true, true, true, 1650),
                    missingPermissions = emptyList(),
                    isBluetoothOn = true,
                    isLocationOk = true,
                    isBatteryUnrestricted = false,
                    location = LocationState.NO_PERMISSION,
                ),
                onNameChange = {},
                onOriginIdChange = {},
                onGrantPermissions = {},
                onAllowBackground = {},
                onAllowLocation = {},
                onStart = {},
            )
        }
    }
