package com.nova.iptv.ui.guide

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.domain.contract.PlaylistCatalog
import com.nova.iptv.domain.contract.EpgCatalog
import com.nova.iptv.domain.contract.RecordingScheduler
import com.nova.iptv.domain.contract.SettingsAccess
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.epg.EpgRefreshWorker
import com.nova.iptv.data.player.PlayerManager
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.data.recordings.SeriesRecordingPolicy
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.GuideRow
import com.nova.iptv.domain.model.Program
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.ui.mobile.parental.MobileParentalPolicy
import com.nova.iptv.ui.mobile.parental.asLockSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

const val GUIDE_GROUP_ALL = "all"
const val GUIDE_GROUP_FAVORITES = "favorites"

/** Which remembered group the Guide may reopen: only one of its own live/virtual groups. */
internal object GuideGroupRestore {
    fun resolve(lastGroup: String, guideGroups: List<String>): String? {
        if (lastGroup.isBlank() || guideGroups.isEmpty()) return null
        return listOf(lastGroup, lastGroup.removePrefix("g:")).firstOrNull { it in guideGroups }
    }
}

data class GuideUiState(
    val now: Long = System.currentTimeMillis(),
    val windowStart: Long = TimeFmt.floorToHalfHour(System.currentTimeMillis()) - 30 * 60_000L,
    val hours: Int = 4,
    val rows: List<GuideRow> = emptyList(),
    val groups: List<String> = emptyList(),
    val selectedGroup: String = GUIDE_GROUP_ALL,
    val virtualGroups: List<VirtualGroup> = emptyList(),
    val focusedChannel: Channel? = null,
    val focusedProgramId: String? = null,
    val settings: AppSettings = AppSettings(),
    val selected: Program? = null,
    val selectedChannel: Channel? = null,
    val matchedChannels: Int = 0,
    val lastEpgAtMs: Long = 0L,
    val refreshMessage: String = "",
    val refreshing: Boolean = false,
    val activeRecordingProgramIds: Set<String> = emptySet(),
    val activeSeriesRuleKeys: Set<String> = emptySet(),
    val loading: Boolean = true,
)

private data class GuideGroupData(
    val rows: List<GuideRow>?,
    val groups: List<String>,
    val selectedGroup: String,
    val virtualGroups: List<VirtualGroup>,
)

private data class GuideQuery(
    val playlistId: String,
    val group: String,
    val fromMs: Long,
    val toMs: Long,
)

private data class GuideSelection(
    val program: Program?,
    val channel: Channel?,
    val focusedChannel: Channel?,
    val focusedProgramId: String?,
    val activeRecordingProgramIds: Set<String>,
    val activeSeriesRuleKeys: Set<String>,
)

private data class RecordingSelection(
    val programIds: Set<String>,
    val seriesRuleKeys: Set<String>,
)

private data class GuideHealth(
    val matchedChannels: Int,
    val lastEpgAtMs: Long,
)

