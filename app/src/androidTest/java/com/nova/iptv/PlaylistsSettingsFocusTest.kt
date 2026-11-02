package com.nova.iptv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Playlist
import com.nova.iptv.domain.model.PlaylistType
import com.nova.iptv.ui.settings.SettingsScreen
import com.nova.iptv.ui.theme.NovaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * `Settings -> Playlists` on a 1080p Android TV, i.e. a 960x540 dp panel (Onn 4K / Mi Box class).
 *
 * The card for the active playlist carries five actions — Edit, Channels, Provider status, Update
 * now, Delete — and `SettingsScreen` gives that card only ~326 dp of usable width at this viewport
 * (220 dp sidebar + `weight(1.35f)` center `GlassPanel`). As a plain `Row` the strip crushed
 * "Update now" to ~27 dp (label gone) and "Delete" to 0 dp. A 0 dp button is invisible but still
 * focusable, so a viewer walking the card with the D-pad could land on nothing and press OK — and
 * open "Delete playlist?", the most destructive thing in Settings.
 *
 * The card is a `FlowRow` now (`SettingsComponents.kt:309-341`) and the center `GlassPanel` answers
 * D-pad Left with the active rail entry (`SettingsScreen.kt:1209-1216`), so the strip wraps inside
 * the card and one Left press leaves the pane. These tests pin all four halves of that contract:
 * every action keeps its natural width, its label is actually drawn, Left exits to the rail, and
 * Delete only fires after it is focused *and* confirmed.
 *
 * Widths are asserted in dp, never px: `TvViewport`'s `ForcedSize` may lay the TV screens out at a
 * different density than the test device (CI runs a portrait phone emulator), so a raw px threshold
 * would not mean the same thing on CI and on the TV. The 100 dp [DENSITY_PROBE] Box converts px to
 * dp with the density the layout pass really used.
 */
class PlaylistsSettingsFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val playlist = Playlist(id = "xtream-1", name = "Test Xtream Playlist", type = PlaylistType.XTREAM)

    private var addClicks = 0
    private var refreshes = 0
    private var channelEditorClicks = 0
    private var providerStatusClicks = 0
    private var deletes = 0

    @Test
    fun deletingPlaylistShowsInlineProgressAndHidesActions() {
        rule.setPlaylistsSettings(deletingIds = setOf(playlist.id))

        rule.onNodeWithText("Delete…").assertIsDisplayed()
        rule.onNode(actionButton("Update now")).assertDoesNotExist()
        rule.onNodeWithText(DELETE_CONFIRM_TITLE).assertDoesNotExist()
    }

    @Test
    fun cardActionButtonsStayWideAndVisible() {
        rule.setPlaylistsSettings()
        val pxPerDp = rule.pxPerDp()

        PLAYLIST_ACTIONS.forEach { label ->
            val button = rule.onNode(actionButton(label))
            val widthDp = button.fetchSemanticsNode("No \"$label\" action in the active playlist card")
                .boundsInRoot.width / pxPerDp
            assertTrue(
                "\"$label\" is ${widthDp.toInt()} dp wide at the 960.dp TV viewport. Every playlist card " +
                    "action must keep its natural width (> $MIN_ACTION_WIDTH_DP dp): a narrower button means the " +
                    "action strip stopped wrapping in a FlowRow and is squeezing or hiding a focusable control.",
                widthDp > MIN_ACTION_WIDTH_DP,
            )
            // A 0 dp button is clipped away by the card's own `.clip(...)` and stops being displayed.
            button.assertIsDisplayed()
        }

        // The label of the button the field report singled out has to be drawn, not just laid out.
        rule.onNode(hasText("Update now"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun leftArrowFromCardActionsReturnsFocusToTheActiveRailEntry() {
        rule.setPlaylistsSettings()

        // Focus a card action the deterministic way. `performClick` runs FocusKit's
        // `focusTarget.requestFocus()` before the action (`FocusKit.kt:388-390`), so the start of
        // the walk does not depend on how the FlowRow happened to wrap on this device.
        rule.onNode(actionButton("Update now")).performClick()
        rule.waitForIdle()
        rule.awaitFocusedOn("Update now")
        assertEquals("the click must reach the button it targets", 1, refreshes)

        // Walk Left. From the middle of a row the neighbour takes focus; from a row's leftmost
        // button there is no candidate to the left, and the GlassPanel `exit` property must answer
        // with the rail entry. However the strip wrapped, the walk has to end on "Playlists".
        val path = mutableListOf("Update now")
        repeat(MAX_LEFT_PRESSES) {
            if (rule.focusedLabel() == RAIL_PLAYLISTS) return@repeat
            rule.pressOnFocused(Key.DirectionLeft)
            path += rule.focusedLabel().orEmpty()
        }

        assertEquals(
            "D-pad Left inside the playlist card must land on the active rail entry; focus path: $path",
            RAIL_PLAYLISTS,
            rule.focusedLabel(),
        )
        // The rail entry, not the pane heading that repeats the same label.
        rule.onAllNodesWithText(RAIL_PLAYLISTS).onFirst().assertIsFocused()
    }

    @Test
    fun okOnAnotherActionDeletesNothingAndDeleteNeedsASecondPress() {
        rule.setPlaylistsSettings()

        // 1) OK belongs to the focused button only. Before the fix an invisible (0 dp) "Delete"
        //    sat in the same focus chain, so an OK aimed at a neighbour could end up deleting.
        rule.onNode(actionButton("Update now")).performClick()
        rule.waitForIdle()
        rule.awaitFocusedOn("Update now")
        assertEquals(1, refreshes)
        rule.pressOnFocused(Key.DirectionCenter)
        assertEquals(
            "OK while \"Update now\" holds focus must refresh that playlist and fire nothing else " +
                "(card actions must stay focus-gated)",
            listOf(2, 0, 0, 0, 0),
            listOf(refreshes, channelEditorClicks, providerStatusClicks, addClicks, deletes),
        )
        rule.onNodeWithText(DELETE_CONFIRM_TITLE).assertDoesNotExist()

        // 2) Focused + OK on "Delete" asks, it does not remove: `pendingDelete` opens the
        //    confirmation and `onDelete` only runs from inside it.
        rule.onNode(actionButton("Delete")).performClick()
        rule.waitForIdle()
        assertEquals("the first OK on Delete must only open the confirmation", 0, deletes)
        rule.onNodeWithText(DELETE_CONFIRM_TITLE).assertIsDisplayed()
        rule.onNodeWithText("Remove ${playlist.name}", substring = true).assertIsDisplayed()

        // ConfirmDialog parks focus on "Cancel" (`Components.kt:969-972`), so confirming takes a
        // deliberate Right + OK; nothing in the card is reachable while the dialog is up.
        rule.awaitFocusedOn("Cancel")
        // Target the dialog's focused Cancel button directly: the underlying playlist card remains
        // composed behind the dialog and may have its own focused semantics node on the emulator.
        rule.pressKeyOn("Cancel", Key.DirectionRight)
        // Both the covered card and dialog can retain focused semantics, so scope the assertion
        // and OK event to the Delete action beneath this dialog's unique title.
        rule.awaitDialogActionFocused("Delete")
        rule.pressDialogAction("Delete", Key.DirectionCenter)
        rule.waitForIdle()
        assertEquals(1, deletes)
        rule.onNodeWithText(DELETE_CONFIRM_TITLE).assertDoesNotExist()
    }

    // ---- helpers -------------------------------------------------------------------------

    /** A card action = a FocusButton row (clickable, focusable) merged with its own label. */
    private fun actionButton(label: String): SemanticsMatcher = hasText(label) and hasClickAction()

    /**
     * The real screen at the real proportions: [SettingsScreen] owns the sidebar/center weights,
     * so the card is constrained exactly as it is on the TV. `refreshingIds` stays empty, which is
     * what makes the "Update now" branch render instead of the "Updating… / Cancel" pair.
     */
    private fun ComposeContentTestRule.setPlaylistsSettings(deletingIds: Set<String> = emptySet()) {
        setContent {
            TvViewport {
                Box(Modifier.fillMaxSize()) {
                    NovaTheme(AppSettings(firstRunDone = true)) {
                        SettingsScreen(
                            settings = AppSettings(firstRunDone = true),
                            playlists = listOf(playlist),
                            activePlaylistId = playlist.id,
                            groups = emptyList(),
                            deletingIds = deletingIds,
                            onUpdate = {},
                            onAdd = { addClicks++ },
                            onRefresh = { refreshes++ },
                            onDelete = { deletes++ },
                            onChannelEditor = { channelEditorClicks++ },
                            onProviderStatus = { providerStatusClicks++ },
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
                    // Laid out in the same pass as the panel, so its px width / 100 is the dp scale.
                    Spacer(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(DENSITY_PROBE_DP.dp)
                            .testTag(DENSITY_PROBE),
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeContentTestRule.pxPerDp(): Float {
        val probePx = onNodeWithTag(DENSITY_PROBE)
            .fetchSemanticsNode("Density probe missing: the test content must keep its 100.dp Box")
            .boundsInRoot.width
        assertTrue("the density probe measured $probePx px for $DENSITY_PROBE_DP dp", probePx > 0f)
        return probePx / DENSITY_PROBE_DP
    }

    /**
     * The dialog and the covered settings screen may both expose focused nodes. Bind its button to
     * an ancestor subtree that contains the dialog's unique title instead of assuming global focus
     * semantics are exclusive across Compose roots.
     */
    private fun dialogActionButton(label: String): SemanticsMatcher =
        actionButton(label) and hasAnyAncestor(hasAnyDescendant(hasText(DELETE_CONFIRM_TITLE)))

    /** Label of whatever holds focus right now, read straight out of the semantics tree. */
    private fun ComposeContentTestRule.focusedLabel(): String? =
        onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun ComposeContentTestRule.assertFocusedOn(label: String) {
        onAllNodes(actionButton(label) and isFocused()).assertCountEquals(1)
    }

    /**
     * Focus moves through `Modifier.dpadClickable`'s `combinedClickable`, which requests focus and
     * then fires; on a cold CI emulator the window can still be gaining focus when the click is
     * processed, so wait for it (bounded) before asserting — same guard as `GuideDpadTest`.
     */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeContentTestRule.awaitFocusedOn(label: String, timeoutMs: Long = 5_000) {
        runCatching {
            waitUntil(timeoutMs) {
                onAllNodes(actionButton(label) and isFocused()).fetchSemanticsNodes().isNotEmpty()
            }
        }
        assertFocusedOn(label)
    }

    @OptIn(ExperimentalTestApi::class)
    private fun ComposeContentTestRule.awaitDialogActionFocused(label: String, timeoutMs: Long = 5_000) {
        val matcher = dialogActionButton(label) and isFocused()
        waitUntil(timeoutMs) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(matcher).assertCountEquals(1)
    }

    /** Press on the dialog action scoped by its title, like a remote does in the confirmation. */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeContentTestRule.pressDialogAction(label: String, key: Key) {
        onNode(dialogActionButton(label) and isFocused()).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    /** Press on the node that actually has focus, like a remote does. */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeContentTestRule.pressOnFocused(key: Key) {
        onAllNodes(isFocused()).onFirst().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    /** Target a named focused action when multiple roots (such as a Dialog and its screen) coexist. */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeContentTestRule.pressKeyOn(label: String, key: Key) {
        onNode(actionButton(label) and isFocused()).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private companion object {
        const val DENSITY_PROBE = "settings_density_probe"
        const val DENSITY_PROBE_DP = 100

        /** `FocusButton`'s own `defaultMinSize(minHeight = 48.dp)`; a narrower button is squashed. */
        const val MIN_ACTION_WIDTH_DP = 48f

        const val RAIL_PLAYLISTS = "Playlists"
        const val DELETE_CONFIRM_TITLE = "Delete playlist?"
        const val MAX_LEFT_PRESSES = 5

        /** `PlaylistsPane`'s active-card strip for an Xtream playlist (`SettingsComponents.kt:313-341`). */
        val PLAYLIST_ACTIONS = listOf("Edit", "Channels", "Provider status", "Update now", "Delete")
    }
}
