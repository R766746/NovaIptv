package com.nova.iptv.ui.search

import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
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
import com.nova.iptv.domain.model.SearchHit
import com.nova.iptv.domain.usecase.SearchCatalogUseCase
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.EmptyState
import com.nova.iptv.ui.components.FocusButton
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
    search: SearchCatalogUseCase,
    settings: SettingsRepository,
    playlists: PlaylistRepository,
) : ViewModel() {
    val query = MutableStateFlow("")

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
                search.query(playlistId, q).catch { emit(emptyList()) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SEARCH_SUBSCRIPTION_TIMEOUT_MS), emptyList())

    private companion object {
        /** One debounce for the whole app: enough to collapse typing, short enough to feel live. */
        const val SEARCH_DEBOUNCE_MS = 220L

        /** FTS prefix indexes start at two characters; below that the term list is scanned. */
        const val MIN_SEARCH_LENGTH = 2
        const val SEARCH_SUBSCRIPTION_TIMEOUT_MS = 5_000L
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
                .padding(14.dp)
                .focusRequester(focus),
            textStyle = TextStyle(color = colors.onBackground, fontSize = 18.sp),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
            singleLine = true,
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (text.isEmpty()) Text(stringResource(R.string.search_hint), color = colors.muted, fontSize = 16.sp)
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
            text.isBlank() -> EmptyState(stringResource(R.string.empty_search), "")
            hits.isEmpty() -> EmptyState(stringResource(R.string.empty_search_none, text), "")
            else -> {
                TvLazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                    val groups = hits.groupBy { it.kind }
                    groups.forEach { (kind, list) ->
                        item(contentType = "search-header") {
                            val heading = when (kind) {
                                "channel" -> stringResource(R.string.search_channels)
                                "program" -> stringResource(R.string.search_programs)
                                "movie" -> stringResource(R.string.search_movies)
                                "series" -> stringResource(R.string.search_series)
                                else -> kind.uppercase()
                            }
                            Text(
                                heading,
                                color = colors.muted,
                                fontSize = 11.sp,
                                letterSpacing = 1.4.sp,
                                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                            )
                        }
                        items(list, key = { it.kind + it.id }, contentType = { "search-${it.kind}" }) { hit ->
                            FocusButton(
                                label = "${hit.title}  ${hit.subtitle}",
                                onClick = {
                                    when (hit.kind) {
                                        "channel" -> onPlay(PlayTarget.live(hit.id, hit.title))
                                        "movie" -> onDetail("movie", hit.id)
                                        "series" -> onDetail("series", hit.id)
                                        else -> onPlay(PlayTarget.live(hit.id, hit.title))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

