package com.nova.iptv.ui.recordings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.TimeFmt
import com.nova.iptv.core.util.formatBytes
import com.nova.iptv.data.billing.PremiumActionGate
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.playlist.PlaylistRepository
import com.nova.iptv.data.recordings.RecordingRepository
import com.nova.iptv.data.recordings.ReminderRepository
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.ProgramReminder
import com.nova.iptv.domain.model.Recording
import com.nova.iptv.domain.model.RecordingFailureReason
import com.nova.iptv.domain.model.RecordingRecurrence
import com.nova.iptv.domain.model.RecordingRule
import com.nova.iptv.domain.model.RecordingStatus
import com.nova.iptv.domain.model.SeriesRecordingRule
import com.nova.iptv.domain.monetization.PremiumFeature
import com.nova.iptv.nav.PlayTarget
import com.nova.iptv.nav.TvLazyColumn
import com.nova.iptv.ui.components.ConfirmDialog
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    private val repo: RecordingRepository,
    private val reminderRepo: ReminderRepository,
    private val playlists: PlaylistRepository,
    private val premiumActionGate: PremiumActionGate,
    private val settings: SettingsRepository,
) : ViewModel() {
    val items = repo.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val rules = repo.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val seriesRules = repo.observeSeriesRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val reminders = reminderRepo.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), emptyList())
    val clock24h = settings.settings
    private val _exactAlarmAccess = MutableStateFlow(repo.hasExactAlarmAccess())
    val exactAlarmAccess = _exactAlarmAccess.asStateFlow()
    private val _notificationsEnabled = MutableStateFlow(reminderRepo.notificationsEnabled())
    val notificationsEnabled = _notificationsEnabled.asStateFlow()
    private val manualQuery = MutableStateFlow("")
    private val activePlaylistId = combine(settings.settings, playlists.browsingScopes()) { current, available ->
        available.firstOrNull { it.id == current.lastPlaylistId }?.id ?: available.firstOrNull()?.id.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(4_000), "")
    val manualChannels = combine(activePlaylistId, manualQuery) { playlistId, query -> playlistId to query }
        .flatMapLatest { (playlistId, query) ->
            if (playlistId.isBlank()) flowOf(PagingData.empty())
            else playlists.pagedChannels(playlistId, "all", query, CatalogSort.TITLE)
        }
        .cachedIn(viewModelScope)

    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
    fun stop(id: String) = viewModelScope.launch { repo.stop(id) }
    fun play(
        id: String,
        onReady: (Recording) -> Unit,
        onUnavailable: () -> Unit,
    ) = viewModelScope.launch {
        repo.playableOutput(id)?.let(onReady) ?: onUnavailable()
    }
    fun recheckOutput(id: String, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        onResult(repo.recheckOutput(id))
    }
    fun retry(id: String, onResult: (Result<Recording>) -> Unit) {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) {
            onResult(Result.failure(IllegalStateException("premium")))
            return
        }
        viewModelScope.launch { onResult(repo.retry(id)) }
    }
    fun deleteRule(id: String) = viewModelScope.launch { repo.deleteRule(id) }
    fun setRuleEnabled(id: String, enabled: Boolean) = viewModelScope.launch { repo.setRuleEnabled(id, enabled) }
    fun deleteSeriesRule(id: String) = viewModelScope.launch { repo.deleteSeriesRule(id) }
    fun setSeriesRuleEnabled(id: String, enabled: Boolean) =
        viewModelScope.launch { repo.setSeriesRuleEnabled(id, enabled) }
    fun cancelReminder(id: String) = viewModelScope.launch { reminderRepo.cancel(id) }
    fun exactAlarmPermissionIntent() = repo.exactAlarmPermissionIntent()
    fun notificationSettingsIntent() = reminderRepo.notificationSettingsIntent()
    fun requestManualSchedule(): Boolean =
        premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)

    fun setManualQuery(query: String) {
        manualQuery.value = query.take(120)
    }

    fun scheduleManual(
        channel: Channel,
        title: String,
        startMs: Long,
        endMs: Long,
        recurrence: RecordingRecurrence?,
        onResult: (Result<*>) -> Unit,
    ) {
        if (!premiumActionGate.allow(PremiumFeature.SCHEDULED_RECORDING)) {
            onResult(Result.failure<Any>(IllegalStateException("premium")))
            return
        }
        viewModelScope.launch {
            onResult(
                if (recurrence == null) {
                    repo.scheduleManual(channel.id, title, startMs, endMs)
                } else {
                    repo.scheduleRecurring(
                        channelId = channel.id,
                        channelName = channel.name,
                        title = title,
                        requestedStartMs = startMs,
                        endMs = endMs,
                        recurrence = recurrence,
                    )
                },
            )
        }
    }

    fun refreshExactAlarmAccess() {
        _exactAlarmAccess.value = repo.hasExactAlarmAccess()
        _notificationsEnabled.value = reminderRepo.notificationsEnabled()
        viewModelScope.launch {
            reminderRepo.reconcile()
        }
    }
}

