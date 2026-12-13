package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MiniAppHostRegistry
import com.example.data.RamProfileMode
import com.example.data.ResourceVaultAndDeltaBackupEngine
import com.example.data.StorageAuditReport
import com.example.data.VaultNoteSummary
import com.example.media.RamTelemetryState
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class ResourceHubTab(val label: String) {
    STORAGE("RAM & Speicher"),
    BACKUP("Delta-Backup"),
    VAULT("Privat-Tresor")
}

/**
 * Unified System Resource Profiler, Incremental Delta-Backup Hub & PIN-Locked Private Vault.
 * Strictly on-demand: scans workspace only when opened, holds zero persistent buffers.
 */
@Composable
fun ResourceVaultAndBackupDialog(
    workspaceRoot: File,
    ramTelemetry: RamTelemetryState,
    onOptimizeRamNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hostState by MiniAppHostRegistry.state.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(ResourceHubTab.STORAGE) }
    var auditReport by remember { mutableStateOf<StorageAuditReport?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var deltaBackups by remember { mutableStateOf<List<File>>(emptyList()) }

    // Vault state (never persists unlocked PIN to disk)
    var hasPin by remember { mutableStateOf(ResourceVaultAndDeltaBackupEngine.hasVaultPin(context)) }
    var unlockedPin by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var vaultNotes by remember { mutableStateOf<List<VaultNoteSummary>>(emptyList()) }
    var editingTitle by remember { mutableStateOf("") }
    var editingContent by remember { mutableStateOf("") }

    fun refreshAudit() {
        scope.launch {
            auditReport = withContext(Dispatchers.IO) {
                ResourceVaultAndDeltaBackupEngine.auditStorage(context, workspaceRoot)
            }
            deltaBackups = withContext(Dispatchers.IO) {
                ResourceVaultAndDeltaBackupEngine.listDeltaBackups(workspaceRoot)
            }
        }
    }

    LaunchedEffect(Unit) { refreshAudit() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0C1322),
        titleContentColor = Color.White,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Security, null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                Column {
                    Text("Ressourcen, Delta-Backup & Tresor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "RAM ${ramTelemetry.usedHeapMb}/${ramTelemetry.maxHeapMb} MB · Profil: ${hostState.ramProfile.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFF34D399)
                    )
                }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ResourceHubTab.entries.forEach { t ->
                        FilterChip(
                            selected = activeTab == t,
                            onClick = { activeTab = t },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f).testTag("res_tab_${t.name.lowercase()}")
                        )
                    }
                }

                statusBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF10251F),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF34D399),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                when (activeTab) {
                    ResourceHubTab.STORAGE -> {
                        Text("RAM-Profil (Steuert Cache-Größe aller Mini-Apps):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            RamProfileMode.entries.forEach { prof ->
                                FilterChip(
                                    selected = hostState.ramProfile == prof,
                                    onClick = {
                                        MiniAppHostRegistry.setRamProfile(prof)
                                        statusBanner = "RAM-Profil: ${prof.label} (${prof.summary})"
                                    },
                                    label = { Text(prof.label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val freed = withContext(Dispatchers.IO) {
                                            ResourceVaultAndDeltaBackupEngine.cleanCachesAndFreeRam(context)
                                        }
                                        onOptimizeRamNow()
                                        statusBanner = "Bereinigt: ${ResourceVaultAndDeltaBackupEngine.formatBytes(freed)} Cache + RAM-Trim"
                                        refreshAudit()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("res_clean_cache_btn")
                            ) {
                                Icon(Icons.Filled.CleaningServices, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(5.dp))
                                Text("Cache & RAM leeren", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        val rep = auditReport
                        if (rep != null) {
                            Text(
                                text = "Speicher pro Mini-App · Workspace: ${ResourceVaultAndDeltaBackupEngine.formatBytes(rep.totalWorkspaceBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            val maxBytes = rep.buckets.maxOfOrNull { it.bytes }?.coerceAtLeast(1L) ?: 1L
                            rep.buckets.forEach { b ->
                                val ratio = (b.bytes.toFloat() / maxBytes.toFloat()).coerceIn(0.03f, 1f)
                                val accent = Color(b.accentHex)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${b.label}${if (b.fileCount > 0) " (${b.fileCount})" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFE2E8F0)
                                        )
                                        Text(
                                            text = ResourceVaultAndDeltaBackupEngine.formatBytes(b.bytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(accent)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ResourceHubTab.BACKUP -> {
                        Text(
                            text = "Inkrementelles Turbo-Delta-Backup",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8)
                        )
                        Text(
                            text = "Sichert nur neue oder seit dem letzten Lauf geänderte Projekte, Notizen, CAD-Teile & Exporte (16 KB Stream-Puffer, extrem klein & schnell).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8)
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    statusBanner = "Prüfe Änderungen & erstelle Delta-ZIP…"
                                    val res = withContext(Dispatchers.IO) {
                                        ResourceVaultAndDeltaBackupEngine.runIncrementalDeltaBackup(workspaceRoot)
                                    }
                                    statusBanner = res.message
                                    refreshAudit()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("res_run_delta_backup_btn")
                        ) {
                            Icon(Icons.Filled.Backup, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Delta-Backup jetzt starten", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }

                        if (deltaBackups.isNotEmpty()) {
                            Text("Gespeicherte Backups (${deltaBackups.size}):", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
                            deltaBackups.take(8).forEach { zf ->
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = Color(0xFF131D31),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = zf.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = ResourceVaultAndDeltaBackupEngine.formatBytes(zf.length()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF38BDF8)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ResourceHubTab.VAULT -> {
                        if (unlockedPin == null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Lock, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (hasPin) "Privat-Tresor entsperren" else "Tresor-PIN festlegen (mind. 4 Ziffern)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF59E0B)
                                )
                            }
                            Text(
                                text = "Private Notizen werden verschlüsselt im versteckten .nomedia-Tresor gespeichert und erscheinen in keiner Galerie.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text(if (hasPin) "Tresor-PIN eingeben" else "Neue PIN (4–8 Ziffern)") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("vault_pin_input")
                            )
                            Button(
                                onClick = {
                                    if (!hasPin) {
                                        if (ResourceVaultAndDeltaBackupEngine.setVaultPin(context, pinInput)) {
                                            hasPin = true
                                            unlockedPin = pinInput
                                            pinInput = ""
                                            vaultNotes = ResourceVaultAndDeltaBackupEngine.listVaultNotes(workspaceRoot)
                                            statusBanner = "Privat-Tresor eingerichtet & entsperrt"
                                        } else {
                                            statusBanner = "Bitte mindestens 4 Ziffern eingeben"
                                        }
                                    } else {
                                        if (ResourceVaultAndDeltaBackupEngine.verifyVaultPin(context, pinInput)) {
                                            unlockedPin = pinInput
                                            pinInput = ""
                                            vaultNotes = ResourceVaultAndDeltaBackupEngine.listVaultNotes(workspaceRoot)
                                            statusBanner = "Privat-Tresor entsperrt"
                                        } else {
                                            statusBanner = "PIN falsch — bitte erneut prüfen"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("vault_unlock_btn")
                            ) {
                                Text(if (hasPin) "Tresor entsperren" else "PIN speichern & öffnen", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Filled.LockOpen, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                    Text("Tresor entsperrt (${vaultNotes.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                                }
                                OutlinedButton(
                                    onClick = {
                                        unlockedPin = null
                                        editingTitle = ""
                                        editingContent = ""
                                        statusBanner = "Tresor gesperrt"
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp).testTag("vault_lock_btn")
                                ) { Text("Sperren", style = MaterialTheme.typography.labelSmall) }
                            }

                            OutlinedTextField(
                                value = editingTitle,
                                onValueChange = { editingTitle = it },
                                label = { Text("Titel der Tresor-Notiz", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("vault_note_title")
                            )
                            OutlinedTextField(
                                value = editingContent,
                                onValueChange = { editingContent = it },
                                label = { Text("Geheimer Inhalt (verschlüsselt gespeichert)", style = MaterialTheme.typography.labelSmall) },
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth().testTag("vault_note_body")
                            )
                            Button(
                                onClick = {
                                    val pin = unlockedPin ?: return@Button
                                    if (editingTitle.isNotBlank() || editingContent.isNotBlank()) {
                                        ResourceVaultAndDeltaBackupEngine.saveVaultNote(
                                            workspaceRoot = workspaceRoot,
                                            pin = pin,
                                            title = editingTitle.ifBlank { "Geheime Notiz" },
                                            content = editingContent
                                        )
                                        vaultNotes = ResourceVaultAndDeltaBackupEngine.listVaultNotes(workspaceRoot)
                                        statusBanner = "Verschlüsselt im Tresor gespeichert"
                                        editingTitle = ""
                                        editingContent = ""
                                        refreshAudit()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("vault_save_note_btn")
                            ) {
                                Text("Verschlüsselt speichern", fontWeight = FontWeight.Bold)
                            }

                            vaultNotes.forEach { n ->
                                Surface(
                                    onClick = {
                                        val pin = unlockedPin ?: return@Surface
                                        editingTitle = n.title
                                        editingContent = ResourceVaultAndDeltaBackupEngine.readVaultNote(n.file, pin)
                                        Toast.makeText(context, "Notiz geladen", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF131D31),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(n.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                            Text("${ResourceVaultAndDeltaBackupEngine.formatBytes(n.sizeBytes)} · verschlüsselt", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                                        }
                                        IconButton(
                                            onClick = {
                                                ResourceVaultAndDeltaBackupEngine.deleteVaultNote(n.file)
                                                vaultNotes = ResourceVaultAndDeltaBackupEngine.listVaultNotes(workspaceRoot)
                                                refreshAudit()
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Löschen", tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Schließen", color = Color(0xFF38BDF8)) }
        }
    )
}
