package com.nova.iptv.ui.support

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.core.util.isTvDevice
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.data.network.mobilesetup.QrCodeGenerator
import com.nova.iptv.data.support.SupportLinks
import com.nova.iptv.data.support.TipEvent
import com.nova.iptv.data.support.TipJar
import com.nova.iptv.data.support.TipJarState
import com.nova.iptv.data.support.TipOption
import com.nova.iptv.data.support.TipProducts
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SupportViewModel @Inject constructor(
    val settings: SettingsRepository,
    val tipJar: TipJar,
) : ViewModel() {
    val tips: StateFlow<TipJarState> = tipJar.state
    private val _lastEvent = MutableStateFlow<TipEvent?>(null)
    val lastEvent: StateFlow<TipEvent?> = _lastEvent.asStateFlow()

    init {
        if (tipJar.supported) {
            tipJar.connect()
            viewModelScope.launch { tipJar.events.collect { _lastEvent.value = it } }
        }
    }

    fun retry() = tipJar.connect()

    fun tip(activity: Activity, productId: String) {
        _lastEvent.value = null
        tipJar.tip(activity, productId)
    }
}

@Composable
fun SupportRoute(
    onBack: () -> Unit,
    vm: SupportViewModel = hiltViewModel(),
) {
    val settings by vm.settings.settings.collectAsStateWithLifecycle()
    val tips by vm.tips.collectAsStateWithLifecycle()
    val lastEvent by vm.lastEvent.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    SupportScreen(
        clock24h = settings.clock24h,
        isTv = isTv,
        playBuild = vm.tipJar.supported,
        tips = tips,
        lastEvent = lastEvent,
        onTip = { id -> context.findActivity()?.let { vm.tip(it, id) } },
        onRetry = vm::retry,
        onRate = { openPlayListing(context) },
        onOpenLink = { url -> openLink(context, url) },
        onBack = onBack,
    )
}