@HiltViewModel
class GuideViewModel @Inject constructor(
    private val playlists: PlaylistCatalog,
    private val epg: EpgCatalog,
    val settingsRepo: SettingsAccess,
    private val recordings: RecordingScheduler,
    private val reminders: ReminderRepository,
    private val premiumActionGate: PremiumActionGate,
    val playerManager: PlayerManager,
    private val streamResolver: com.nova.iptv.data.player.StreamResolver,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val now = MutableStateFlow(System.currentTimeMillis())
    private val windowStart = MutableStateFlow(initialWindowStart())
    private val selectedGroup = MutableStateFlow(GUIDE_GROUP_ALL)
    private val selected = MutableStateFlow<Program?>(null)
    private val selectedCh = MutableStateFlow<Channel?>(null)
    private val focusedCh = MutableStateFlow<Channel?>(null)
    private val focusedProgramId = MutableStateFlow<String?>(null)
    private val lastEpgAt = MutableStateFlow(0L)
    private val viewportBucket = MutableStateFlow(0)

    // Cold source: emits only once the playlists have loaded ("" then genuinely means none).
    private val activePlaylistSource = combine(settingsRepo.settings, playlists.browsingScopes()) { settings, list ->
        list.firstOrNull { it.id == settings.lastPlaylistId }?.id ?: list.firstOrNull()?.id.orEmpty()
    }.distinctUntilChanged()

    private val activePlaylistId = activePlaylistSource
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val virtualGroups: StateFlow<List<VirtualGroup>> = playlists.virtualGroups().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    private val catalogGroups = activePlaylistId.flatMapLatest { playlistId ->
        if (playlistId.isBlank()) flowOf(emptyList()) else playlists.groups(playlistId)
    }

    private val groups = combine(catalogGroups, virtualGroups, settingsRepo.settings) { cat, vgs, settings ->
        val visibleCat = if (!settings.parentalEnabled) cat else cat.filterNot { it in settings.lockedGroups }
        val vGroupKeys = vgs.map { "v:${it.id}" }
        vGroupKeys + visibleCat
    }.onEach { visibleGroups ->
        val current = selectedGroup.value
        if (current != GUIDE_GROUP_ALL && current != GUIDE_GROUP_FAVORITES && current !in visibleGroups) {
            selectedGroup.value = GUIDE_GROUP_ALL
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Follows the cold playlist source, not the StateFlow: its "" placeholder made the channel
    // list emit empty before the playlist resolved, so the Guide showed "No channels in this
    // guide" (with EPG counts like "544/0 channels") while a large catalogue was still loading.
    // Until this emits, rows stay null and the Guide keeps its loading state.
    private val visibleChannels: Flow<List<Channel>> = combine(activePlaylistSource, selectedGroup) { playlistId, group ->
        playlistId to group
    }.distinctUntilChanged().flatMapLatest { (playlistId, group) ->
        when {
            playlistId.isBlank() -> flowOf(emptyList())
            group == GUIDE_GROUP_FAVORITES -> playlists.favorites(playlistId)
            group == GUIDE_GROUP_ALL -> playlists.channels(playlistId)
            group.startsWith("v:") -> playlists.virtualGroupChannels(group.removePrefix("v:"))
            else -> playlists.channelsByGroup(playlistId, group)
        }
    }.combine(settingsRepo.settings) { channels, settings ->
        if (!settings.parentalEnabled) channels else channels.filterNot {
            it.locked || it.groupName in settings.lockedGroups
        }
    }.flowOn(Dispatchers.Default)

    private val guideQuery = combine(
        activePlaylistId,
        selectedGroup,
        windowStart,
        settingsRepo.settings.map { it.epgHours }.distinctUntilChanged(),
    ) { playlistId, group, from, hours ->
        GuideQuery(playlistId, group, from, from + hours * HOUR_MS)
    }.distinctUntilChanged()

    private val programsByChannel: Flow<Map<String, List<Program>>> = combine(
        guideQuery,
        visibleChannels,
        viewportBucket,
    ) { query, channels, bucket ->
        val windowedIds = GuideViewportPolicy.windowedChannelIdsOrNull(channels, bucket)
        Triple(query, windowedIds, channels.isEmpty())
    }.distinctUntilChanged().flatMapLatest { (query, windowedIds, emptyChannels) ->
        if (query.playlistId.isBlank() || emptyChannels) {
            flowOf(emptyList())
        } else if (windowedIds != null) {
            epg.observeGuideWindowForChannels(
                playlistId = query.playlistId,
                channelIds = windowedIds,
                fromMs = query.fromMs,
                toMs = query.toMs,
            )
        } else {
            epg.observeGuideWindow(
                playlistId = query.playlistId,
                group = query.group.takeUnless { it == GUIDE_GROUP_ALL || it == GUIDE_GROUP_FAVORITES || it.startsWith("v:") }.orEmpty(),
                favoritesOnly = query.group == GUIDE_GROUP_FAVORITES,
                fromMs = query.fromMs,
                toMs = query.toMs,
            )
        }
    }.map { programs -> programs.groupBy(Program::channelId) }
        .flowOn(Dispatchers.Default)

    private val rows: StateFlow<List<GuideRow>?> = combine(visibleChannels, programsByChannel, now) { channels, byChannel, clock ->
        Triple(channels, byChannel, clock)
    }.runningFold<Triple<List<Channel>, Map<String, List<Program>>, Long>, GuideRowSnapshot?>(null) { prev, (channels, byChannel, clock) ->
        GuideRowAssembler.assemble(prev, channels, byChannel, clock)
    }
        // runningFold first emits its empty seed. Back from fullscreen after more than 5 s restarts
        // this flow, and that seed blanked the guide to "Loading TV Guide…" for a moment: the
        // focused row left the screen and focus fell to Search. The rows already on screen stay
        // until the restarted flow has new ones (stateIn keeps its last value).
        .drop(1)
        .map { it?.rows }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val activeRecordingProgramIds = recordings.observe().map { recordings ->
        recordings.filter { it.status == RecordingStatus.SCHEDULED || it.status == RecordingStatus.RECORDING }
            .mapTo(mutableSetOf()) { it.programId }
    }

    private val activeSeriesRuleKeys = recordings.observeSeriesRules().map { rules ->
        rules.filter { it.enabled }
            .mapTo(mutableSetOf()) { SeriesRecordingPolicy.ruleKey(it.channelId, it.seriesTitle) }
    }

    private val recordingSelection = combine(activeRecordingProgramIds, activeSeriesRuleKeys, ::RecordingSelection)

    private val selection = combine(
        selected,
        selectedCh,
        focusedCh,
        focusedProgramId,
        recordingSelection,
    ) { program, channel, focusedChannel, focusedId, recording ->
        GuideSelection(
            program = program,
            channel = channel,
            focusedChannel = focusedChannel,
            focusedProgramId = focusedId,
            activeRecordingProgramIds = recording.programIds,
            activeSeriesRuleKeys = recording.seriesRuleKeys,
        )
    }

    private val matchedChannelCount: Flow<Int?> = guideQuery.flatMapLatest { query ->
        if (query.playlistId.isBlank()) {
            flowOf(0)
        } else {
            epg.observeGuideMatchedChannelCount(
                playlistId = query.playlistId,
                group = query.group.takeUnless { it == GUIDE_GROUP_ALL || it == GUIDE_GROUP_FAVORITES || it.startsWith("v:") }.orEmpty(),
                favoritesOnly = query.group == GUIDE_GROUP_FAVORITES,
                fromMs = query.fromMs,
                toMs = query.toMs,
            ) ?: flowOf(null)
        }
    }.distinctUntilChanged()

    private val health = combine(rows, matchedChannelCount, lastEpgAt) { currentRows, dbMatched, refreshedAt ->
        GuideHealth(
            matchedChannels = dbMatched ?: (currentRows?.count { it.programs.isNotEmpty() } ?: 0),
            lastEpgAtMs = refreshedAt,
        )
    }.flowOn(Dispatchers.Default)

    private val refresh = EpgRefreshWorker.observeNow(context).onEach { work ->
        if (work?.state == WorkInfo.State.SUCCEEDED) lastEpgAt.value = epg.lastIngestAtMs()
    }.map { work ->
        val message = when (work?.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> context.getString(R.string.epg_refresh_queued)
            WorkInfo.State.RUNNING -> work.progress.getString(EpgRefreshWorker.KEY_MESSAGE)
                ?: context.getString(R.string.epg_refresh_running)
            WorkInfo.State.SUCCEEDED -> work.outputData.getString(EpgRefreshWorker.KEY_MESSAGE)
                ?: context.getString(R.string.epg_refresh_complete)
            WorkInfo.State.FAILED -> context.getString(R.string.epg_refresh_failed_short)
            WorkInfo.State.CANCELLED -> context.getString(R.string.epg_refresh_cancelled)
            null -> ""
        }
        message to (work?.state == WorkInfo.State.ENQUEUED || work?.state == WorkInfo.State.BLOCKED || work?.state == WorkInfo.State.RUNNING)
    }

    val state: StateFlow<GuideUiState> = combine(
        combine(now, windowStart, settingsRepo.settings) { clock, from, settings -> Triple(clock, from, settings) },
        combine(rows, groups, selectedGroup, virtualGroups, ::GuideGroupData),
        selection,
        health,
        refresh,
    ) { base, data, choice, epgHealth, refreshState ->
        GuideUiState(
            now = base.first,
            windowStart = base.second,
            hours = base.third.epgHours,
            rows = data.rows.orEmpty(),
            groups = data.groups,
            selectedGroup = data.selectedGroup,
            virtualGroups = data.virtualGroups,
            focusedChannel = choice.focusedChannel,
            focusedProgramId = choice.focusedProgramId,
            settings = base.third,
            selected = choice.program,
            selectedChannel = choice.channel,
            matchedChannels = epgHealth.matchedChannels,
            lastEpgAtMs = epgHealth.lastEpgAtMs,
            refreshMessage = refreshState.first,
            refreshing = refreshState.second,
            activeRecordingProgramIds = choice.activeRecordingProgramIds,
            activeSeriesRuleKeys = choice.activeSeriesRuleKeys,
            loading = data.rows == null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GuideUiState())

    init {
        viewModelScope.launch { lastEpgAt.value = epg.lastIngestAtMs() }
        viewModelScope.launch {
            state
                .filter { guide ->
                    !guide.loading && guide.rows.isNotEmpty() && guide.matchedChannels == 0
                }
                .first()
            EpgRefreshWorker.enqueueNow(context)
        }
        viewModelScope.launch {
            while (true) {
                now.value = System.currentTimeMillis()
                delay(15_000)
            }
        }
        viewModelScope.launch {
            // `lastGroup` is shared with Home and is often a Movies/Series group, or a Home id
            // ("g:<name>"). Applying it blindly queried live channels in a group that has none,
            // so the Guide showed "No channels in this guide" until its own group list loaded
            // and reset to All Channels. Restore it only when it is one of this guide's groups.
            combine(settingsRepo.loadedSettings, groups) { settings, names ->
                settings?.lastGroup.orEmpty() to names
            }.collect { (lastGroup, names) ->
                val remembered = GuideGroupRestore.resolve(lastGroup, names)
                if (selectedGroup.value == GUIDE_GROUP_ALL && remembered != null) {
                    selectedGroup.value = remembered
                }
            }
        }
        viewModelScope.launch {
            combine(groups, visibleChannels) { names, channels -> names to channels }.collect { (names, channels) ->
                val group = selectedGroup.value
                if (group != GUIDE_GROUP_ALL && group != GUIDE_GROUP_FAVORITES && group !in names) {
                    selectedGroup.value = GUIDE_GROUP_ALL
                }
                if (focusedCh.value?.id !in channels.mapTo(HashSet(channels.size)) { it.id }) {
                    val initial = channels.firstOrNull()
                    focusedCh.value = initial
                    if (initial != null) {
                        resolvePreviewUrl(initial)
                    }
                }
            }
        }
    }

    fun shiftWindow(deltaHours: Int) {
        windowStart.value += deltaHours * HOUR_MS
    }

    fun shiftDay(deltaDays: Int) {
        windowStart.value += deltaDays * DAY_MS
    }

    fun jumpToNow() {
        now.value = System.currentTimeMillis()
        windowStart.value = initialWindowStart()
    }

    fun chooseGroup(group: String) {
        if (selectedGroup.value == group) return
        selectedGroup.value = group
        viewportBucket.value = 0
        selected.value = null
        selectedCh.value = null
        focusedCh.value = null
        focusedProgramId.value = null
        viewModelScope.launch { settingsRepo.update { it.copy(lastGroup = group) } }
    }

    fun onViewportChanged(firstVisibleIndex: Int) {
        val bucket = GuideViewportPolicy.bucketForIndex(firstVisibleIndex)
        if (viewportBucket.value != bucket) {
            viewportBucket.value = bucket
        }
    }

    fun focusChannel(channel: Channel) {
        if (focusedCh.value?.id != channel.id) {
            focusedCh.value = channel
            resolvePreviewUrl(channel)
        }
        focusedProgramId.value = null
    }

    fun focusProgram(channel: Channel, program: Program) {
        if (focusedCh.value?.id != channel.id) {
            focusedCh.value = channel
            resolvePreviewUrl(channel)
        }
        if (focusedProgramId.value != program.id) focusedProgramId.value = program.id
    }

    fun select(channel: Channel, program: Program?) {
        selectedCh.value = channel
        selected.value = program
        if (focusedCh.value?.id != channel.id) {
            focusedCh.value = channel
            resolvePreviewUrl(channel)
        }
        focusedProgramId.value = program?.id
    }

    private var resolvePreviewJob: Job? = null

    private fun resolvePreviewUrl(channel: Channel) {
        resolvePreviewJob?.cancel()
        resolvePreviewJob = viewModelScope.launch {
            delay(250L)
            val pl = playlists.getPlaylist(channel.playlistId)
            val resolvedUrl = runCatching { streamResolver.resolveUrl(pl, channel.streamUrl) }.getOrNull() ?: channel.streamUrl
            if (focusedCh.value?.id == channel.id) {
                focusedCh.value = channel.copy(streamUrl = resolvedUrl)
            }
        }
    }

    fun dismiss() {
        selected.value = null
        selectedCh.value = null
    }

    fun recordSelected() = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) return@launch
        val program = selected.value ?: return@launch
        val channel = selectedCh.value ?: return@launch
        recordings.schedule(program, channel.id, program.title)
            .onSuccess {
                dismiss()
                if (!recordings.hasExactAlarmAccess()) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(com.nova.iptv.R.string.rec_schedule_best_effort),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
            .onFailure { error ->
                val message = when (error.message) {
                    "busy" -> context.getString(com.nova.iptv.R.string.rec_busy)
                    "no_space" -> context.getString(com.nova.iptv.R.string.rec_no_space)
                    else -> context.getString(com.nova.iptv.R.string.rec_failed)
                }
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                }
            }
    }

    fun recordSeriesSelected() = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) return@launch
        val program = selected.value ?: return@launch
        val channel = selectedCh.value ?: return@launch
        recordings.scheduleSeries(program, channel.id, channel.name)
            .onSuccess {
                dismiss()
                android.widget.Toast.makeText(
                    context,
                    context.getString(com.nova.iptv.R.string.rec_series_scheduled),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
            .onFailure { error ->
                val message = when (error.message) {
                    "busy" -> context.getString(com.nova.iptv.R.string.rec_busy)
                    "no_space" -> context.getString(com.nova.iptv.R.string.rec_no_space)
                    else -> context.getString(com.nova.iptv.R.string.rec_series_failed)
                }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
    }

    fun toggleFavorite() = viewModelScope.launch {
        selectedCh.value?.let { playlists.toggleFavorite(it.id) }
        dismiss()
    }

    fun toggleFavoriteChannel(channelId: String) = viewModelScope.launch {
        playlists.toggleFavorite(channelId)
    }

    fun hideChannel(channelId: String) = viewModelScope.launch {
        playlists.hideChannel(channelId)
    }

    fun remind(channel: Channel, program: Program) = viewModelScope.launch {
        if (!premiumActionGate.allow(PremiumFeature.PROGRAM_REMINDERS)) return@launch
        val result = reminders.schedule(
            programStartMs = program.startMs,
            title = program.title,
            channelName = channel.name,
            channelId = channel.id,
            programId = program.id,
        )
        val exactAccess = recordings.hasExactAlarmAccess()
        val notificationAccess = reminders.notificationsEnabled()
        val message = if (result.isSuccess && !notificationAccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled_notifications_disabled)
        } else if (result.isSuccess && exactAccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled)
        } else if (result.isSuccess) {
            context.getString(com.nova.iptv.R.string.reminder_scheduled_best_effort)
        } else {
            context.getString(com.nova.iptv.R.string.reminder_schedule_failed)
        }
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }

    fun allowCatchup(): Boolean = premiumActionGate.allow(PremiumFeature.CATCH_UP)

    fun refreshEpg() = EpgRefreshWorker.enqueueNow(context)

    fun searchEpgNames(query: String, onResult: (List<Pair<String, String>>) -> Unit) {
        viewModelScope.launch { onResult(epg.searchXmltvNames(query)) }
    }

    fun searchPrograms(query: String, onResult: (List<Program>) -> Unit) {
        viewModelScope.launch {
            val clock = System.currentTimeMillis()
            val lock = settingsRepo.settings.value.asLockSettings()
            val hits = if (query.isBlank()) {
                emptyList()
            } else {
                runCatching {
                    epg.searchTitles(query, clock - 7 * DAY_MS, clock + 7 * DAY_MS)
                }.getOrDefault(emptyList())
            }
            val filtered = if (!lock.parentalEnabled || hits.isEmpty()) {
                hits
            } else {
                val allowedByChannelId = HashMap<String, Boolean>()
                hits.filter { program ->
                    allowedByChannelId.getOrPut(program.channelId) {
                        val channel = playlists.getChannel(program.channelId)
                        channel != null && !channel.hidden && !MobileParentalPolicy.isLocked(channel, lock)
                    }
                }
            }
            onResult(filtered)
        }
    }

    fun openProgramResult(program: Program) = viewModelScope.launch {
        val channel = playlists.getChannel(program.channelId) ?: return@launch
        val lock = settingsRepo.settings.value.asLockSettings()
        if (MobileParentalPolicy.isLocked(channel, lock)) return@launch
        selectedGroup.value = GUIDE_GROUP_ALL
        windowStart.value = TimeFmt.floorToHalfHour(program.startMs) - 30 * 60_000L
        focusedCh.value = channel
        focusedProgramId.value = program.id
        selectedCh.value = channel
        selected.value = program
    }

    fun openProgram(programId: String) = viewModelScope.launch {
        epg.programById(programId)?.let { program ->
            val channel = playlists.getChannel(program.channelId) ?: return@launch
            selectedGroup.value = GUIDE_GROUP_ALL
            windowStart.value = TimeFmt.floorToHalfHour(program.startMs) - 30 * 60_000L
            focusedCh.value = channel
            focusedProgramId.value = program.id
            selectedCh.value = channel
            selected.value = program
        }
    }

    fun assignEpg(channelId: String, xmltvId: String) = viewModelScope.launch {
        epg.assignEpg(channelId, xmltvId)
        EpgRefreshWorker.enqueueNow(context)
    }

    fun channelVirtualGroupIds(channelId: String): Flow<List<String>> =
        playlists.channelVirtualGroupIds(channelId)

    fun setChannelNumber(channelId: String, number: Int?) {
        viewModelScope.launch {
            playlists.setChannelNumber(channelId, number)
        }
    }

    fun toggleChannelInVirtualGroup(groupId: String, channelId: String, playlistId: String, isMember: Boolean) {
        viewModelScope.launch {
            if (isMember) {
                playlists.removeChannelFromVirtualGroup(groupId, channelId)
            } else {
                playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
            }
        }
    }

    fun createVirtualGroup(name: String, channelId: String, playlistId: String) {
        viewModelScope.launch {
            val groupId = playlists.createVirtualGroup(name)
            playlists.addChannelToVirtualGroup(groupId, channelId, playlistId)
        }
    }

    companion object {
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24 * HOUR_MS

        private fun initialWindowStart(now: Long = System.currentTimeMillis()): Long =
            TimeFmt.floorToHalfHour(now) - 30 * 60_000L
    }
}

