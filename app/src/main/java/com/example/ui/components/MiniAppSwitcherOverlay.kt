package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MiniAppHostRegistry
import com.example.data.MiniAppId
import com.example.data.RamProfileMode
import com.example.media.RamTelemetryState
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Collapsible Mini-App Edge Taskbar — stays ultra-compact (1 sleek pill) until tapped,
 * then expands horizontally to switch between open Mini-Apps, open the Universal Drop Bridge,
 * or open the full Mini-App Host / Window Manager!
 */
@Composable
fun MiniAppCollapsibleTaskbar(
    dropItemCount: Int,
    onSwitchToMiniApp: (MiniAppId) -> Unit,
    onOpenSwitcher: () -> Unit,
    onOpenDropBridge: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hostState by MiniAppHostRegistry.state.collectAsStateWithLifecycle()
    if (!hostState.taskbarEnabled) return

    Surface(
        shape = RoundedCornerShape(99.dp),
        color = Color(0xFF0C1425).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact toggle pill showing open Mini-App count
            Surface(
                onClick = { MiniAppHostRegistry.setTaskbarExpanded(!hostState.taskbarExpanded) },
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF16243D),
                modifier = Modifier.testTag("miniapp_taskbar_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.ViewCarousel,
                        contentDescription = "Mini-App Taskleiste",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${hostState.openApps.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            AnimatedVisibility(
                visible = hostState.taskbarExpanded,
                enter = expandHorizontally(),
                exit = shrinkHorizontally()
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    hostState.openApps.forEach { app ->
                        val isActive = app == hostState.activeApp
                        val accent = Color(app.accentHex)
                        Surface(
                            onClick = {
                                onSwitchToMiniApp(app)
                                MiniAppHostRegistry.setTaskbarExpanded(false)
                            },
                            shape = RoundedCornerShape(99.dp),
                            color = if (isActive) accent.copy(alpha = 0.24f) else Color(0xFF131E33),
                            border = BorderStroke(1.dp, if (isActive) accent else Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.testTag("miniapp_bar_${app.routeKey.lowercase()}")
                        ) {
                            Text(
                                text = app.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) accent else Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 1-tap Universal Drop Bridge button
                    Surface(
                        onClick = {
                            MiniAppHostRegistry.setTaskbarExpanded(false)
                            onOpenDropBridge()
                        },
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF1C1633),
                        border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("miniapp_bar_drop_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, null, tint = Color(0xFFC084FC), modifier = Modifier.size(13.dp))
                            Text(
                                text = if (dropItemCount > 0) "Ablage ($dropItemCount)" else "Ablage",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFC084FC)
                            )
                        }
                    }

                    // 1-tap full Switcher / Window / Shortcut manager
                    Surface(
                        onClick = {
                            MiniAppHostRegistry.setTaskbarExpanded(false)
                            onOpenSwitcher()
                        },
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF112622),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("miniapp_bar_all_btn")
                    ) {
                        Text(
                            text = "+ Fenster",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF34D399),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full Multitool-Host Taskbar, Separate-Window & Homescreen-Shortcut Manager Modal.
 * Includes quick jumps to Universal Drop Bridge, Cross-Link Project Graph, and Resource/Vault Manager.
 */
@Composable
fun MiniAppSwitcherDialog(
    ramTelemetry: RamTelemetryState,
    onSwitchToMiniApp: (MiniAppId) -> Unit,
    onCloseMiniApp: (MiniAppId) -> Unit,
    onOptimizeRamNow: () -> Unit,
    onOpenDropBridge: () -> Unit = {},
    onOpenCrossLinks: () -> Unit = {},
    onOpenResourceAndVault: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hostState by MiniAppHostRegistry.state.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C1322),
        titleContentColor = Color.White,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF38BDF8).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.ViewCarousel,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = "Mini-App Manager & Fenster",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Apps blitzschnell wechseln, als eigenes Android-Fenster öffnen oder direkt auf den Startbildschirm legen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA8B5CC)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Quick-Jump Host Super-Tools Row (Drop Bridge, Cross-Links, Resources & Vault)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HostQuickToolChip(
                        label = "Drop-Ablage",
                        icon = Icons.Filled.ContentPaste,
                        accent = Color(0xFFC084FC),
                        tag = "host_open_drop_bridge",
                        modifier = Modifier.weight(1f),
                        onClick = { onDismiss(); onOpenDropBridge() }
                    )
                    HostQuickToolChip(
                        label = "Verlinkung",
                        icon = Icons.Filled.Link,
                        accent = Color(0xFF38BDF8),
                        tag = "host_open_cross_links",
                        modifier = Modifier.weight(1f),
                        onClick = { onDismiss(); onOpenCrossLinks() }
                    )
                    HostQuickToolChip(
                        label = "RAM & Tresor",
                        icon = Icons.Filled.Security,
                        accent = Color(0xFF34D399),
                        tag = "host_open_resource_vault",
                        modifier = Modifier.weight(1f),
                        onClick = { onDismiss(); onOpenResourceAndVault() }
                    )
                }

                // Live RAM Profile & Taskbar Switch
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF111C31),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Memory, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                Text(
                                    text = "RAM: ${ramTelemetry.usedHeapMb}/${ramTelemetry.maxHeapMb} MB · ${hostState.ramProfile.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF34D399)
                                )
                            }
                            OutlinedButton(
                                onClick = onOptimizeRamNow,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp).testTag("miniapp_ram_trim_btn")
                            ) {
                                Text("RAM frei", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RamProfileMode.entries.forEach { prof ->
                                FilterChip(
                                    selected = hostState.ramProfile == prof,
                                    onClick = { MiniAppHostRegistry.setRamProfile(prof) },
                                    label = { Text(prof.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Einklappbare Mini-App-Taskleiste anzeigen",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1)
                            )
                            Switch(
                                checked = hostState.taskbarEnabled,
                                onCheckedChange = { MiniAppHostRegistry.setTaskbarEnabled(it) },
                                modifier = Modifier.testTag("miniapp_taskbar_enable_switch")
                            )
                        }
                    }
                }

                // 1) Open Mini-Apps (Tabs + Detached Android Windows + Auto-Freeze status)
                Text(
                    text = "Geöffnete Mini-Apps (${hostState.openApps.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF38BDF8)
                )
                hostState.openApps.forEach { app ->
                    val isActive = app == hostState.activeApp
                    val isDetached = app in hostState.detachedWindows
                    val accent = Color(app.accentHex)
                    Surface(
                        onClick = {
                            onSwitchToMiniApp(app)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) accent.copy(alpha = 0.16f) else Color(0xFF131D31),
                        border = BorderStroke(
                            width = if (isActive) 1.4.dp else 1.dp,
                            color = if (isActive) accent else Color.White.copy(alpha = 0.10f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("miniapp_open_${app.routeKey.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = app.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val badge = when {
                                        isDetached -> "Fenster"
                                        isActive -> "Aktiv"
                                        else -> "Bereit"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isActive || isDetached) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f)
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive || isDetached) accent else Color(0xFF94A3B8),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = app.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // Pin to Homescreen as standalone Mini-App icon!
                            IconButton(
                                onClick = {
                                    val ok = MiniAppHostRegistry.pinMiniAppToHomeScreen(context, app)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Homescreen-Icon für „${app.shortLabel}“ angefordert" else "Launcher unterstützt keine Homescreen-Icons",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("miniapp_pin_home_${app.routeKey.lowercase()}")
                            ) {
                                Icon(
                                    Icons.Filled.AddToHomeScreen,
                                    contentDescription = "${app.title} auf Homescreen legen",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            // Pop-out into separate Android Recents / Split-Screen window!
                            IconButton(
                                onClick = {
                                    MiniAppHostRegistry.launchInSeparateAndroidWindow(context, app)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("miniapp_popout_${app.routeKey.lowercase()}")
                            ) {
                                Icon(
                                    Icons.Filled.OpenInNew,
                                    contentDescription = "${app.title} in eigenem Android-Fenster öffnen",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            if (hostState.openApps.size > 1) {
                                IconButton(
                                    onClick = { onCloseMiniApp(app) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("miniapp_close_${app.routeKey.lowercase()}")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "${app.title} schließen & RAM freigeben",
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2) Launch additional Mini-Apps (in Host, as Android Window, or Pin to Homescreen!)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Alle Mini-Apps · Starten · Fenster · Homescreen-Icon",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF59E0B)
                )
                val otherApps = MiniAppId.entries.filter { it !in hostState.openApps }
                otherApps.forEach { app ->
                    val accent = Color(app.accentHex)
                    Surface(
                        onClick = {
                            onSwitchToMiniApp(app)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF10192B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("miniapp_launch_${app.routeKey.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val ok = MiniAppHostRegistry.pinMiniAppToHomeScreen(context, app)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Homescreen-Icon für „${app.shortLabel}“ angefordert" else "Launcher unterstützt keine Homescreen-Icons",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Filled.AddToHomeScreen, contentDescription = "Homescreen-Icon", tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
                            }
                            Surface(
                                onClick = {
                                    MiniAppHostRegistry.launchInSeparateAndroidWindow(context, app)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("miniapp_newwin_${app.routeKey.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Filled.OpenInNew, null, tint = accent, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "Fenster",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen", color = Color(0xFF38BDF8))
            }
        }
    )
}

@Composable
private fun HostQuickToolChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
