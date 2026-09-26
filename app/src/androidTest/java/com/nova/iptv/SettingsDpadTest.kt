package com.nova.iptv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.ui.settings.SettingsScreen
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Rule
import org.junit.Test

class SettingsDpadTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everySectionLabelIsReachable() {
        rule.setContent {
            TvViewport {
                NovaTheme(AppSettings(firstRunDone = true)) {
                    SettingsScreen(
                        settings = AppSettings(firstRunDone = true),
                        playlists = listOf(Playlist("playlist-1", "My playlist", PlaylistType.M3U)),
                        groups = emptyList(),
                        onUpdate = {},
                        onAdd = {},
                        onRefresh = {},
                        onDelete = {},
                        onPin = {},
                        verifyPin = { true },
                        onExport = {},
                        onRestore = {},
                        onEpgNow = {},
                        onClearCaches = {},
                        onDiagnostics = {},
                        onReset = {},
                    )
                }
            }
        }
        listOf(
            "Playlists", "EPG", "Appearance", "TV Guide", "Player",
            "Parental", "Recordings", "General", "Subscription", "About",
        ).forEach { label ->
            // The active section can repeat its label as the pane heading.
            rule.onAllNodesWithText(label).onFirst().assertIsDisplayed()
        }
        rule.onAllNodesWithText("EPG").onFirst().performClick()
        rule.onNodeWithText("Add and download").assertIsDisplayed()
        rule.onNodeWithText("Choose XML file").assertIsDisplayed()
        rule.onNodeWithText("No custom sources. The playlist provider source is used when available.").assertIsDisplayed()
        rule.onNodeWithText("Press OK to type").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("https://example.com/guide.xml")
        rule.onNodeWithText("https://example.com/guide.xml").assertIsDisplayed()
    }
}