@Composable
fun SupportScreen(
    clock24h: Boolean,
    isTv: Boolean,
    playBuild: Boolean,
    tips: TipJarState,
    lastEvent: TipEvent?,
    onTip: (String) -> Unit,
    onRetry: () -> Unit,
    onRate: () -> Unit,
    onOpenLink: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = LocalNovaPalette.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState()),
    ) {
        if (isTv) {
            NovaTopBar(clock24h = clock24h, headline = stringResource(R.string.support_title))
        } else {
            // Phones get a normal app bar under the status bar instead of the TV clock bar.
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.support_back), tint = colors.onBackground)
                }
                Text(stringResource(R.string.support_title), color = colors.onBackground, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        GlassPanel(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 36.dp else 12.dp, vertical = 14.dp),
        ) {
            Column(Modifier.padding(horizontal = if (isTv) 28.dp else 16.dp, vertical = 20.dp)) {
                Text(stringResource(R.string.support_intro), color = colors.onBackground, fontSize = 15.sp)
                Spacer(Modifier.height(18.dp))

                if (playBuild) {
                    SectionTitle(stringResource(R.string.support_tips_heading))
                    when (tips) {
                        TipJarState.Loading -> Muted(stringResource(R.string.support_tips_loading))
                        TipJarState.Unavailable -> {
                            Muted(stringResource(R.string.support_tips_unavailable))
                            Spacer(Modifier.height(10.dp))
                            SupportButton(
                    isTv,
                                stringResource(R.string.support_retry),
                                onRetry,
                                Modifier.focusRequester(firstFocus),
                            )
                        }
                        is TipJarState.Ready -> TipButtons(tips.options, isTv, firstFocus, onTip)
                    }
                    lastEvent?.let { event ->
                        Spacer(Modifier.height(10.dp))
                        val text = when (event) {
                            TipEvent.THANKS -> stringResource(R.string.support_thanks)
                            TipEvent.PENDING -> stringResource(R.string.support_pending)
                            TipEvent.FAILED -> stringResource(R.string.support_failed)
                        }
                        Text(text, color = colors.accentText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(18.dp))
                    SupportButton(
                    isTv,
                        stringResource(R.string.support_rate),
                        onRate,
                        if (tips is TipJarState.Loading) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                } else {
                    SectionTitle(stringResource(R.string.support_links_heading))
                    val links = listOf(
                        SupportLink(stringResource(R.string.support_kofi), stringResource(R.string.support_kofi_sub), SupportLinks.KO_FI),
                        SupportLink(stringResource(R.string.support_sponsors), stringResource(R.string.support_sponsors_sub), SupportLinks.GITHUB_SPONSORS),
                        SupportLink(stringResource(R.string.support_star), stringResource(R.string.support_star_sub), SupportLinks.GITHUB_REPO),
                    )
                    if (isTv) {
                        // A TV has no practical browser: show each link as a QR code for the phone.
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            links.forEach { QrTile(it) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Muted(stringResource(R.string.support_scan_hint))
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            links.forEachIndexed { index, link ->
                                SupportButton(
                    isTv,
                                    link.title,
                                    { onOpenLink(link.url) },
                                    (if (index == 0) Modifier.focusRequester(firstFocus) else Modifier).fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                if (isTv) {
                    Spacer(Modifier.height(18.dp))
                    SupportButton(
                    isTv,
                        stringResource(R.string.support_back),
                        onBack,
                        if (!playBuild) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun TipButtons(
    options: List<TipOption>,
    isTv: Boolean,
    firstFocus: FocusRequester,
    onTip: (String) -> Unit,
) {
    val buttons: @Composable (Modifier) -> Unit = { base ->
        options.forEachIndexed { index, option ->
            val label = when (option.productId) {
                TipProducts.SMALL -> stringResource(R.string.support_tip_small)
                TipProducts.MEDIUM -> stringResource(R.string.support_tip_medium)
                else -> stringResource(R.string.support_tip_large)
            }
            SupportButton(
                    isTv,
                stringResource(R.string.support_tip_button, label, option.formattedPrice),
                { onTip(option.productId) },
                if (index == 0) base.focusRequester(firstFocus) else base,
            )
        }
    }
    if (isTv) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { buttons(Modifier) }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.fillMaxWidth()) }
    }
}

/** TV: the D-pad [FocusButton]. Phone: a standard filled button, full width where the caller asks. */
@Composable
private fun SupportButton(isTv: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (isTv) {
        FocusButton(label, onClick, modifier)
    } else {
        androidx.compose.material3.Button(onClick = onClick, modifier = modifier) { Text(label) }
    }
}

private data class SupportLink(val title: String, val subtitle: String, val url: String)

@Composable
private fun QrTile(link: SupportLink) {
    val colors = LocalNovaPalette.current
    val qr = remember(link.url) {
        QrCodeGenerator.generateQrBitmap(link.url, size = 400, darkColor = Color.Black, lightColor = Color.White)
    }
    Column(Modifier.width(190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (qr != null) {
            Image(
                bitmap = qr,
                contentDescription = link.title,
                modifier = Modifier
                    .size(150.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .padding(6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(link.title, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(link.subtitle, color = colors.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        Text(link.url.removePrefix("https://"), color = colors.muted, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = LocalNovaPalette.current.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun Muted(text: String) {
    Text(text, color = LocalNovaPalette.current.muted, fontSize = 14.sp)
}

/** Opens Vesper's Google Play page (the Play Store app, or the web page as a fallback). */
fun openPlayListing(context: Context) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse(SupportLinks.PLAY_LISTING_MARKET))
        .setPackage("com.android.vending")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(market) }.isSuccess) return
    openLink(context, SupportLinks.PLAY_LISTING_WEB)
}

fun openLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(intent) }.isFailure) {
        Toast.makeText(context, context.getString(R.string.support_link_failed, url), Toast.LENGTH_LONG).show()
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
