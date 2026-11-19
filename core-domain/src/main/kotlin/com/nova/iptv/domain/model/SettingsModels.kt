package com.nova.iptv.domain.model

enum class ListStyle { LIST, COMPACT, LOGOS }
enum class PosterSize { SMALL, MEDIUM, LARGE }
enum class ThemeName { MIDNIGHT, DARK, CINEMA, LIGHT }
enum class AnimSpeed { OFF, NORMAL, FAST }
enum class BufferSize { NONE, SMALL, MEDIUM, LARGE }
enum class AspectMode { FIT, RATIO_16_9, RATIO_4_3, FILL }
/**
 * Where the app opens. [HOME] is the TV Home tab (Ask Vesper, Continue Watching, Tonight, Watchlist);
 * [LIVE_TV] opens straight on the Live TV channel list. Stored by name, so adding entries is safe.
 */
enum class StartupMode { HOME, LIVE_TV, LAST_CHANNEL, FAVORITES, GUIDE }

enum class RemoteButtonAction {
    NONE,
    SHOW_CONTROLS,
    QUICK_CHANNEL_LIST,
    GUIDE,
    LAST_CHANNEL,
    ASPECT,
    AUDIO_TRACK,
    CAPTIONS,
    MULTI_VIEW,
    RECORD,
    CHANNEL_UP,
    CHANNEL_DOWN,
    SEEK_FORWARD,
    SEEK_BACKWARD,
    OPTIONS,
    PICTURE_IN_PICTURE,
    CONTEXT_MENU,
}

enum class EpgRowHeight { COMPACT, NORMAL, TALL }
/** TV side-rail tabs. Stored by name ([AppSettings.lastCategory]); [HOME] is the Home tab above Live TV. */
enum class HomeCategory { HOME, LIVE, MOVIES, SERIES, GUIDE, RECORDINGS, MULTIVIEW, SEARCH, SETTINGS }
enum class CatalogSort { PROVIDER, TITLE, NEWEST }