internal data class GuideRowSnapshot(
    val channels: List<Channel>,
    val byChannel: Map<String, List<Program>>,
    val rows: List<GuideRow>,
)

internal object GuideViewportPolicy {
    const val UNWINDOWED_CHANNEL_THRESHOLD = 400
    const val BUCKET_STRIDE = 40
    private const val PREFETCH_BEHIND = 80
    private const val PREFETCH_AHEAD = 140

    fun bucketForIndex(firstVisibleIndex: Int): Int =
        (firstVisibleIndex.coerceAtLeast(0)) / BUCKET_STRIDE

    /**
     * Returns `null` when [channels] is small enough (`<= 400`) to hydrate all EPG programs in one
     * SQLite query; otherwise returns the bounded slice of channel IDs (`<= 220` rows) around
     * [bucket] so 15,000+ channel playlists keep flat RAM usage on 1.5 GB TV boxes.
     */
    fun windowedChannelIdsOrNull(channels: List<Channel>, bucket: Int): List<String>? {
        if (channels.size <= UNWINDOWED_CHANNEL_THRESHOLD) return null
        val anchor = (bucket.coerceAtLeast(0) * BUCKET_STRIDE).coerceAtMost(channels.lastIndex)
        val start = (anchor - PREFETCH_BEHIND).coerceAtLeast(0)
        val endExclusive = (anchor + PREFETCH_AHEAD).coerceAtMost(channels.size)
        return channels.subList(start, endExclusive).map(Channel::id)
    }
}

