package com.nova.iptv.ui.subscription

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.data.billing.BillingGateway
import com.nova.iptv.data.billing.MonetizationConfig
import com.nova.iptv.data.local.SettingsRepository
import com.nova.iptv.domain.monetization.BillingActionResult
import com.nova.iptv.domain.monetization.BillingOffering
import com.nova.iptv.domain.monetization.BillingPlan
import com.nova.iptv.domain.monetization.EntitlementState
import com.nova.iptv.domain.monetization.grantsPremiumAt
import com.nova.iptv.domain.monetization.hasThirtyDayTrial
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.components.NovaTopBar
import com.nova.iptv.ui.theme.LocalNovaPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val settings: SettingsRepository,
    private val billing: BillingGateway,
    val config: MonetizationConfig,
) : ViewModel() {
    val entitlement: StateFlow<EntitlementState> = billing.entitlement
    val offering: StateFlow<BillingOffering?> = billing.offering

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    init {
        refresh()
    }

    fun refresh() = runAction { billing.refresh() }

    fun purchase(activity: Activity, packageId: String) = runAction {
        billing.purchase(activity, packageId)
    }

    fun restore() = runAction(successMessage = context.getString(R.string.subscription_restore_complete)) {
        billing.restoreFromUserAction()
    }

    fun manage(context: Context) = runAction {
        billing.openManageSubscriptions(context)
    }

    private fun runAction(
        successMessage: String = "",
        action: suspend () -> BillingActionResult,
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _message.value = ""
            _message.value = when (val result = action()) {
                BillingActionResult.Success -> successMessage
                BillingActionResult.Cancelled -> ""
                is BillingActionResult.Failure -> result.message
            }
            _busy.value = false
        }
    }
}

@Composable
fun SubscriptionRoute(
    onBack: () -> Unit,
    returnAfterPurchase: Boolean = false,
    vm: SubscriptionViewModel = hiltViewModel(),
) {
    val settings by vm.settings.settings.collectAsStateWithLifecycle()
    val entitlement by vm.entitlement.collectAsStateWithLifecycle()
    val offering by vm.offering.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(entitlement, returnAfterPurchase) {
        if (returnAfterPurchase && entitlement.grantsPremiumAt(System.currentTimeMillis())) onBack()
    }
    SubscriptionScreen(
        clock24h = settings.clock24h,
        entitlement = entitlement,
        offering = offering,
        busy = busy,
        message = message,
        configured = vm.config.revenueCatConfigured,
        onRefresh = vm::refresh,
        onPurchase = { packageId -> context.findActivity()?.let { vm.purchase(it, packageId) } },
        onRestore = vm::restore,
        onManage = { vm.manage(context) },
        onBack = onBack,
    )
}

@Composable
fun SubscriptionScreen(
    clock24h: Boolean,
    entitlement: EntitlementState,
    offering: BillingOffering?,
    busy: Boolean,
    message: String,
    configured: Boolean,
    onRefresh: () -> Unit,
    onPurchase: (String) -> Unit,
    onRestore: () -> Unit,
    onManage: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = LocalNovaPalette.current
    val plans = offering?.plans.orEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        NovaTopBar(clock24h = clock24h, headline = stringResource(R.string.subscription_title))
        GlassPanel(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 14.dp),
        ) {
            Column(Modifier.padding(horizontal = 28.dp, vertical = 20.dp)) {
                Text(
                    text = if (configured) entitlementLabel(entitlement) else stringResource(R.string.subscription_free),
                    color = colors.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.subscription_value),
                    color = colors.muted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(18.dp))

                if (!configured) {
                    Text(
                        stringResource(R.string.subscription_not_configured),
                        color = colors.muted,
                        fontSize = 14.sp,
                    )
                } else if (plans.isEmpty()) {
                    Text(
                        stringResource(if (busy) R.string.subscription_loading else R.string.subscription_no_plans),
                        color = colors.muted,
                        fontSize = 14.sp,
                    )
                    if (!busy) {
                        Spacer(Modifier.height(10.dp))
                        FocusButton(
                            label = stringResource(R.string.subscription_retry),
                            onClick = onRefresh,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        plans.take(2).forEach { plan ->
                            PlanChoice(
                                plan = plan,
                                busy = busy,
                                onPurchase = onPurchase,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.subscription_disclosure),
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                }

                if (message.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = colors.accent, fontSize = 13.sp)
                }

                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusButton(
                        label = stringResource(R.string.subscription_restore),
                        onClick = { if (!busy) onRestore() },
                    )
                    FocusButton(
                        label = stringResource(R.string.subscription_manage),
                        onClick = { if (!busy) onManage() },
                    )
                    FocusButton(label = stringResource(R.string.subscription_back), onClick = onBack)
                }
            }
        }
    }
}

@Composable
private fun PlanChoice(
    plan: BillingPlan,
    busy: Boolean,
    onPurchase: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasTrial = plan.hasThirtyDayTrial
    val period = when (plan.billingPeriodIso8601) {
        "P1Y" -> stringResource(R.string.subscription_per_year)
        "P1M" -> stringResource(R.string.subscription_per_month)
        else -> ""
    }
    val label = if (hasTrial) {
        stringResource(R.string.subscription_start_trial, plan.formattedPrice, period)
    } else {
        stringResource(R.string.subscription_choose_plan, plan.formattedPrice, period)
    }
    FocusButton(label = label, onClick = { if (!busy) onPurchase(plan.packageId) }, modifier = modifier)
}

@Composable
private fun entitlementLabel(state: EntitlementState): String = when (state) {
    EntitlementState.Checking -> stringResource(R.string.subscription_checking)
    EntitlementState.Free -> stringResource(R.string.subscription_free)
    is EntitlementState.Trial -> stringResource(R.string.subscription_trial_until, state.expiresAtEpochMillis.asDate())
    is EntitlementState.Active -> stringResource(R.string.subscription_active)
    is EntitlementState.GracePeriod -> stringResource(R.string.subscription_grace)
    is EntitlementState.OnHold -> stringResource(R.string.subscription_on_hold)
    is EntitlementState.Paused -> stringResource(R.string.subscription_paused)
    is EntitlementState.Expired -> stringResource(R.string.subscription_expired)
    is EntitlementState.OfflineTemporary -> stringResource(R.string.subscription_offline)
    is EntitlementState.BillingUnavailable -> stringResource(R.string.subscription_unavailable)
}

private fun Long.asDate(): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(this))

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