data class AppSettings(
    val theme: ThemeName = ThemeName.MIDNIGHT,
    val accentArgb: Long = 0xFFC9A36A,
    val fontScale: Float = 1.0f,
    val listStyle: ListStyle = ListStyle.LIST,
    val posterSize: PosterSize = PosterSize.MEDIUM,
    val showNumbers: Boolean = true,
    val clock24h: Boolean = true,
    val animSpeed: AnimSpeed = AnimSpeed.NORMAL,
    val panelOpacity: Float = 0.78f,
    val logoSize: Int = 48,
    val epgHours: Int = 4,
    val epgRowHeight: EpgRowHeight = EpgRowHeight.NORMAL,
    val epgGridLines: Boolean = true,
    val epgPastDays: Int = 2,
    val epgTimeShiftHours: Int = 0,
    val updateEpgOnStart: Boolean = false,
    val updateEpgOnPlaylistChange: Boolean = true,
    val preferEpgLogos: Boolean = false,
    val normalizeCategoryNames: Boolean = true,
    val preview: Boolean = true,
    val autoplayPreview: Boolean = false,
    val overlayTimeoutSec: Int = 5,
    val bufferSize: BufferSize = BufferSize.MEDIUM,
    val liveBufferSize: BufferSize = BufferSize.MEDIUM,
    val afr: Boolean = false,
    val liveAfr: Boolean = false,
    val liveTunneling: Boolean = false,
    val liveTargetOffsetMs: Int = 0,
    val aspect: AspectMode = AspectMode.FIT,
    val seekStepSec: Int = 10,
    val subtitleSize: Int = 18,
    val autoPlayNextEpisode: Boolean = true,
    val tvHomeContinueWatching: Boolean = false,
    val quickZapBrowseMode: Boolean = false,
    val vodTunneling: Boolean = false,
    val externalPlayerPackage: String = "",
    val externalPlayerVodOnly: Boolean = false,
    val remoteOkShortAction: RemoteButtonAction = RemoteButtonAction.SHOW_CONTROLS,
    val remoteOkLongAction: RemoteButtonAction = RemoteButtonAction.CONTEXT_MENU,
    val remoteUpAction: RemoteButtonAction = RemoteButtonAction.CHANNEL_UP,
    val remoteDownAction: RemoteButtonAction = RemoteButtonAction.CHANNEL_DOWN,
    val remoteLeftLiveAction: RemoteButtonAction = RemoteButtonAction.SEEK_BACKWARD,
    val remoteRightLiveAction: RemoteButtonAction = RemoteButtonAction.SEEK_FORWARD,
    val remoteLeftVodAction: RemoteButtonAction = RemoteButtonAction.SEEK_BACKWARD,
    val remoteRightVodAction: RemoteButtonAction = RemoteButtonAction.SEEK_FORWARD,
    val remoteMenuAction: RemoteButtonAction = RemoteButtonAction.OPTIONS,
    val remoteRedAction: RemoteButtonAction = RemoteButtonAction.RECORD,
    val remoteGreenAction: RemoteButtonAction = RemoteButtonAction.GUIDE,
    val remoteYellowAction: RemoteButtonAction = RemoteButtonAction.LAST_CHANNEL,
    val remoteBlueAction: RemoteButtonAction = RemoteButtonAction.CAPTIONS,
    val startupMode: StartupMode = StartupMode.HOME,
    val lastChannelId: String = "",
    val previousChannelId: String = "",
    val lastPlaylistId: String = "",
    val lastCategory: HomeCategory = HomeCategory.LIVE,
    val lastGroup: String = "",
    val movieSort: CatalogSort = CatalogSort.PROVIDER,
    val seriesSort: CatalogSort = CatalogSort.PROVIDER,
    val liveSort: CatalogSort = CatalogSort.PROVIDER,
    val multiViewPlaylistId: String = "",
    val multiViewLayout: Int = 2,
    val multiViewChannel1Id: String = "",
    val multiViewChannel2Id: String = "",
    val multiViewChannel3Id: String = "",
    val multiViewChannel4Id: String = "",
    val sleepTimerEndAtMs: Long = 0L,
    val parentalEnabled: Boolean = false,
    val parentalPinHash: String = "",
    val parentalPinSalt: String = "",
    val lockedGroups: Set<String> = emptySet(),
    val recPaddingMin: Int = 3,
    // How many captures may run at once. Clamped by RecordingSettingsPolicy in the app module; the
    // default matches the hard cap the recording service shipped with before this was adjustable.
    val recConcurrentLimit: Int = 2,
    val recTreeUri: String = "",
    val recDeleteWatched: Boolean = false,
    // Trailers from the Home spotlight, played in the app. Off by default: it spends provider/TMDB
    // lookups and Wi-Fi data the viewer did not ask for.
    val heroTrailers: Boolean = false,
    val updateOnStart: Boolean = false,
    val firstRunDone: Boolean = false,
    val tmdbKey: String = "",
    val omdbKey: String = "",
    val openSubtitlesKey: String = "",
    val openSubtitlesUser: String = "",
    val openSubtitlesPassword: String = "",
    val subtitleLanguage: String = "en",
    /** ISO 639-1 code of the audio track to prefer when a stream has several; "" = the stream's default. */
    val preferredAudioLanguage: String = "",
    /** Built-in subtitle track to turn on automatically; "" = off (only tracks the stream marks as forced/default). */
    val preferredSubtitleLanguage: String = "",
    /** When a live stream keeps failing, switch to the same channel from another source. */
    val liveAutoBackup: Boolean = true,
    val openSubtitlesAuto: Boolean = false,
    val groupOrderJson: String = "",
    val nameStripTokens: String = "HD,FHD,4K,UHD,HEVC,50FPS,60FPS,H265,H264",
    val debugEpgTimes: Boolean = false,
    val warnOnCellular: Boolean = true,
    val cellularMaxBitrateKbps: Int = 0,
) {
    val previewAllowed: Boolean get() = preview
}

val AccentSwatches: List<Long> = listOf(
    0xFFC9A36A, // brand gold = default accent, kept first so it is always reachable
    0xFF3D8BFD,
    0xFF6C5CE7,
    0xFFFF6B6B,
    0xFF00D2A0,
    0xFFFFB020,
    0xFFFF4D8D,
    0xFF29B6F6,
    0xFFE0E6F0,
)
