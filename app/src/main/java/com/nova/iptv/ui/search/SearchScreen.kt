package com.nova.iptv.ui.search

import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import com.nova.iptv.nav.TvLazyRow
import com.nova.iptv.nav.focusHighlight
import com.nova.iptv.ui.components.LogoTile
import com.nova.iptv.ui.components.PosterCard
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import androidx.tv.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.nova.iptv.R
import com.nova.iptv.core.util.ActivePlaylistPolicy
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.domain.usecase.SearchCatalogUseCase
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.nav.dpadClickable
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: androidx.lifecycle.SavedStateHandle,
    search: SearchCatalogUseCase,
    settings: SettingsRepository,
    playlists: PlaylistRepository,
) : ViewModel() {
    /** Starts with the Ask Vesper chip's query when one opened the screen. */
    val query = MutableStateFlow(savedStateHandle.get<String>("q").orEmpty())

    val clock24h = settings.settings

    /**
     * The browsing scope is only re-resolved when it actually changes. Without
     * `distinctUntilChanged` every unrelated settings write (clock format, player preferences,
     * any datastore update) restarted the whole multi-category search.
     */
    private val scopeId = combine(
        settings.settings,
        playlists.browsingScopes(),
    ) { current, available ->
        ActivePlaylistPolicy.resolve(current.lastPlaylistId, available.map { it.id })
    }.distinctUntilChanged()

    val results = combine(
        query.debounce(SEARCH_DEBOUNCE_MS).map(String::trim).distinctUntilChanged(),
        scopeId,
    ) { q, playlistId -> q to playlistId }
        .flatMapLatest { (q, playlistId) ->
            if (q.length < MIN_SEARCH_LENGTH || playlistId.isBlank()) {
                flowOf(emptyList())
            } else {
                // A search fills its lanes in steps (channels, then movies, then series). Shown
                // one by one, every typed letter tore the poster rows down and rebuilt them three
                // times, which on a 2 GB TV dropped frames for seconds. Lanes that arrive close
                // together are shown as one update; a slow lane still appears on its own.
                search.query(playlistId, q).debounce(LANE_SETTLE_MS).catch { emit(emptyList()) }
            }
        }
        // Kept for the life of the screen (not only while visible): coming back from a title page
        // must show the same rows at once, not re-run the search and rebuild the lanes one by one
        // under the viewer's focus.
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private companion object {
        /**
         * Typing pause before a search runs. A TV remote's on-screen keyboard takes about half a
         * second per letter, so a shorter wait searched (and rebuilt the results) on every letter.
         */
        const val SEARCH_DEBOUNCE_MS = 450L

        /** How long a search waits for its next lane before showing what it has. */
        const val LANE_SETTLE_MS = 250L

        /** FTS prefix indexes start at two characters; below that the term list is scanned. */
        const val MIN_SEARCH_LENGTH = 2
    }
}

