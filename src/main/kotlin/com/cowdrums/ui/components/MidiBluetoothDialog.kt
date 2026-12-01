package com.cowdrums.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.SettingsBluetooth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cowdrums.i18n.AppStrings
import com.cowdrums.model.MidiControllerProfiles
import com.cowdrums.model.MidiDeviceEntry
import com.cowdrums.ui.theme.CowColors
import kotlinx.coroutines.flow.StateFlow

@Composable
fun MidiBluetoothDialog(
    devices: List<MidiDeviceEntry>,
    selectedProfileId: String,
    midiActivityFlow: StateFlow<String?>,
    onScanBluetooth: () -> Unit,
    onToggleDevice: (String) -> Unit,
    onApplyProfile: (String) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedBrand by remember { mutableStateOf("M-VAVE") }
    val brandProfiles = MidiControllerProfiles.forBrand(selectedBrand)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = CowColors.SurfacePanel,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CowColors.BorderSubtle, RoundedCornerShape(10.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = "MIDI & Bluetooth",
                        tint = CowColors.AccentOrange,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = AppStrings.btMidiTitle,
                        color = CowColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = CowColors.TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1.2f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CowColors.AccentOrange)
                            .clickable { onScanBluetooth() }
                            .padding(vertical = 8.dp, horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = "Scan", tint = CowColors.OnAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.scanBtMidi, color = CowColors.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(0.95f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CowColors.SurfaceCard)
                            .border(1.dp, CowColors.BorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { onOpenBluetoothSettings() }
                            .padding(vertical = 8.dp, horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.SettingsBluetooth, contentDescription = "OS Bluetooth", tint = CowColors.AccentOrange, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(AppStrings.osBluetooth, color = CowColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Controller Profiles by Brand (M-VAVE, Akai, Korg, CME, Yamaha, Roland, Generic)
                Text(
                    text = AppStrings.controllerProfilesHeader,
                    color = CowColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MidiControllerProfiles.BRANDS.forEach { brand ->
                        val active = brand == selectedBrand
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) CowColors.AccentOrange else CowColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (active) CowColors.AccentOrange else CowColors.BorderSubtle,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { selectedBrand = brand }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = brand,
                                color = if (active) CowColors.OnAccent else CowColors.TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    brandProfiles.forEach { profile ->
                        val isSelected = profile.id == selectedProfileId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) CowColors.AccentOrange.copy(alpha = 0.16f) else CowColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (isSelected) CowColors.AccentOrange else CowColors.BorderSubtle,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onApplyProfile(profile.id) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${profile.brand} ${profile.model}",
                                    color = CowColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (AppStrings.isEs) profile.hardwareSummaryEs else profile.hardwareSummaryEn,
                                    color = CowColors.AccentCyan,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (AppStrings.isEs) profile.pairingHintEs else profile.pairingHintEn,
                                    color = CowColors.TextMuted,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = AppStrings.applyProfile.uppercase(),
                                color = CowColors.AccentOrange,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Live MIDI activity bar
                MidiActivityMonitorBox(midiActivityFlow)

                HorizontalDivider(color = CowColors.BorderSubtle)

                if (devices.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(devices, key = { it.id }) { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (dev.connected) CowColors.AccentOrange.copy(alpha = 0.16f)
                                        else CowColors.SurfaceCard
                                    )
                                    .border(
                                        1.dp,
                                        if (dev.connected) CowColors.AccentOrange else CowColors.BorderSubtle,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onToggleDevice(dev.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (dev.isBluetooth) Icons.Default.Bluetooth else Icons.Default.Piano,
                                    contentDescription = null,
                                    tint = if (dev.connected) CowColors.AccentOrange else CowColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name,
                                        color = CowColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (dev.detail.isNotBlank()) {
                                        Text(
                                            text = dev.detail,
                                            color = CowColors.TextMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = if (dev.connected) AppStrings.connected else AppStrings.connect,
                                    color = if (dev.connected) CowColors.AccentOrange else CowColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MidiActivityMonitorBox(midiActivityFlow: StateFlow<String?>) {
    val lastMidiActivity by midiActivityFlow.collectAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(CowColors.SurfaceCard)
            .border(1.dp, CowColors.BorderSubtle, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = if (lastMidiActivity != null) "${AppStrings.lastMidiInput}: $lastMidiActivity"
            else AppStrings.hitPadToTest,
            color = if (lastMidiActivity != null) CowColors.AccentGreen else CowColors.TextMuted,
            fontSize = 11.5.sp
        )
    }
}