internal object GuideRowAssembler {
    /**
     * Builds or incrementally updates [GuideRow]s off the main thread.
     *
     * When only `nowMs` advances (every 15 seconds) and no program crossed its `startMs`/`endMs`
     * boundary, the exact previous [GuideRowSnapshot.rows] list instance is returned with **zero**
     * `GuideRow` or `ArrayList` allocations.
     */
    fun assemble(
        previous: GuideRowSnapshot?,
        channels: List<Channel>,
        byChannel: Map<String, List<Program>>,
        nowMs: Long,
    ): GuideRowSnapshot {
        if (previous != null && previous.channels === channels && previous.byChannel === byChannel) {
            var changedIndices: MutableList<Int>? = null
            val prevRows = previous.rows
            for (i in prevRows.indices) {
                val row = prevRows[i]
                val nextNow = row.programs.firstOrNull { it.isNow(nowMs) }
                if (nextNow != row.now) {
                    if (changedIndices == null) changedIndices = ArrayList(4)
                    changedIndices.add(i)
                }
            }
            if (changedIndices == null) {
                return previous
            }
            val updated = prevRows.toMutableList()
            for (idx in changedIndices) {
                val row = updated[idx]
                updated[idx] = GuideRow(
                    channel = row.channel,
                    programs = row.programs,
                    now = row.programs.firstOrNull { it.isNow(nowMs) },
                )
            }
            return GuideRowSnapshot(channels = channels, byChannel = byChannel, rows = updated)
        }

        val fresh = ArrayList<GuideRow>(channels.size)
        for (channel in channels) {
            val programs = byChannel[channel.id].orEmpty()
            fresh.add(GuideRow(channel, programs, programs.firstOrNull { it.isNow(nowMs) }))
        }
        return GuideRowSnapshot(channels = channels, byChannel = byChannel, rows = fresh)
    }
}