@Composable
fun RecordingsRoute(
    onPlay: (PlayTarget) -> Unit,
    onBack: () -> Unit,
    vm: RecordingsViewModel = hiltViewModel(),
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val seriesRules by vm.seriesRules.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val settings by vm.clock24h.collectAsStateWithLifecycle()
    val exactAlarmAccess by vm.exactAlarmAccess.collectAsStateWithLifecycle()
    val notificationsEnabled by vm.notificationsEnabled.collectAsStateWithLifecycle()
    val manualChannels = vm.manualChannels.collectAsLazyPagingItems()
    val context = LocalContext.current
    val colors = LocalNovaPalette.current
    var pendingDelete by remember { mutableStateOf<Recording?>(null) }
    var pendingStop by remember { mutableStateOf<Recording?>(null) }
    var pendingRuleDelete by remember { mutableStateOf<RecordingRule?>(null) }
    var pendingSeriesRuleDelete by remember { mutableStateOf<SeriesRecordingRule?>(null) }
    var showManualRecording by remember { mutableStateOf(false) }
    var manualSubmitting by remember { mutableStateOf(false) }
    var manualError by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val exactAlarmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshExactAlarmAccess()
    }
    val notificationSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.refreshExactAlarmAccess()
    }
    LaunchedEffect(Unit) {
        vm.refreshExactAlarmAccess()
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        NovaTopBar(settings.clock24h)
        Text(stringResource(R.string.cat_recordings), color = colors.onBackground, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
        FocusButton(
            stringResource(R.string.rec_manual_schedule),
            onClick = {
                if (vm.requestManualSchedule()) {
                    manualError = null
                    showManualRecording = true
                }
            },
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
        )
        Text(stringResource(R.string.rec_quality_note), color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 28.dp))
        if (!exactAlarmAccess) {
            Text(
                stringResource(R.string.rec_exact_alarm_required),
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
            )
            FocusButton(
                stringResource(R.string.rec_enable_exact_alarm),
                onClick = {
                    vm.exactAlarmPermissionIntent()?.let { intent ->
                        runCatching { exactAlarmLauncher.launch(intent) }
                            .onFailure {
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.rec_exact_alarm_settings_unavailable),
                                    android.widget.Toast.LENGTH_LONG,
                                ).show()
                            }
                    }
                },
                // Same inset as the text around it; without it the button touched the screen edge.
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
            )
        }
        if (!notificationsEnabled) {
            Text(
                stringResource(R.string.reminder_notifications_required),
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
            )
            FocusButton(
                stringResource(R.string.reminder_enable_notifications),
                onClick = {
                    runCatching { notificationSettingsLauncher.launch(vm.notificationSettingsIntent()) }
                        .onFailure {
                            android.widget.Toast.makeText(
                                context,
                                context.getString(R.string.reminder_notification_settings_unavailable),
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                },
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
            )
        }
        Text(
            stringResource(R.string.rec_android_background_limit),
            color = colors.muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
        )
        TvLazyColumn(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 12.dp)) {
            item(key = "reminder-heading", contentType = "heading") {
                Text(
                    stringResource(R.string.upcoming_reminders),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            if (reminders.isEmpty()) {
                item(key = "no-reminders", contentType = "empty") {
                    Text(
                        stringResource(R.string.empty_reminders),
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            } else {
                items(reminders, key = { "reminder:${it.id}" }, contentType = { "reminder" }) { reminder ->
                    ReminderRow(
                        reminder = reminder,
                        clock24h = settings.clock24h,
                        onCancel = { vm.cancelReminder(reminder.id) },
                    )
                }
            }
            item(key = "rule-heading", contentType = "heading") {
                Text(
                    stringResource(R.string.rec_recurring_rules),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
            }
            if (rules.isEmpty()) {
                item(key = "no-rules", contentType = "empty") {
                    Text(
                        stringResource(R.string.rec_no_recurring_rules),
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            } else {
                items(rules, key = { "rule:${it.id}" }, contentType = { "recording-rule" }) { rule ->
                    RecordingRuleRow(
                        rule = rule,
                        clock24h = settings.clock24h,
                        onToggle = { vm.setRuleEnabled(rule.id, !rule.enabled) },
                        onDelete = { pendingRuleDelete = rule },
                    )
                }
            }
            item(key = "series-rule-heading", contentType = "heading") {
                Text(
                    stringResource(R.string.rec_series_rules),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
            }
            if (seriesRules.isEmpty()) {
                item(key = "no-series-rules", contentType = "empty") {
                    Text(
                        stringResource(R.string.rec_no_series_rules),
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            } else {
                items(seriesRules, key = { "series-rule:${it.id}" }, contentType = { "series-rule" }) { rule ->
                    SeriesRecordingRuleRow(
                        rule = rule,
                        clock24h = settings.clock24h,
                        onToggle = { vm.setSeriesRuleEnabled(rule.id, !rule.enabled) },
                        onDelete = { pendingSeriesRuleDelete = rule },
                    )
                }
            }
            item(key = "recording-heading", contentType = "heading") {
                Text(
                    stringResource(R.string.cat_recordings),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
            }
            if (items.isEmpty()) {
                item(key = "no-recordings", contentType = "empty") {
                    Text(
                        stringResource(R.string.empty_recordings),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                }
            } else {
                items(items, key = { it.id }, contentType = { "recording" }) { rec ->
                    RecordingRow(
                        rec = rec,
                        clock24h = settings.clock24h,
                        nowMs = nowMs,
                        onPlay = {
                            vm.play(
                                rec.id,
                                onReady = { ready ->
                                    onPlay(PlayTarget.recording(ready.id, ready.title, ready.fileUri))
                                },
                                onUnavailable = {
                                    android.widget.Toast.makeText(
                                        context,
                                        context.getString(R.string.rec_file_unavailable),
                                        android.widget.Toast.LENGTH_LONG,
                                    ).show()
                                },
                            )
                        },
                        onStop = { pendingStop = rec },
                        onRecheck = {
                            vm.recheckOutput(rec.id) { available ->
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(
                                        if (available) R.string.rec_file_restored
                                        else R.string.rec_file_still_unavailable,
                                    ),
                                    android.widget.Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        onRetry = {
                            vm.retry(rec.id) { result ->
                                val message = result.fold(
                                    onSuccess = { context.getString(R.string.rec_retry_started) },
                                    onFailure = { error ->
                                        when (error.message) {
                                            "expired" -> context.getString(R.string.rec_failure_missed)
                                            "unsupported" -> context.getString(R.string.rec_failure_encrypted)
                                            "busy" -> context.getString(R.string.rec_busy)
                                            "no_space" -> context.getString(R.string.rec_no_space)
                                            "start_blocked" -> context.getString(R.string.rec_failure_start_blocked)
                                            "output_missing" -> context.getString(R.string.rec_file_unavailable)
                                            "premium" -> context.getString(R.string.subscription_checking_action)
                                            else -> context.getString(R.string.rec_retry_failed)
                                        }
                                    },
                                )
                                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                            }
                        },
                        onDelete = { pendingDelete = rec },
                    )
                }
            }
        }
    }
    pendingDelete?.let { recording ->
        val active = recording.status == RecordingStatus.SCHEDULED || recording.status == RecordingStatus.RECORDING
        ConfirmDialog(
            title = stringResource(if (active) R.string.recording_cancel_title else R.string.recording_delete_title),
            body = stringResource(if (active) R.string.recording_cancel_body else R.string.recording_delete_body, recording.title),
            confirmLabel = stringResource(if (active) R.string.rec_cancel else R.string.playlists_delete),
            dismissLabel = stringResource(R.string.cd_back),
            onConfirm = {
                pendingDelete = null
                vm.delete(recording.id)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    pendingStop?.let { recording ->
        ConfirmDialog(
            title = stringResource(R.string.recording_stop_title),
            body = stringResource(R.string.recording_stop_body, recording.title),
            confirmLabel = stringResource(R.string.recording_stop_action),
            dismissLabel = stringResource(R.string.cd_back),
            onConfirm = {
                pendingStop = null
                vm.stop(recording.id)
            },
            onDismiss = { pendingStop = null },
        )
    }
    pendingRuleDelete?.let { rule ->
        ConfirmDialog(
            title = stringResource(R.string.rec_delete_rule_title),
            body = stringResource(R.string.rec_delete_rule_body, rule.channelName),
            confirmLabel = stringResource(R.string.playlists_delete),
            dismissLabel = stringResource(R.string.cd_back),
            onConfirm = {
                pendingRuleDelete = null
                vm.deleteRule(rule.id)
            },
            onDismiss = { pendingRuleDelete = null },
        )
    }
    pendingSeriesRuleDelete?.let { rule ->
        ConfirmDialog(
            title = stringResource(R.string.rec_delete_series_rule_title),
            body = stringResource(R.string.rec_delete_series_rule_body, rule.seriesTitle, rule.channelName),
            confirmLabel = stringResource(R.string.playlists_delete),
            dismissLabel = stringResource(R.string.cd_back),
            onConfirm = {
                pendingSeriesRuleDelete = null
                vm.deleteSeriesRule(rule.id)
            },
            onDismiss = { pendingSeriesRuleDelete = null },
        )
    }
    if (showManualRecording) {
        ManualRecordingDialog(
            channels = manualChannels,
            clock24h = settings.clock24h,
            submitting = manualSubmitting,
            error = manualError,
            onQueryChange = vm::setManualQuery,
            onSchedule = { channel, startMs, endMs, recurrence ->
                manualSubmitting = true
                manualError = null
                vm.scheduleManual(
                    channel = channel,
                    title = if (recurrence == null) {
                        context.getString(R.string.rec_manual_title, channel.name)
                    } else {
                        context.getString(
                            R.string.rec_recurring_title,
                            channel.name,
                            context.getString(
                                if (recurrence == RecordingRecurrence.DAILY) R.string.rec_repeat_daily
                                else R.string.rec_repeat_weekly,
                            ),
                        )
                    },
                    startMs = startMs,
                    endMs = endMs,
                    recurrence = recurrence,
                ) { result ->
                    manualSubmitting = false
                    result.onSuccess {
                        showManualRecording = false
                        vm.setManualQuery("")
                        android.widget.Toast.makeText(
                            context,
                            context.getString(
                                if (recurrence == null) R.string.rec_manual_scheduled
                                else R.string.rec_recurring_scheduled,
                            ),
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                        if (!vm.exactAlarmAccess.value) {
                            vm.exactAlarmPermissionIntent()?.let { intent ->
                                runCatching { exactAlarmLauncher.launch(intent) }
                            }
                        }
                    }.onFailure { failure ->
                        manualError = when (failure.message) {
                            "busy" -> context.getString(R.string.rec_busy)
                            "no_space" -> context.getString(R.string.rec_no_space)
                            "past" -> context.getString(R.string.rec_manual_past)
                            "too_far" -> context.getString(R.string.rec_manual_too_far)
                            "invalid_duration", "invalid" -> context.getString(R.string.rec_manual_invalid)
                            "premium" -> {
                                showManualRecording = false
                                context.getString(R.string.subscription_checking_action)
                            }
                            else -> context.getString(R.string.rec_failed)
                        }
                    }
                }
            },
            onDismiss = {
                showManualRecording = false
                manualSubmitting = false
                manualError = null
                vm.setManualQuery("")
            },
        )
    }
}

@Composable
private fun ReminderRow(
    reminder: ProgramReminder,
    clock24h: Boolean,
    onCancel: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(reminder.title, color = colors.onBackground, fontSize = 15.sp)
            Text(
                stringResource(
                    R.string.reminder_list_detail,
                    reminder.channelName,
                    TimeFmt.dateTime(reminder.startMs, clock24h),
                ),
                color = colors.muted,
                fontSize = 12.sp,
            )
        }
        FocusButton(stringResource(R.string.reminder_cancel), onCancel)
    }
}

@Composable
private fun RecordingRuleRow(
    rule: RecordingRule,
    clock24h: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val recurrence = stringResource(
        if (rule.recurrence == RecordingRecurrence.DAILY) R.string.rec_repeat_daily
        else R.string.rec_repeat_weekly,
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(rule.channelName, color = colors.onBackground, fontSize = 15.sp)
            Text(
                if (rule.enabled) {
                    stringResource(
                        R.string.rec_rule_detail,
                        recurrence,
                        TimeFmt.dateTime(rule.nextStartMs, clock24h),
                    )
                } else {
                    stringResource(R.string.rec_rule_paused_detail, recurrence)
                },
                color = colors.muted,
                fontSize = 12.sp,
            )
        }
        FocusButton(
            stringResource(if (rule.enabled) R.string.rec_rule_pause else R.string.rec_rule_resume),
            onToggle,
        )
        Spacer(Modifier.padding(4.dp))
        FocusButton(stringResource(R.string.playlists_delete), onDelete)
    }
}

@Composable
private fun SeriesRecordingRuleRow(
    rule: SeriesRecordingRule,
    clock24h: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(rule.seriesTitle, color = colors.onBackground, fontSize = 15.sp)
            Text(
                when {
                    !rule.enabled -> stringResource(R.string.rec_series_paused, rule.channelName)
                    rule.nextStartMs > 0L -> stringResource(
                        R.string.rec_series_next,
                        rule.channelName,
                        TimeFmt.dateTime(rule.nextStartMs, clock24h),
                    )
                    else -> stringResource(R.string.rec_series_waiting_epg, rule.channelName)
                },
                color = colors.muted,
                fontSize = 12.sp,
            )
        }
        FocusButton(
            stringResource(if (rule.enabled) R.string.rec_rule_pause else R.string.rec_rule_resume),
            onToggle,
        )
        Spacer(Modifier.padding(4.dp))
        FocusButton(stringResource(R.string.playlists_delete), onDelete)
    }
}

@Composable
private fun RecordingRow(
    rec: Recording,
    clock24h: Boolean,
    nowMs: Long,
    onPlay: () -> Unit,
    onStop: () -> Unit,
    onRecheck: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    val status = when (rec.status) {
        RecordingStatus.SCHEDULED -> stringResource(R.string.rec_scheduled)
        RecordingStatus.RECORDING -> stringResource(R.string.rec_recording)
        RecordingStatus.COMPLETED -> stringResource(R.string.rec_completed)
        RecordingStatus.FAILED -> stringResource(R.string.rec_failed)
    }
    val active = rec.status == RecordingStatus.SCHEDULED || rec.status == RecordingStatus.RECORDING
    val durationMs = (rec.endMs - rec.startMs).coerceAtLeast(1L)
    val elapsedMs = (nowMs - rec.startMs).coerceIn(0L, durationMs)
    val progress = when (rec.status) {
        RecordingStatus.SCHEDULED -> 0f
        RecordingStatus.RECORDING -> elapsedMs.toFloat() / durationMs.toFloat()
        RecordingStatus.COMPLETED -> 1f
        RecordingStatus.FAILED -> 0f
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(rec.title, color = colors.onBackground, fontSize = 15.sp)
            Text(
                "$status  ·  ${TimeFmt.range(rec.startMs, rec.endMs, clock24h)}  ·  ${formatBytes(rec.bytes)}",
                color = colors.muted,
                fontSize = 12.sp,
            )
            if (active) {
                val timing = if (rec.status == RecordingStatus.SCHEDULED) {
                    stringResource(R.string.rec_starts_in, TimeFmt.duration((rec.startMs - nowMs).coerceAtLeast(0L)))
                } else {
                    stringResource(R.string.rec_elapsed, TimeFmt.duration(elapsedMs), TimeFmt.duration(durationMs))
                }
                Text(timing, color = colors.muted, fontSize = 12.sp)
            }
            if (rec.status == RecordingStatus.FAILED) {
                Text(
                    stringResource(recordingFailureMessage(rec.failureReason)),
                    color = colors.muted,
                    fontSize = 12.sp,
                )
            }
            if (active || rec.status == RecordingStatus.COMPLETED) {
                Spacer(Modifier.height(8.dp))
                RecordingProgressBar(progress)
            }
        }
        if (rec.status == RecordingStatus.COMPLETED && rec.fileUri.isNotBlank()) {
            FocusButton(stringResource(R.string.play), onPlay)
        }
        if (rec.status == RecordingStatus.FAILED && rec.fileUri.isNotBlank() && rec.bytes > 0L) {
            FocusButton(stringResource(R.string.rec_play_partial), onPlay)
        }
        if (rec.status == RecordingStatus.RECORDING) {
            FocusButton(stringResource(R.string.recording_stop_action), onStop)
        }
        if (
            rec.status == RecordingStatus.FAILED &&
            rec.failureReason == RecordingFailureReason.OUTPUT_MISSING &&
            rec.fileUri.isNotBlank()
        ) {
            FocusButton(stringResource(R.string.rec_check_file), onRecheck)
        }
        if (
            rec.status == RecordingStatus.FAILED &&
            rec.endMs > nowMs &&
            rec.failureReason != RecordingFailureReason.ENCRYPTED_STREAM &&
            rec.failureReason != RecordingFailureReason.OUTPUT_MISSING
        ) {
            FocusButton(stringResource(R.string.rec_retry), onRetry)
        }
        Spacer(Modifier.padding(4.dp))
        FocusButton(
            stringResource(if (active) R.string.rec_cancel else R.string.playlists_delete),
            onDelete,
        )
    }
}

private fun recordingFailureMessage(reason: RecordingFailureReason): Int = when (reason) {
    RecordingFailureReason.NONE,
    RecordingFailureReason.UNKNOWN -> R.string.rec_failure_unknown
    RecordingFailureReason.MISSED -> R.string.rec_failure_missed
    RecordingFailureReason.START_BLOCKED -> R.string.rec_failure_start_blocked
    RecordingFailureReason.CHANNEL_UNAVAILABLE -> R.string.rec_failure_channel_unavailable
    RecordingFailureReason.OUTPUT_UNAVAILABLE -> R.string.rec_failure_output_unavailable
    RecordingFailureReason.OUTPUT_MISSING -> R.string.rec_failure_output_missing
    RecordingFailureReason.STORAGE_FULL -> R.string.rec_failure_storage_full
    RecordingFailureReason.STORAGE_PERMISSION -> R.string.rec_failure_storage_permission
    RecordingFailureReason.ENCRYPTED_STREAM -> R.string.rec_failure_encrypted
    RecordingFailureReason.STREAM_HTTP -> R.string.rec_failure_http
    RecordingFailureReason.STREAM_EMPTY -> R.string.rec_failure_empty
    RecordingFailureReason.STREAM_INTERRUPTED -> R.string.rec_failure_interrupted
    RecordingFailureReason.CONFLICT -> R.string.rec_failure_conflict
}

@Composable
private fun RecordingProgressBar(progress: Float) {
    val colors = LocalNovaPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.surface2),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(5.dp)
                .background(colors.accent),
        )
    }
}
