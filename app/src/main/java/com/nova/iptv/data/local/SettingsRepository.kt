package com.nova.iptv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nova.iptv.core.util.hashPin
import com.nova.iptv.domain.model.AnimSpeed
import com.nova.iptv.domain.model.AppSettings
import com.nova.iptv.domain.model.PosterSize
import com.nova.iptv.domain.model.AspectMode
import com.nova.iptv.domain.model.BufferSize
import com.nova.iptv.domain.model.CatalogSort
import com.nova.iptv.domain.model.EpgRowHeight
import com.nova.iptv.domain.model.HomeCategory
import com.nova.iptv.domain.model.ListStyle
import com.nova.iptv.domain.model.ProviderConnectionLimits
import com.nova.iptv.domain.model.RemoteButtonAction
import com.nova.iptv.domain.model.StartupMode
import com.nova.iptv.domain.model.ThemeName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

import com.nova.iptv.domain.contract.CredentialStore
import com.nova.iptv.domain.contract.SecureStorageException
import com.nova.iptv.domain.contract.SettingsAccess

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "nova_settings")

@Singleton
class SettingsRepository(
    private val store: DataStore<Preferences>,
    private val vault: CredentialStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SettingsAccess {
    @Inject constructor(
        @ApplicationContext context: Context,
        vault: PasswordVault,
    ) : this(context.settingsStore, vault)
    private val settingsWriteLock = Mutex()
    private val pinAttemptLock = Mutex()
    private var pinGuardInitialized = false
    private var pinGuard = PinGuardState()

    override val loadedSettings: StateFlow<AppSettings?> = store.data
        .map<Preferences, AppSettings?> { preferences ->
            initializePinGuard(preferences)
            preferences.toSettings()
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: StateFlow<AppSettings> = loadedSettings
        .map { it ?: AppSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    override val providerConnectionLimits: StateFlow<ProviderConnectionLimits> = store.data
        .map { preferences ->
            ProviderConnectionLimits(
                reported = decodeProviderLimits(preferences[Keys.providerReportedLimits]),
                manual = decodeProviderLimits(preferences[Keys.providerManualLimits]),
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, ProviderConnectionLimits())

    override suspend fun update(transform: (AppSettings) -> AppSettings) = settingsWriteLock.withLock {
        // Read from the DataStore transaction itself. The public StateFlow starts
        // with a UI placeholder and may lag a completed write, so it must never
        // be the source for a read-modify-write operation.
        store.edit { p ->
            val next = transform(p.toSettings())
            if (next.openSubtitlesPassword.isBlank()) {
                vault.deleteSecret(PasswordVault.OPENSUBTITLES)
            } else {
                val current = vault.getSecret(PasswordVault.OPENSUBTITLES)
                if (current != next.openSubtitlesPassword) {
                    val saved = vault.putSecret(PasswordVault.OPENSUBTITLES, next.openSubtitlesPassword) &&
                        vault.getSecret(PasswordVault.OPENSUBTITLES) == next.openSubtitlesPassword
                    if (!saved) {
                        throw SecureStorageException("Secure credential storage is unavailable")
                    }
                }
            }
            p[Keys.theme] = next.theme.name
            p[Keys.accent] = next.accentArgb
            p[Keys.fontScale] = next.fontScale
            p[Keys.listStyle] = next.listStyle.name
            p[Keys.posterSize] = next.posterSize.name
            p[Keys.showNumbers] = next.showNumbers
            p[Keys.clock24h] = next.clock24h
            p[Keys.animSpeed] = next.animSpeed.name
            p[Keys.panelOpacity] = next.panelOpacity
            p[Keys.logoSize] = next.logoSize
            p[Keys.epgHours] = next.epgHours
            p[Keys.epgRowHeight] = next.epgRowHeight.name
            p[Keys.epgGridLines] = next.epgGridLines
            p[Keys.epgPastDays] = next.epgPastDays
            p[Keys.epgTimeShift] = next.epgTimeShiftHours
            p[Keys.updateEpgOnStart] = next.updateEpgOnStart
            p[Keys.updateEpgOnPlaylist] = next.updateEpgOnPlaylistChange
            p[Keys.preferEpgLogos] = next.preferEpgLogos
            p[Keys.normalizeCategoryNames] = next.normalizeCategoryNames
            p[Keys.preview] = next.preview
            p[Keys.autoplayPreview] = next.autoplayPreview
            p[Keys.overlayTimeout] = next.overlayTimeoutSec
            p[Keys.bufferSize] = next.bufferSize.name
            p[Keys.liveBufferSize] = next.liveBufferSize.name
            p[Keys.afr] = next.afr
            p[Keys.liveAfr] = next.liveAfr
            p[Keys.liveTunneling] = next.liveTunneling
            p[Keys.liveTargetOffset] = next.liveTargetOffsetMs
            p[Keys.aspect] = next.aspect.name
            p[Keys.seekStep] = next.seekStepSec
            p[Keys.subtitleSize] = next.subtitleSize
            p[Keys.autoPlayNextEpisode] = next.autoPlayNextEpisode
            p[Keys.tvHomeContinueWatching] = next.tvHomeContinueWatching
            p[Keys.quickZapBrowseMode] = next.quickZapBrowseMode
            p[Keys.vodTunneling] = next.vodTunneling
            val externalPkg = next.externalPlayerPackage.trim()
            val vodOnly = if (externalPkg.isBlank()) false else next.externalPlayerVodOnly
            p[Keys.externalPlayer] = externalPkg
            p[Keys.externalPlayerVodOnly] = vodOnly
            p[Keys.remoteOkShortAction] = next.remoteOkShortAction.name
            p[Keys.remoteOkLongAction] = next.remoteOkLongAction.name
            p[Keys.remoteUpAction] = next.remoteUpAction.name
            p[Keys.remoteDownAction] = next.remoteDownAction.name
            p[Keys.remoteLeftLiveAction] = next.remoteLeftLiveAction.name
            p[Keys.remoteRightLiveAction] = next.remoteRightLiveAction.name
            p[Keys.remoteLeftVodAction] = next.remoteLeftVodAction.name
            p[Keys.remoteRightVodAction] = next.remoteRightVodAction.name
            p[Keys.remoteMenuAction] = next.remoteMenuAction.name
            p[Keys.remoteRedAction] = next.remoteRedAction.name
            p[Keys.remoteGreenAction] = next.remoteGreenAction.name
            p[Keys.remoteYellowAction] = next.remoteYellowAction.name
            p[Keys.remoteBlueAction] = next.remoteBlueAction.name
            p[Keys.startup] = next.startupMode.name
            p[Keys.lastChannel] = next.lastChannelId
            p[Keys.previousChannel] = next.previousChannelId
            p[Keys.lastPlaylist] = next.lastPlaylistId
            p[Keys.lastCategory] = next.lastCategory.name
            p[Keys.lastGroup] = next.lastGroup
            p[Keys.movieSort] = next.movieSort.name
            p[Keys.seriesSort] = next.seriesSort.name
            p[Keys.liveSort] = next.liveSort.name
            p[Keys.multiViewPlaylist] = next.multiViewPlaylistId
            p[Keys.multiViewLayout] = next.multiViewLayout
            p[Keys.multiViewChannel1] = next.multiViewChannel1Id
            p[Keys.multiViewChannel2] = next.multiViewChannel2Id
            p[Keys.multiViewChannel3] = next.multiViewChannel3Id
            p[Keys.multiViewChannel4] = next.multiViewChannel4Id
            p[Keys.sleepTimerEndAt] = next.sleepTimerEndAtMs
            p[Keys.parental] = next.parentalEnabled
            p[Keys.pinHash] = next.parentalPinHash
            p[Keys.pinSalt] = next.parentalPinSalt
            p[Keys.lockedGroups] = next.lockedGroups.joinToString("\n")
            // Removed in v1.0.5: parental configuration is always protected
            // once a PIN exists. Clear the obsolete opt-out on the next write.
            p.remove(Keys.legacyLockSettings)
            p[Keys.recPadding] = next.recPaddingMin
            p[Keys.recConcurrent] = next.recConcurrentLimit
            p[Keys.recTree] = next.recTreeUri
            p[Keys.recDeleteWatched] = next.recDeleteWatched
            p[Keys.heroTrailers] = next.heroTrailers
            p[Keys.updateOnStart] = next.updateOnStart
            p[Keys.firstRun] = next.firstRunDone
            p[Keys.tmdb] = next.tmdbKey
            p[Keys.omdb] = next.omdbKey
            p[Keys.openSubtitles] = next.openSubtitlesKey
            p[Keys.openSubtitlesUser] = next.openSubtitlesUser
            p.remove(Keys.openSubtitlesPassword)
            p[Keys.subtitleLanguage] = next.subtitleLanguage
            p[Keys.preferredAudioLanguage] = next.preferredAudioLanguage
            p[Keys.preferredSubtitleLanguage] = next.preferredSubtitleLanguage
            p[Keys.liveAutoBackup] = next.liveAutoBackup
            p[Keys.openSubtitlesAuto] = next.openSubtitlesAuto
            p[Keys.groupOrder] = next.groupOrderJson
            p[Keys.strip] = next.nameStripTokens
            p[Keys.debugEpg] = next.debugEpgTimes
            p[Keys.warnOnCellular] = next.warnOnCellular
            p[Keys.cellularMaxBitrateKbps] = next.cellularMaxBitrateKbps
        }
        Unit
    }

    override suspend fun setPin(pin: String) {
        resetPinGuard()
        val salt = UUID.randomUUID().toString()
        update { it.copy(parentalPinHash = hashPin(pin, salt), parentalPinSalt = salt, parentalEnabled = true) }
    }

    override suspend fun verifyPin(pin: String): Boolean {
        val s = loadedSettings.value ?: return false
        if (s.parentalPinHash.isEmpty()) return true
        return pinAttemptLock.withLock {
            val valid = hashPin(pin, s.parentalPinSalt) == s.parentalPinHash
            val result = PinGuardPolicy.evaluate(pinGuard, System.currentTimeMillis(), valid)
            if (result.next != pinGuard) {
                pinGuard = result.next
                persistPinGuard(result.next)
            }
            result.accepted
        }
    }

    override suspend fun setReportedProviderConnectionLimit(playlistId: String, limit: Int?) {
        updateProviderLimit(Keys.providerReportedLimits, playlistId, limit)
    }

    override suspend fun setManualProviderConnectionLimit(playlistId: String, limit: Int?) {
        updateProviderLimit(Keys.providerManualLimits, playlistId, limit)
    }

    override suspend fun clearProviderConnectionLimits(playlistId: String) {
        if (playlistId.isBlank()) return
        store.edit { preferences ->
            listOf(Keys.providerReportedLimits, Keys.providerManualLimits).forEach { key ->
                val updated = decodeProviderLimits(preferences[key]) - playlistId
                if (updated.isEmpty()) preferences.remove(key) else preferences[key] = encodeProviderLimits(updated)
            }
        }
    }

    suspend fun getPendingRestoreFlags(playlistId: String): PendingPlaylistRestoreFlags? {
        if (playlistId.isBlank()) return null
        val raw = store.data.first()[Keys.pendingRestoreFlags]
        return PendingRestoreFlagsCodec.decode(raw)[playlistId]
    }

    suspend fun savePendingRestoreFlags(flagsByPlaylist: Map<String, PendingPlaylistRestoreFlags>) {
        if (flagsByPlaylist.isEmpty()) return
        store.edit { preferences ->
            val merged = PendingRestoreFlagsCodec.decode(preferences[Keys.pendingRestoreFlags]).toMutableMap()
            flagsByPlaylist.forEach { (playlistId, flags) ->
                if (playlistId.isBlank()) return@forEach
                if (flags.isEmpty) merged.remove(playlistId) else merged[playlistId] = flags
            }
            val encoded = PendingRestoreFlagsCodec.encode(merged)
            if (encoded.isBlank()) preferences.remove(Keys.pendingRestoreFlags)
            else preferences[Keys.pendingRestoreFlags] = encoded
        }
    }

    suspend fun clearPendingRestoreFlags(playlistId: String, keepWatchlist: Boolean = false) {
        if (playlistId.isBlank()) return
        store.edit { preferences ->
            val current = PendingRestoreFlagsCodec.decode(preferences[Keys.pendingRestoreFlags]).toMutableMap()
            val existing = current[playlistId] ?: return@edit
            val updated = if (keepWatchlist && existing.watchlistVodIds.isNotEmpty()) {
                PendingPlaylistRestoreFlags(watchlistVodIds = existing.watchlistVodIds)
            } else {
                null
            }
            if (updated == null) current.remove(playlistId) else current[playlistId] = updated
            val encoded = PendingRestoreFlagsCodec.encode(current)
            if (encoded.isBlank()) preferences.remove(Keys.pendingRestoreFlags)
            else preferences[Keys.pendingRestoreFlags] = encoded
        }
    }

    private suspend fun updateProviderLimit(key: Preferences.Key<String>, playlistId: String, limit: Int?) {
        if (playlistId.isBlank()) return
        store.edit { preferences ->
            val current = decodeProviderLimits(preferences[key]).toMutableMap()
            if (limit != null && limit > 0) current[playlistId] = limit else current.remove(playlistId)
            if (current.isEmpty()) preferences.remove(key) else preferences[key] = encodeProviderLimits(current)
        }
    }

    suspend fun reset() {
        store.edit { it.clear() }
        resetPinGuard()
    }

    suspend fun resetAllSettings() {
        update { current -> SettingsResetPolicy.reset(current) }
    }

    private suspend fun initializePinGuard(preferences: Preferences) {
        pinAttemptLock.withLock {
            if (pinGuardInitialized) return
            pinGuard = PinGuardState(
                failedAttempts = preferences[Keys.pinFailedAttempts] ?: 0,
                blockedUntilEpochMs = preferences[Keys.pinBlockedUntilEpochMs] ?: 0L,
            )
            pinGuardInitialized = true
        }
    }

    private suspend fun resetPinGuard() {
        pinAttemptLock.withLock {
            pinGuard = PinGuardState()
            pinGuardInitialized = true
            persistPinGuard(pinGuard)
        }
    }

    private suspend fun persistPinGuard(state: PinGuardState) {
        store.edit { preferences ->
            preferences[Keys.pinFailedAttempts] = state.failedAttempts
            preferences[Keys.pinBlockedUntilEpochMs] = state.blockedUntilEpochMs
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        fun <T> Preferences.getOr(key: Preferences.Key<T>, fallback: T): T = this[key] ?: fallback
        return AppSettings(
            theme = enumValueOfOr(this[Keys.theme], ThemeName.MIDNIGHT),
            accentArgb = getOr(Keys.accent, 0xFFC9A36A),
            fontScale = getOr(Keys.fontScale, 1f),
            listStyle = enumValueOfOr(this[Keys.listStyle], ListStyle.LIST),
            posterSize = enumValueOfOr(this[Keys.posterSize], PosterSize.MEDIUM),
            showNumbers = getOr(Keys.showNumbers, true),
            clock24h = getOr(Keys.clock24h, true),
            animSpeed = enumValueOfOr(this[Keys.animSpeed], AnimSpeed.NORMAL),
            panelOpacity = getOr(Keys.panelOpacity, 0.78f),
            logoSize = getOr(Keys.logoSize, 48),
            epgHours = getOr(Keys.epgHours, 4),
            epgRowHeight = enumValueOfOr(this[Keys.epgRowHeight], EpgRowHeight.NORMAL),
            epgGridLines = getOr(Keys.epgGridLines, true),
            epgPastDays = getOr(Keys.epgPastDays, 2),
            epgTimeShiftHours = getOr(Keys.epgTimeShift, 0),
            updateEpgOnStart = getOr(Keys.updateEpgOnStart, false),
            updateEpgOnPlaylistChange = getOr(Keys.updateEpgOnPlaylist, true),
            preferEpgLogos = getOr(Keys.preferEpgLogos, false),
            normalizeCategoryNames = getOr(Keys.normalizeCategoryNames, true),
            preview = getOr(Keys.preview, true),
            autoplayPreview = getOr(Keys.autoplayPreview, false),
            overlayTimeoutSec = getOr(Keys.overlayTimeout, 5),
            bufferSize = enumValueOfOr(this[Keys.bufferSize], BufferSize.MEDIUM).let {
                if (it == BufferSize.NONE) BufferSize.MEDIUM else it
            },
            liveBufferSize = enumValueOfOr(this[Keys.liveBufferSize], BufferSize.MEDIUM).let {
                if (it == BufferSize.NONE) BufferSize.MEDIUM else it
            },
            afr = getOr(Keys.afr, false),
            liveAfr = getOr(Keys.liveAfr, false),
            liveTunneling = getOr(Keys.liveTunneling, false),
            liveTargetOffsetMs = getOr(Keys.liveTargetOffset, 0),
            aspect = enumValueOfOr(this[Keys.aspect], AspectMode.FIT),
            seekStepSec = getOr(Keys.seekStep, 10),
            subtitleSize = getOr(Keys.subtitleSize, 18),
            autoPlayNextEpisode = getOr(Keys.autoPlayNextEpisode, true),
            tvHomeContinueWatching = getOr(Keys.tvHomeContinueWatching, false),
            quickZapBrowseMode = getOr(Keys.quickZapBrowseMode, false),
            vodTunneling = getOr(Keys.vodTunneling, false),
            externalPlayerPackage = getOr(Keys.externalPlayer, ""),
            externalPlayerVodOnly = getOr(Keys.externalPlayerVodOnly, false),
            remoteOkShortAction = enumValueOfOr(this[Keys.remoteOkShortAction], RemoteButtonAction.SHOW_CONTROLS),
            remoteOkLongAction = enumValueOfOr(this[Keys.remoteOkLongAction], RemoteButtonAction.QUICK_CHANNEL_LIST),
            remoteUpAction = enumValueOfOr(this[Keys.remoteUpAction], RemoteButtonAction.CHANNEL_UP),
            remoteDownAction = enumValueOfOr(this[Keys.remoteDownAction], RemoteButtonAction.CHANNEL_DOWN),
            remoteLeftLiveAction = enumValueOfOr(this[Keys.remoteLeftLiveAction], RemoteButtonAction.LAST_CHANNEL),
            remoteRightLiveAction = enumValueOfOr(this[Keys.remoteRightLiveAction], RemoteButtonAction.QUICK_CHANNEL_LIST),
            remoteLeftVodAction = enumValueOfOr(this[Keys.remoteLeftVodAction], RemoteButtonAction.SEEK_BACKWARD),
            remoteRightVodAction = enumValueOfOr(this[Keys.remoteRightVodAction], RemoteButtonAction.SEEK_FORWARD),
            remoteMenuAction = enumValueOfOr(this[Keys.remoteMenuAction], RemoteButtonAction.OPTIONS),
            remoteRedAction = enumValueOfOr(this[Keys.remoteRedAction], RemoteButtonAction.RECORD),
            remoteGreenAction = enumValueOfOr(this[Keys.remoteGreenAction], RemoteButtonAction.GUIDE),
            remoteYellowAction = enumValueOfOr(this[Keys.remoteYellowAction], RemoteButtonAction.LAST_CHANNEL),
            remoteBlueAction = enumValueOfOr(this[Keys.remoteBlueAction], RemoteButtonAction.CAPTIONS),
            startupMode = enumValueOfOr(this[Keys.startup], StartupMode.HOME),
            lastChannelId = getOr(Keys.lastChannel, ""),
            previousChannelId = getOr(Keys.previousChannel, ""),
            lastPlaylistId = getOr(Keys.lastPlaylist, ""),
            lastCategory = enumValueOfOr(this[Keys.lastCategory], HomeCategory.LIVE),
            lastGroup = getOr(Keys.lastGroup, ""),
            movieSort = enumValueOfOr(this[Keys.movieSort], CatalogSort.PROVIDER),
            seriesSort = enumValueOfOr(this[Keys.seriesSort], CatalogSort.PROVIDER),
            liveSort = enumValueOfOr(this[Keys.liveSort], CatalogSort.PROVIDER),
            multiViewPlaylistId = getOr(Keys.multiViewPlaylist, ""),
            multiViewLayout = getOr(Keys.multiViewLayout, 2).let { if (it == 4) 4 else 2 },
            multiViewChannel1Id = getOr(Keys.multiViewChannel1, ""),
            multiViewChannel2Id = getOr(Keys.multiViewChannel2, ""),
            multiViewChannel3Id = getOr(Keys.multiViewChannel3, ""),
            multiViewChannel4Id = getOr(Keys.multiViewChannel4, ""),
            sleepTimerEndAtMs = getOr(Keys.sleepTimerEndAt, 0L),
            parentalEnabled = getOr(Keys.parental, false),
            parentalPinHash = getOr(Keys.pinHash, ""),
            parentalPinSalt = getOr(Keys.pinSalt, ""),
            lockedGroups = getOr(Keys.lockedGroups, "").split('\n').filter { it.isNotBlank() }.toSet(),
            recPaddingMin = getOr(Keys.recPadding, 3),
            recConcurrentLimit = getOr(Keys.recConcurrent, 2),
            recTreeUri = getOr(Keys.recTree, ""),
            recDeleteWatched = getOr(Keys.recDeleteWatched, false),
            heroTrailers = getOr(Keys.heroTrailers, false),
            updateOnStart = getOr(Keys.updateOnStart, false),
            firstRunDone = getOr(Keys.firstRun, false),
            tmdbKey = getOr(Keys.tmdb, ""),
            omdbKey = getOr(Keys.omdb, ""),
            openSubtitlesKey = getOr(Keys.openSubtitles, ""),
            openSubtitlesUser = getOr(Keys.openSubtitlesUser, ""),
            openSubtitlesPassword = openSubtitlesPasswordFrom(this),
            subtitleLanguage = getOr(Keys.subtitleLanguage, "en"),
            preferredAudioLanguage = getOr(Keys.preferredAudioLanguage, ""),
            preferredSubtitleLanguage = getOr(Keys.preferredSubtitleLanguage, ""),
            liveAutoBackup = getOr(Keys.liveAutoBackup, true),
            openSubtitlesAuto = getOr(Keys.openSubtitlesAuto, false),
            groupOrderJson = getOr(Keys.groupOrder, ""),
            nameStripTokens = getOr(Keys.strip, "HD,FHD,4K,UHD,HEVC,50FPS,60FPS,H265,H264"),
            debugEpgTimes = getOr(Keys.debugEpg, false),
            warnOnCellular = getOr(Keys.warnOnCellular, true),
            cellularMaxBitrateKbps = getOr(Keys.cellularMaxBitrateKbps, 0),
        )
    }

    private fun openSubtitlesPasswordFrom(prefs: Preferences): String {
        val fromVault = vault.getSecret(PasswordVault.OPENSUBTITLES)
        if (fromVault.isNotBlank()) return fromVault
        val legacy = prefs[Keys.openSubtitlesPassword].orEmpty()
        if (legacy.isNotBlank()) {
            vault.putSecret(PasswordVault.OPENSUBTITLES, legacy)
        }
        return legacy
    }

    private inline fun <reified T : Enum<T>> enumValueOfOr(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val accent = longPreferencesKey("accent")
        val fontScale = floatPreferencesKey("fontScale")
        val listStyle = stringPreferencesKey("listStyle")
        val posterSize = stringPreferencesKey("posterSize")
        val showNumbers = booleanPreferencesKey("showNumbers")
        val clock24h = booleanPreferencesKey("clock24h")
        val animSpeed = stringPreferencesKey("animSpeed")
        val panelOpacity = floatPreferencesKey("panelOpacity")
        val logoSize = intPreferencesKey("logoSize")
        val epgHours = intPreferencesKey("epgHours")
        val epgRowHeight = stringPreferencesKey("epgRowHeight")
        val epgGridLines = booleanPreferencesKey("epgGridLines")
        val epgPastDays = intPreferencesKey("epgPastDays")
        val epgTimeShift = intPreferencesKey("epgTimeShift")
        val updateEpgOnStart = booleanPreferencesKey("updateEpgOnStart")
        val updateEpgOnPlaylist = booleanPreferencesKey("updateEpgOnPlaylist")
        val preferEpgLogos = booleanPreferencesKey("preferEpgLogos")
        val normalizeCategoryNames = booleanPreferencesKey("normalizeCategoryNames")
        val preview = booleanPreferencesKey("preview")
        val autoplayPreview = booleanPreferencesKey("autoplayPreview")
        val overlayTimeout = intPreferencesKey("overlayTimeout")
        val bufferSize = stringPreferencesKey("bufferSize")
        val liveBufferSize = stringPreferencesKey("liveBufferSize")
        val afr = booleanPreferencesKey("afr")
        val liveAfr = booleanPreferencesKey("liveAfr")
        val liveTunneling = booleanPreferencesKey("liveTunneling")
        val liveTargetOffset = intPreferencesKey("liveTargetOffset")
        val aspect = stringPreferencesKey("aspect")
        val seekStep = intPreferencesKey("seekStep")
        val subtitleSize = intPreferencesKey("subtitleSize")
        val autoPlayNextEpisode = booleanPreferencesKey("autoPlayNextEpisode")
        val tvHomeContinueWatching = booleanPreferencesKey("tvHomeContinueWatching")
        val quickZapBrowseMode = booleanPreferencesKey("quickZapBrowseMode")
        val vodTunneling = booleanPreferencesKey("vodTunneling")
        val externalPlayer = stringPreferencesKey("externalPlayer")
        val externalPlayerVodOnly = booleanPreferencesKey("externalPlayerVodOnly")
        val remoteOkShortAction = stringPreferencesKey("remoteOkShortAction")
        val remoteOkLongAction = stringPreferencesKey("remoteOkLongAction")
        val remoteUpAction = stringPreferencesKey("remoteUpAction")
        val remoteDownAction = stringPreferencesKey("remoteDownAction")
        val remoteLeftLiveAction = stringPreferencesKey("remoteLeftLiveAction")
        val remoteRightLiveAction = stringPreferencesKey("remoteRightLiveAction")
        val remoteLeftVodAction = stringPreferencesKey("remoteLeftVodAction")
        val remoteRightVodAction = stringPreferencesKey("remoteRightVodAction")
        val remoteMenuAction = stringPreferencesKey("remoteMenuAction")
        val remoteRedAction = stringPreferencesKey("remoteRedAction")
        val remoteGreenAction = stringPreferencesKey("remoteGreenAction")
        val remoteYellowAction = stringPreferencesKey("remoteYellowAction")
        val remoteBlueAction = stringPreferencesKey("remoteBlueAction")
        val startup = stringPreferencesKey("startup")
        val lastChannel = stringPreferencesKey("lastChannel")
        val previousChannel = stringPreferencesKey("previousChannel")
        val lastPlaylist = stringPreferencesKey("lastPlaylist")
        val lastCategory = stringPreferencesKey("lastCategory")
        val lastGroup = stringPreferencesKey("lastGroup")
        val movieSort = stringPreferencesKey("movieSort")
        val seriesSort = stringPreferencesKey("seriesSort")
        val liveSort = stringPreferencesKey("liveSort")
        val multiViewPlaylist = stringPreferencesKey("multiViewPlaylist")
        val multiViewLayout = intPreferencesKey("multiViewLayout")
        val multiViewChannel1 = stringPreferencesKey("multiViewChannel1")
        val multiViewChannel2 = stringPreferencesKey("multiViewChannel2")
        val multiViewChannel3 = stringPreferencesKey("multiViewChannel3")
        val multiViewChannel4 = stringPreferencesKey("multiViewChannel4")
        val sleepTimerEndAt = longPreferencesKey("sleepTimerEndAtMs")
        val parental = booleanPreferencesKey("parental")
        val pinHash = stringPreferencesKey("pinHash")
        val pinSalt = stringPreferencesKey("pinSalt")
        val pinFailedAttempts = intPreferencesKey("pinFailedAttempts")
        val pinBlockedUntilEpochMs = longPreferencesKey("pinBlockedUntilEpochMs")
        val lockedGroups = stringPreferencesKey("lockedGroups")
        val legacyLockSettings = booleanPreferencesKey("lockSettings")
        val recPadding = intPreferencesKey("recPadding")
        val recConcurrent = intPreferencesKey("recConcurrent")
        val recTree = stringPreferencesKey("recTree")
        val recDeleteWatched = booleanPreferencesKey("recDeleteWatched")
        val heroTrailers = booleanPreferencesKey("heroTrailers")
        val updateOnStart = booleanPreferencesKey("updateOnStart")
        val firstRun = booleanPreferencesKey("firstRun")
        val tmdb = stringPreferencesKey("tmdb")
        val omdb = stringPreferencesKey("omdb")
        val openSubtitles = stringPreferencesKey("openSubtitles")
        val openSubtitlesUser = stringPreferencesKey("openSubtitlesUser")
        val openSubtitlesPassword = stringPreferencesKey("openSubtitlesPassword")
        val subtitleLanguage = stringPreferencesKey("subtitleLanguage")
        val preferredAudioLanguage = stringPreferencesKey("preferredAudioLanguage")
        val preferredSubtitleLanguage = stringPreferencesKey("preferredSubtitleLanguage")
        val liveAutoBackup = booleanPreferencesKey("liveAutoBackup")
        val openSubtitlesAuto = booleanPreferencesKey("openSubtitlesAuto")
        val groupOrder = stringPreferencesKey("groupOrder")
        val strip = stringPreferencesKey("strip")
        val debugEpg = booleanPreferencesKey("debugEpg")
        val warnOnCellular = booleanPreferencesKey("warnOnCellular")
        val cellularMaxBitrateKbps = intPreferencesKey("cellularMaxBitrateKbps")
        val providerReportedLimits = stringPreferencesKey("providerReportedConnectionLimits")
        val providerManualLimits = stringPreferencesKey("providerManualConnectionLimits")
        val pendingRestoreFlags = stringPreferencesKey("pendingRestoreFlags")
    }

}

data class PendingPlaylistRestoreFlags(
    val favoriteChannelIds: Set<String> = emptySet(),
    val hiddenChannelIds: Set<String> = emptySet(),
    val lockedChannelIds: Set<String> = emptySet(),
    val watchlistVodIds: Set<String> = emptySet(),
) {
    val isEmpty: Boolean
        get() = favoriteChannelIds.isEmpty() &&
            hiddenChannelIds.isEmpty() &&
            lockedChannelIds.isEmpty() &&
            watchlistVodIds.isEmpty()
}

internal object PendingRestoreFlagsCodec {
    private fun sanitize(token: String): String =
        token.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    fun encode(byPlaylist: Map<String, PendingPlaylistRestoreFlags>): String = buildList {
        byPlaylist.entries.sortedBy { it.key }.forEach { (rawPlaylistId, flags) ->
            val playlistId = sanitize(rawPlaylistId)
            if (playlistId.isBlank() || flags.isEmpty) return@forEach
            flags.favoriteChannelIds.sorted().forEach { id ->
                val clean = sanitize(id)
                if (clean.isNotBlank()) add("$playlistId\tF\t$clean")
            }
            flags.hiddenChannelIds.sorted().forEach { id ->
                val clean = sanitize(id)
                if (clean.isNotBlank()) add("$playlistId\tH\t$clean")
            }
            flags.lockedChannelIds.sorted().forEach { id ->
                val clean = sanitize(id)
                if (clean.isNotBlank()) add("$playlistId\tL\t$clean")
            }
            flags.watchlistVodIds.sorted().forEach { id ->
                val clean = sanitize(id)
                if (clean.isNotBlank()) add("$playlistId\tW\t$clean")
            }
        }
    }.joinToString("\n")

    fun decode(raw: String?): Map<String, PendingPlaylistRestoreFlags> {
        if (raw.isNullOrBlank()) return emptyMap()
        val favs = mutableMapOf<String, LinkedHashSet<String>>()
        val hidden = mutableMapOf<String, LinkedHashSet<String>>()
        val locked = mutableMapOf<String, LinkedHashSet<String>>()
        val watchlist = mutableMapOf<String, LinkedHashSet<String>>()
        val playlists = linkedSetOf<String>()

        raw.lineSequence().forEach { line ->
            val firstTab = line.indexOf('\t')
            if (firstTab <= 0) return@forEach
            val secondTab = line.indexOf('\t', firstTab + 1)
            if (secondTab <= firstTab + 1) return@forEach
            val playlistId = line.substring(0, firstTab).trim()
            val kind = line.substring(firstTab + 1, secondTab).trim()
            val itemId = line.substring(secondTab + 1).trim()
            if (playlistId.isBlank() || itemId.isBlank()) return@forEach
            when (kind) {
                "F" -> {
                    playlists += playlistId
                    favs.getOrPut(playlistId) { linkedSetOf() } += itemId
                }
                "H" -> {
                    playlists += playlistId
                    hidden.getOrPut(playlistId) { linkedSetOf() } += itemId
                }
                "L" -> {
                    playlists += playlistId
                    locked.getOrPut(playlistId) { linkedSetOf() } += itemId
                }
                "W" -> {
                    playlists += playlistId
                    watchlist.getOrPut(playlistId) { linkedSetOf() } += itemId
                }
            }
        }
        return playlists.associateWith { pid ->
            PendingPlaylistRestoreFlags(
                favoriteChannelIds = favs[pid].orEmpty(),
                hiddenChannelIds = hidden[pid].orEmpty(),
                lockedChannelIds = locked[pid].orEmpty(),
                watchlistVodIds = watchlist[pid].orEmpty(),
            )
        }.filterValues { !it.isEmpty }
    }
}

internal fun encodeProviderLimits(values: Map<String, Int>): String = values.entries
    .asSequence()
    .filter { (id, limit) -> id.isNotBlank() && '\t' !in id && '\n' !in id && limit > 0 }
    .sortedBy { it.key }
    .joinToString("\n") { (id, limit) -> "$id\t$limit" }

internal fun decodeProviderLimits(raw: String?): Map<String, Int> = raw.orEmpty()
    .lineSequence()
    .mapNotNull { line ->
        val separator = line.lastIndexOf('\t')
        if (separator <= 0) return@mapNotNull null
        val id = line.substring(0, separator)
        val limit = line.substring(separator + 1).toIntOrNull()?.takeIf { it > 0 }
        if (id.isBlank() || limit == null) null else id to limit
    }
    .toMap()

internal data class PinGuardState(
    val failedAttempts: Int = 0,
    val blockedUntilEpochMs: Long = 0L,
)

internal data class PinGuardResult(
    val accepted: Boolean,
    val next: PinGuardState,
)

internal object PinGuardPolicy {
    private const val MAX_PIN_ATTEMPTS = 5
    private const val PIN_RETRY_DELAY_MS = 30_000L

    fun evaluate(current: PinGuardState, nowEpochMs: Long, validPin: Boolean): PinGuardResult {
        if (nowEpochMs < current.blockedUntilEpochMs) return PinGuardResult(false, current)
        if (validPin) return PinGuardResult(true, PinGuardState())
        val failedAttempts = current.failedAttempts + 1
        val next = if (failedAttempts >= MAX_PIN_ATTEMPTS) {
            PinGuardState(blockedUntilEpochMs = nowEpochMs + PIN_RETRY_DELAY_MS)
        } else {
            PinGuardState(failedAttempts = failedAttempts)
        }
        return PinGuardResult(false, next)
    }
}

internal object ParentalSettingsPolicy {
    /** A configured PIN always protects its own configuration from replacement or bypass. */
    fun requiresPin(settings: AppSettings): Boolean = settings.parentalPinHash.isNotBlank()
}

/**
 * Coalesces rapid UI settings mutations into a single composed `(AppSettings) -> AppSettings`
 * transform without ever reading a potentially stale in-memory [AppSettings] snapshot.
 *
 * When flushed into [SettingsRepository.update], the composed transform executes against the
 * authoritative DataStore [Preferences] inside `settingsWriteLock`, preserving concurrent writes
 * such as [SettingsRepository.setPin].
 */
internal class SettingsTransformBuffer {
    private val lock = Any()
    private var pending: ((AppSettings) -> AppSettings)? = null

    fun enqueue(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val previous = pending
            pending = if (previous == null) transform else { current -> transform(previous(current)) }
        }
    }

    fun drain(): ((AppSettings) -> AppSettings)? = synchronized(lock) {
        pending.also { pending = null }
    }

    fun clear() = synchronized(lock) {
        pending = null
    }
}