@Composable
fun SearchRoute(
    onPlay: (PlayTarget) -> Unit,
    onDetail: (String, String) -> Unit,
    onBack: () -> Unit,
    vm: SearchViewModel = hiltViewModel(),
) {
    val hits by vm.results.collectAsStateWithLifecycle()
    val settings by vm.clock24h.collectAsStateWithLifecycle()
    val text by vm.query.collectAsStateWithLifecycle()
    val colors = LocalNovaPalette.current
    val focus = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    // Opened from a chip: focus the results, not the keyboard, so the query runs immediately.
    val openedWithQuery = remember { text.isNotBlank() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (!openedWithQuery) runCatching { focus.requestFocus() }
    }
    val firstResultFocus = remember { FocusRequester() }
    // Until the viewer presses a key, focus follows the first result: more lanes (Movies, Series,
    // close matches) arrive after the first one and can change which row is first.
    var userMoved by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Grouped once per result set: reading the query recomposes this screen on every keypress, and
    // a fresh map each time made every result row recompose with it.
    val groups = remember(hits) { searchRows(hits) }
    val resultsListState = rememberLazyListState()
    LaunchedEffect(groups, fieldFocused) {
        if (fieldFocused && groups.isNotEmpty()) resultsListState.scrollToItem(0)
    }
    val firstHitKey = groups.values.firstOrNull()?.firstOrNull()?.let { it.kind + it.id }
    var firstResultHasFocus by remember { mutableStateOf(false) }
    // The result the viewer opened: Back from its page returns focus to that card.
    var returnHitKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val returnFocus = remember { FocusRequester() }
    var returnHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val key = returnHitKey ?: return@LaunchedEffect
        repeat(RETURN_FOCUS_ATTEMPTS) {
            if (returnHasFocus) {
                returnHitKey = null
                return@LaunchedEffect
            }
            withFrameNanos { }
            if (searchRows(vm.results.value).values.any { row -> row.any { it.kind + it.id == key } }) {
                runCatching { returnFocus.requestFocus() }
            }
            kotlinx.coroutines.delay(FIRST_RESULT_FOCUS_RETRY_MS)
        }
        returnHitKey = null
    }
    // Results take focus when a chip (here or on Home) supplied the query, not while typing.
    var autoFocusResults by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(openedWithQuery) }
    LaunchedEffect(autoFocusResults, firstHitKey) {
        if (autoFocusResults && firstHitKey != null && !userMoved && returnHitKey == null) {
            // The first card sits in a row inside the results list and is composed a frame or two
            // later: keep asking briefly until it really has focus.
            repeat(FIRST_RESULT_FOCUS_ATTEMPTS) {
                if (firstResultHasFocus || userMoved) return@LaunchedEffect
                withFrameNanos { }
                runCatching { firstResultFocus.requestFocus() }
                kotlinx.coroutines.delay(FIRST_RESULT_FOCUS_RETRY_MS)
            }
        }
    }
    val ctx = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val clearSearchDescription = stringResource(R.string.clear_search)
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            vm.query.value = spoken
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .onPreviewKeyEvent {
                if (it.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) userMoved = true
                if (it.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_SEARCH) {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    runCatching { voice.launch(intent) }
                    true
                } else false
            },
    ) {
        NovaTopBar(settings.clock24h)
        TvTextField(
            value = text,
            onValueChange = {
                vm.query.value = it
            },
            modifier = Modifier
                .padding(horizontal = 28.dp, vertical = 8.dp)
                .fillMaxWidth()
                .background(colors.surface2, RoundedCornerShape(8.dp))
                // Visible when D-pad Up comes back from the results.
                .border(1.dp, if (fieldFocused) colors.accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(8.dp))
                .padding(14.dp)
                .focusRequester(focus)
                .onFocusChanged { fieldFocused = it.isFocused }
                .onPreviewKeyEvent { ev ->
                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                        ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                        groups.isNotEmpty()
                    ) {
                        userMoved = true
                        runCatching { firstResultFocus.requestFocus() }
                        true
                    } else {
                        false
                    }
                },
            textStyle = TextStyle(color = colors.onBackground, fontSize = 18.sp),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
            singleLine = true,
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (text.isEmpty()) Text(stringResource(R.string.ask_vesper_hint), color = colors.muted, fontSize = 16.sp, maxLines = 1)
                        inner()
                    }
                    if (text.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .semantics {
                                    contentDescription = clearSearchDescription
                                    role = Role.Button
                                }
                                .dpadClickable { vm.query.value = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = colors.onBackground)
                        }
                    }
                }
            },
        )
        when {
            text.isBlank() -> Column(Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ask_vesper_try),
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    com.nova.iptv.ui.home.AskVesperChips.forEach { chip ->
                        val label = stringResource(chip)
                        com.nova.iptv.ui.home.AskChip(
                            label = label,
                            onClick = {
                                vm.query.value = label
                                autoFocusResults = true
                                userMoved = false
                            },
                            modifier = Modifier.padding(end = 10.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    com.nova.iptv.ui.home.PrivateTag()
                }
                EmptyState(stringResource(R.string.empty_search), "")
            }
            hits.isEmpty() -> EmptyState(stringResource(R.string.empty_search_none, text), "")
            else -> {
                // One horizontal row per category: posters for titles, logos for channels.
                val firstHit = groups.values.firstOrNull()?.firstOrNull()
                TvLazyColumn(
                    Modifier.fillMaxSize(),
                    state = resultsListState,
                    contentPadding = PaddingValues(start = 20.dp, end = 28.dp, top = 4.dp, bottom = 32.dp),
                ) {
                    groups.forEach { (kind, list) ->
                        item(key = "row-$kind", contentType = "search-row") {
                            val heading = when (kind) {
                                "channel" -> stringResource(R.string.search_channels)
                                "program" -> stringResource(R.string.search_programs)
                                "movie" -> stringResource(R.string.search_movies)
                                "series" -> stringResource(R.string.search_series)
                                else -> kind.uppercase()
                            }
                            Column {
                                Text(
                                    heading,
                                    color = colors.muted,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.4.sp,
                                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp),
                                )
                                TvLazyRow(
                                    modifier = Modifier.focusRestorer(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    items(list, key = { it.kind + it.id }, contentType = { "search-${it.kind}" }) { hit ->
                                        val hitKey = hit.kind + hit.id
                                        val open = {
                                            returnHitKey = hitKey
                                            when (hit.kind) {
                                                "channel" -> onPlay(PlayTarget.live(hit.id, hit.title))
                                                "movie" -> onDetail("movie", hit.id)
                                                "series" -> onDetail("series", hit.id)
                                                else -> onPlay(PlayTarget.live(hit.id, hit.title))
                                            }
                                        }
                                        val cardModifier = when {
                                            hitKey == returnHitKey -> Modifier
                                                .focusRequester(returnFocus)
                                                .onFocusChanged { returnHasFocus = it.isFocused }
                                            hit === firstHit -> Modifier
                                                .focusRequester(firstResultFocus)
                                                .onFocusChanged { firstResultHasFocus = it.isFocused }
                                            else -> Modifier
                                        }
                                        if (hit.kind == "movie" || hit.kind == "series") {
                                            PosterCard(
                                                title = hit.title,
                                                year = hit.subtitle.toIntOrNull() ?: 0,
                                                posterUrl = hit.artwork,
                                                progress = 0f,
                                                onClick = open,
                                                modifier = cardModifier,
                                                posterWidth = 110.dp,
                                                posterKey = hit.id,
                                            )
                                        } else {
                                            SearchLogoCard(hit = hit, onClick = open, modifier = cardModifier)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Channel or programme result: logo in a 16:9 frame, name and subtitle below. */
@Composable
private fun SearchLogoCard(hit: com.nova.iptv.domain.model.SearchHit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNovaPalette.current
    Column(Modifier.width(176.dp)) {
        Box(
            modifier
                .width(176.dp)
                .height(99.dp)
                .focusHighlight(focusedScale = 1.05f, cornerRadius = 10.dp, tint = colors.surface2, unfocusedTint = colors.surface2.copy(alpha = 0.55f))
                .dpadClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            LogoTile(
                name = hit.title,
                logoUrl = hit.artwork,
                logoText = "",
                logoColor = if (hit.logoColor != 0) hit.logoColor else colors.accent.toArgb(),
                size = 60.dp,
            )
        }
        Text(
            hit.title,
            color = colors.onBackground,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (hit.subtitle.isNotBlank()) {
            Text(hit.subtitle, color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val FIRST_RESULT_FOCUS_ATTEMPTS = 12
private const val FIRST_RESULT_FOCUS_RETRY_MS = 50L

/** About two seconds for the opened card to be composed again after Back. */
private const val RETURN_FOCUS_ATTEMPTS = 40

/**
 * Results grouped into rows in a fixed order. Lanes arrive one after another (Live first, then
 * titles, then close matches), so ordering by arrival would move rows under the viewer's focus.
 */
private fun searchRows(hits: List<com.nova.iptv.domain.model.SearchHit>): Map<String, List<com.nova.iptv.domain.model.SearchHit>> {
    val byKind = hits.groupBy { it.kind }
    val ordered = LinkedHashMap<String, List<com.nova.iptv.domain.model.SearchHit>>()
    for (kind in SEARCH_ROW_ORDER) byKind[kind]?.let { ordered[kind] = it }
    byKind.forEach { (kind, list) -> if (kind !in ordered) ordered[kind] = list }
    return ordered
}

private val SEARCH_ROW_ORDER = listOf("channel", "program", "movie", "series")
