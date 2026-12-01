package com.nova.iptv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        // Rail sections as defined by SettingsSection (SettingsScreen.kt). EPG, Support Vesper
        // and About stopped being sections in a995e96: they are headings inside TV Guide/General.
        listOf(
            "Playlists", "Appearance", "TV Guide", "Player", "Subtitles", "Remote Control", "Parental", "Recordings", "General",
        ).forEach { label ->
            // The active section repeats its label as the pane heading; the rail entry comes first.
            rule.onAllNodesWithText(label).onFirst().performScrollTo().assertIsDisplayed()
        }

        // EPG sources live in the TV Guide pane, below the grid options (the pane scrolls).
        rule.onAllNodesWithText("TV Guide").onFirst().performClick()
        rule.onNodeWithText("EPG").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Add and download").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Choose XML file").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("No custom sources. The playlist provider source is used when available.")
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithText("Not set · press OK to type").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("https://example.com/guide.xml")
        rule.onNodeWithText("https://example.com/guide.xml").assertIsDisplayed()

        // Support Vesper and About are headings (upper-cased) at the end of General.
        rule.onAllNodesWithText("General").onFirst().performClick()
        rule.onNodeWithText("SUPPORT VESPER").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("ABOUT").performScrollTo().assertIsDisplayed()
    }
}
