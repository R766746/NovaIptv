package com.nova.iptv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nova.iptv.ui.components.TvTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.nova.iptv.R
import com.nova.iptv.domain.model.Channel
import com.nova.iptv.domain.model.VirtualGroup
import com.nova.iptv.ui.components.FocusButton
import com.nova.iptv.ui.components.GlassPanel
import com.nova.iptv.ui.theme.GlassPanelWidthContent
import com.nova.iptv.ui.theme.LocalNovaPalette

@Composable
fun ChannelVirtualGroupsDialog(
    channel: Channel,
    groups: List<VirtualGroup>,
    memberGroupIds: Set<String>,
    onToggle: (groupId: String, isMember: Boolean) -> Unit,
    onCreateGroup: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNovaPalette.current
    var creatingGroup by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.6f)), contentAlignment = Alignment.Center) {
            GlassPanel(Modifier.width(GlassPanelWidthContent)) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.virtual_groups_title),
                        color = colors.onBackground,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(channel.name, color = colors.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))

                    if (creatingGroup) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(colors.surface2, RoundedCornerShape(6.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvTextField(
                                value = newGroupName,
                                onValueChange = { newGroupName = it },
                                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                textStyle = TextStyle(color = colors.onBackground, fontSize = 15.sp),
                                singleLine = true,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            FocusButton(
                                stringResource(R.string.action_create),
                                {
                                    val name = newGroupName.trim()
                                    if (name.isNotBlank()) {
                                        onCreateGroup(name)
                                        newGroupName = ""
                                        creatingGroup = false
                                        runCatching { doneFocus.requestFocus() }
                                    }
                                },
                                Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FocusButton(
                                stringResource(R.string.action_cancel),
                                {
                                    creatingGroup = false
                                    runCatching { doneFocus.requestFocus() }
                                },
                                Modifier.weight(1f),
                            )
                        }
                    } else {
                        if (groups.isEmpty()) {
                            Text(
                                stringResource(R.string.virtual_group_empty),
                                color = colors.muted,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        } else {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                groups.forEachIndexed { index, group ->
                                    val inGroup = group.id in memberGroupIds
                                    FocusButton(
                                        "${if (inGroup) "✓ " else "○ "}${group.name}",
                                        { onToggle(group.id, !inGroup) },
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                            .then(if (index == 0) Modifier.focusRequester(focusRequester) else Modifier),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        FocusButton(
                            stringResource(R.string.virtual_group_create),
                            { creatingGroup = true },
                            Modifier.fillMaxWidth().then(if (groups.isEmpty()) Modifier.focusRequester(focusRequester) else Modifier),
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    FocusButton(stringResource(R.string.action_done), onDismiss, Modifier.fillMaxWidth().focusRequester(doneFocus))
                }
            }
        }
    }
}
