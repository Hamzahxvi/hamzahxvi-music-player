package com.hamzahxvi.musicplayer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamzahxvi.musicplayer.data.WifiSyncClient

@Composable
fun SyncScreen(
    viewModel: PlayerViewModel,
    ui: PlayerUiState,
) {
    DisposableEffect(Unit) {
        viewModel.startPcDiscovery()
        onDispose {
            viewModel.stopPcDiscovery()
        }
    }

    var ipText by remember { mutableStateOf(ui.lastWifiIp) }
    var pinText by remember { mutableStateOf(ui.lastWifiPin) }
    var selectedPort by remember { mutableStateOf(WifiSyncClient.DEFAULT_PORT) }
    var showAdvanced by remember { mutableStateOf(false) }

    // Auto-fill IP if a Windows PC is discovered and user hasn't typed one yet
    LaunchedEffect(ui.discoveredPcs) {
        val first = ui.discoveredPcs.firstOrNull()
        if (first != null && ipText.isBlank()) {
            ipText = first.ip
            selectedPort = first.port
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importSyncFileUri(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportSyncFileUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Frosted Wi-Fi Sync Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass(cornerRadius = 24.dp, fillColor = GlassColors.CardFill)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text(
                    text = "Easy Wi-Fi Sync with PC",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Simple 2-step guide
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassColors.FieldFill)
                    .border(1.dp, GlassColors.SubtleBorder, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "1. On your Windows PC, open Settings → Sync with another device.",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                Text(
                    text = "2. Tap your PC below, enter the 4-digit code, and tap Sync Now.",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                Text(
                    text = "Songs save permanently on your phone — plays 100% offline even when PC is off.",
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = 11.sp,
                )
            }

            // Auto-discovered Windows PCs
            if (ui.discoveredPcs.isNotEmpty()) {
                Text(
                    text = "FOUND ON YOUR WI-FI",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                for (pc in ui.discoveredPcs) {
                    val isSelected = ipText == pc.ip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale()
                            .frostedGlass(
                                cornerRadius = 16.dp,
                                fillColor = if (isSelected) GlassColors.ActivePillFill else GlassColors.FieldFill,
                                borderColor = if (isSelected) GlassColors.ActivePillBorder else GlassColors.SubtleBorder,
                            )
                            .clickable {
                                ipText = pc.ip
                                selectedPort = pc.port
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Computer,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pc.pcName,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${pc.trackCount} songs · ${pc.ip}",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 11.5.sp,
                            )
                        }
                        Text(
                            text = if (isSelected) "SELECTED" else "TAP",
                            color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.60f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .restingGlassCard(cornerRadius = 14.dp, fillColor = GlassColors.FieldFill)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Text(
                        text = "Scanning Wi-Fi for your Windows PC…",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Scan Again",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .pressScale()
                            .frostedPill(active = false)
                            .clickable { viewModel.startPcDiscovery(forceRescan = true) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                // Direct PC Address entry right here so users are never stuck if router blocks auto-discovery
                OutlinedTextField(
                    value = ipText,
                    onValueChange = { ipText = it },
                    label = { Text("PC Address (or wait for auto-find)", color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp) },
                    placeholder = { Text("e.g. 192.168.1.58", color = Color.White.copy(alpha = 0.36f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.36f),
                        unfocusedBorderColor = GlassColors.SubtleBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = GlassColors.FieldFill,
                        unfocusedContainerColor = GlassColors.FieldFill,
                        cursorColor = Color.White,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 4-Digit Code input
            OutlinedTextField(
                value = pinText,
                onValueChange = { if (it.length <= 6) pinText = it.filter { ch -> ch.isDigit() } },
                label = { Text("4-Digit Code from PC", color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp) },
                placeholder = { Text("e.g. 4829", color = Color.White.copy(alpha = 0.36f)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White.copy(alpha = 0.36f),
                    unfocusedBorderColor = GlassColors.SubtleBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = GlassColors.FieldFill,
                    unfocusedContainerColor = GlassColors.FieldFill,
                    cursorColor = Color.White,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Sync Progress
            if (ui.wifiSyncProgress.active) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val prog = if (ui.wifiSyncProgress.total > 0) {
                        (ui.wifiSyncProgress.completed.toFloat() / ui.wifiSyncProgress.total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { prog },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = AppColors.Teal400,
                        trackColor = AppColors.Slate800,
                    )
                    Text(
                        text = ui.wifiSyncProgress.message,
                        color = AppColors.Teal300,
                        fontSize = 12.sp,
                    )
                }
            }

            // Primary 1-Tap Sync Button
            Button(
                onClick = { viewModel.syncFromWindowsPc(ipText, selectedPort, pinText) },
                enabled = !ui.wifiSyncProgress.active && ipText.isNotBlank() && pinText.length >= 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF0A0B0E),
                ),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sync Now (PC → Phone)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            // Secondary: Send Phone Changes Back to PC
            OutlinedButton(
                onClick = { viewModel.pushChangesToWindowsPc(ipText, selectedPort, pinText) },
                enabled = !ui.wifiSyncProgress.active && ipText.isNotBlank() && pinText.length >= 4,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(17.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Send Phone Playlists & Favourites to PC", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }

            if (ui.syncMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (ui.syncIsError) AppColors.Rose400.copy(alpha = 0.15f) else AppColors.Teal500.copy(alpha = 0.15f))
                        .border(
                            1.dp,
                            if (ui.syncIsError) AppColors.Rose400.copy(alpha = 0.4f) else AppColors.Teal500.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp),
                        )
                        .padding(10.dp),
                ) {
                    Text(
                        text = ui.syncMessage,
                        color = if (ui.syncIsError) AppColors.Rose400 else AppColors.Teal300,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }

        // Quick Library Status & Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass(cornerRadius = 20.dp, fillColor = GlassColors.CardFill)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Phone Library",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${ui.tracks.size} songs · ${ui.playlists.size} playlists · ${ui.favourites.size} favourites",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                )
            }
            OutlinedButton(
                onClick = { viewModel.scanLibrary(triggerSystemScan = true) },
                enabled = !ui.isScanning,
                shape = CircleShape,
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (ui.isScanning) "Scanning..." else "Rescan", fontSize = 12.sp, color = Color.White)
            }
        }

        // Collapsible Advanced / Manual Options
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass(cornerRadius = 20.dp, fillColor = GlassColors.CardFill),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Manual PC IP or Backup File (Optional)",
                    color = AppColors.Slate400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = AppColors.Slate400,
                )
            }

            if (showAdvanced) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = ipText,
                        onValueChange = { ipText = it },
                        label = { Text("PC IP Address (if not auto-found)", color = AppColors.Slate400, fontSize = 12.sp) },
                        placeholder = { Text("e.g. 192.168.1.5", color = AppColors.Slate500) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Teal500,
                            unfocusedBorderColor = AppColors.Slate800,
                            focusedTextColor = AppColors.Slate100,
                            unfocusedTextColor = AppColors.Slate100,
                            focusedContainerColor = AppColors.Slate950,
                            unfocusedContainerColor = AppColors.Slate950,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Import JSON", fontSize = 12.sp, color = AppColors.Teal300)
                        }
                        OutlinedButton(
                            onClick = { exportLauncher.launch("hamzahxvi-sync.json") },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Export JSON", fontSize = 12.sp, color = AppColors.Slate200)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(168.dp))
    }
}
