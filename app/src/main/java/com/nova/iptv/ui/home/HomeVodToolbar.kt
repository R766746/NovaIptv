package com.nova.iptv.ui.home

import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.theme.inkOn
import com.nova.iptv.ui.theme.LocalNovaPalette
import kotlinx.coroutines.delay

internal enum class VodSort(@StringRes val labelRes: Int) {
    PROVIDER(R.string.sort_provider),
    TITLE(R.string.sort_title_az),
    NEWEST(R.string.sort_newest),
}


@Composable
internal fun VodToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    sort: VodSort,
    onSort: (VodSort) -> Unit,
    liveMode: Boolean = false,
    contentHasFocus: Boolean = false,
    resumeTick: Int = 0,
    onExit: () -> Unit = {},
    /** Opens the cross-catalogue Ask Vesper search with what is typed here. */
    onSearchAll: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searchFocused by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    val searchFieldFocus = remember { FocusRequester() }
    val searchIconFocus = remember { FocusRequester() }
    val clearSearchFocus = remember { FocusRequester() }
    val sortIconFocus = remember { FocusRequester() }
    val askAllFocus = remember { FocusRequester() }
    val firstSortFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            withFrameNanos { }
            runCatching { searchFieldFocus.requestFocus() }
        }
    }
    var toolbarHasFocus by remember { mutableStateOf(false) }
    // Latch so Search stays reachable after Up. Tying canFocus to
    // contentHasFocus bounced immediately: Up made the grid lose hasFocus,
    // which disabled Search, which kicked focus back to the row.
    var toolbarUnlocked by remember { mutableStateOf(false) }
    LaunchedEffect(resumeTick) { toolbarUnlocked = false }
    LaunchedEffect(contentHasFocus, resumeTick) {
        if (contentHasFocus) toolbarUnlocked = true
    }
    val toolbarFocusEnabled = toolbarUnlocked || toolbarHasFocus || searchOpen || sortOpen
    // Back from the toolbar (nothing open) hands focus back to the content
    // pane instead of triggering the app exit dialog.
    BackHandler(enabled = sortOpen || searchOpen || toolbarHasFocus) {
        when {
            sortOpen -> {
                sortOpen = false
                runCatching { sortIconFocus.requestFocus() }
            }
            searchOpen -> {
                keyboard?.hide()
                if (query.isBlank()) searchOpen = false
                onExit()
            }
            else -> onExit()
        }
    }
    LaunchedEffect(sortOpen) {
        if (sortOpen) {
            // Wait for the popup content to attach before requesting focus,
            // otherwise the menu opens with nothing selected.
            withFrameNanos { }
            delay(30)
            runCatching { firstSortFocus.requestFocus() }
        }
    }
    Box(
        modifier
            .padding(end = 16.dp)
            .onFocusChanged { toolbarHasFocus = it.hasFocus }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                when {
                    searchFocused && code == KeyEvent.KEYCODE_DPAD_RIGHT && event.type == KeyEventType.KeyDown -> {
                        runCatching { if (query.isNotEmpty()) clearSearchFocus.requestFocus() else askAllFocus.requestFocus() }
                        true
                    }
                    else -> false
                }
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (searchOpen) {
                TvTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier
                        .width(if (query.isNotEmpty()) 208.dp else 250.dp)
                        .focusRequester(searchFieldFocus)
                        .focusProperties {
                            canFocus = toolbarFocusEnabled
                            right = if (query.isNotEmpty()) clearSearchFocus else askAllFocus
                        }
                        .onPreviewKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && event.type == KeyEventType.KeyDown) {
                                runCatching { if (query.isNotEmpty()) clearSearchFocus.requestFocus() else askAllFocus.requestFocus() }
                                true
                            } else false
                        }
                        .onFocusChanged { searchFocused = it.isFocused }
                        .background(colors.surface2.copy(alpha = 0.94f), RoundedCornerShape(0.dp))
                        .border(1.dp, if (searchFocused) colors.accent else colors.muted.copy(alpha = 0.4f), RoundedCornerShape(0.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    decorationBox = @Composable { inner ->
                        Box {
                            if (query.isEmpty()) Text(stringResource(R.string.search_posters_hint), color = colors.muted, fontSize = 14.sp)
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    ToolbarIconButton(
                        icon = Icons.Default.Close,
                        description = stringResource(R.string.clear_search),
                        onClick = {
                            onQueryChange("")
                            searchOpen = false
                            runCatching { searchIconFocus.requestFocus() }
                        },
                        focusEnabled = toolbarFocusEnabled,
                        modifier = Modifier
                            .focusRequester(clearSearchFocus)
                            .focusProperties { left = searchFieldFocus; right = askAllFocus },
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            // For remotes without a SEARCH key: the way from a tab into the cross-catalogue search.
            AskAllButton(
                expanded = searchOpen,
                onClick = {
                    keyboard?.hide()
                    onSearchAll(query)
                },
                focusEnabled = toolbarFocusEnabled,
                modifier = Modifier
                    .focusRequester(askAllFocus)
                    .focusProperties {
                        canFocus = toolbarFocusEnabled
                        if (searchOpen) left = if (query.isNotEmpty()) clearSearchFocus else searchFieldFocus
                        right = searchIconFocus
                    },
            )
            Spacer(Modifier.width(8.dp))
            ToolbarIconButton(
                icon = Icons.Default.Search,
                description = stringResource(R.string.cd_search),
                active = searchOpen,
                onClick = {
                    if (searchOpen) {
                        keyboard?.hide()
                        searchOpen = false
                    } else {
                        searchOpen = true
                    }
                    sortOpen = false
                },
                focusEnabled = toolbarFocusEnabled,
                modifier = Modifier
                    .focusRequester(searchIconFocus)
                    .focusProperties {
                        canFocus = toolbarFocusEnabled
                        left = askAllFocus
                        right = sortIconFocus
                    },
            )
            Spacer(Modifier.width(8.dp))
            ToolbarIconButton(
                icon = Icons.AutoMirrored.Filled.Sort,
                description = stringResource(
                    R.string.sort_posters,
                    stringResource(if (liveMode && sort == VodSort.NEWEST) R.string.sort_channel_number else sort.labelRes),
                ),
                active = sortOpen,
                onClick = { sortOpen = !sortOpen },
                focusEnabled = toolbarFocusEnabled,
                modifier = Modifier
                    .focusRequester(sortIconFocus)
                    .focusProperties {
                        canFocus = toolbarFocusEnabled
                        left = searchIconFocus
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.type == KeyEventType.KeyDown) {
                            runCatching { searchIconFocus.requestFocus() }
                            true
                        } else false
                    },
            )
        }
        if (sortOpen) {
            // A focusable Popup renders in its own window layer: the poster
            // grid can never draw over it and the D-pad enters it directly.
            // Opens below the toolbar, so the menu never covers the buttons it came from.
            val belowToolbar = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.roundToPx() }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, belowToolbar),
                onDismissRequest = {
                    sortOpen = false
                    runCatching { sortIconFocus.requestFocus() }
                },
                properties = PopupProperties(focusable = true),
            ) {
                GlassPanel(Modifier.width(196.dp)) {
                    Column(Modifier.padding(8.dp)) {
                        Text(
                            stringResource(R.string.sort_by).uppercase(),
                            color = LocalNovaPalette.current.accent,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp),
                        )
                        VodSort.entries.forEach { option ->
                            SortMenuItem(
                                label = stringResource(
                                    if (liveMode && option == VodSort.NEWEST) R.string.sort_channel_number else option.labelRes,
                                ),
                                selected = option == sort,
                                onClick = {
                                    onSort(option)
                                    sortOpen = false
                                    runCatching { sortIconFocus.requestFocus() }
                                },
                                // Opens on the current choice, not always the first one.
                                modifier = if (option == sort) Modifier.focusRequester(firstSortFocus) else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Search all (Ask Vesper)": the full label while the search field is open, the icon otherwise. */
@Composable
private fun AskAllButton(
    expanded: Boolean,
    onClick: () -> Unit,
    focusEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    val label = stringResource(R.string.search_all_ask_vesper)
    Row(
        modifier
            .height(42.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .testTag("search_all_ask_vesper")
            .focusProperties { canFocus = focusEnabled }
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.05f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = colors.surface2.copy(alpha = 0.45f),
                showBorder = false,
            )
            .dpadClickable(onClick = onClick)
            .padding(horizontal = if (expanded) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = if (focused) onTint else colors.accent,
            modifier = Modifier.size(20.dp),
        )
        if (expanded) {
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                color = if (focused) onTint else colors.onBackground,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ToolbarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    Box(
        modifier
            .size(42.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .focusProperties { canFocus = focusEnabled }
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.05f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = if (active) colors.surface2.copy(alpha = 0.85f) else colors.surface2.copy(alpha = 0.45f),
                showBorder = false,
            )
            .dpadClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (focused) onTint else colors.onBackground,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun SortMenuItem(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    var focused by remember { mutableStateOf(false) }
    val onTint = inkOn(colors.accent)
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusHighlight(
                focusedScale = 1.0f,
                cornerRadius = 0.dp,
                tint = colors.accent,
                unfocusedTint = if (selected) colors.accent.copy(alpha = 0.12f) else Color.Transparent,
                showBorder = false,
            )
            .clip(RoundedCornerShape(0.dp))
            .dpadClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (selected) "✓  $label" else label,
            color = if (focused) onTint else colors.onBackground,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

