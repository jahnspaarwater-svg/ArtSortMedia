package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.PaletteColorInfo
import com.example.ui.components.StudioAtmosphereBackdrop
import com.example.ui.components.StudioModuleTopBar
import com.example.ui.components.StudioSegmentedPillBar
import com.example.ui.components.StudioTabSpec
import com.example.data.QrColorEngine
import com.example.data.QrHistoryEntry
import com.example.media.RamTelemetryState
import com.example.media.SmartMediaBridge
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private enum class QrColorTab(val label: String) {
    QR_CODE("QR-Code"),
    QR_SCANNER("Scanner"),
    COLOR_PALETTE("Farbpalette")
}

private enum class QrTemplate(val label: String) {
    URL("Link / URL"),
    WLAN("WLAN-QR"),
    TEXT("Freitext"),
    VCARD("Visitenkarte")
}

private val QR_FG_SWATCHES = listOf(
    0xFF000000.toInt(),
    0xFF0F172A.toInt(),
    0xFF1D4ED8.toInt(),
    0xFF6D28D9.toInt(),
    0xFF047857.toInt(),
    0xFFB91C1C.toInt()
)

private val QR_BG_SWATCHES = listOf(
    0xFFFFFFFF.toInt(),
    0xFFF8FAFC.toInt(),
    0xFFFEF3C7.toInt(),
    0xFFE0F2FE.toInt(),
    0xFFECFDF5.toInt()
)

@Composable
fun QrColorStudioScreen(
    ramTelemetry: RamTelemetryState,
    qrHistory: List<QrHistoryEntry> = emptyList(),
    onExportQrPng: (label: String, payload: String, fgArgb: Int, bgArgb: Int) -> Unit,
    onExportQrCardPng: (title: String, subtitle: String, payload: String, fgArgb: Int, bgArgb: Int) -> Unit = { _, _, _, _, _ -> },
    onExportQr3DReliefStl: (label: String, payload: String, plateSizeMm: Float, reliefMm: Float, addKeychain: Boolean) -> Unit = { _, _, _, _, _ -> },
    onSendQrToWebCanvas: (label: String, payload: String, fgArgb: Int, bgArgb: Int) -> Unit,
    onApplyAppAccentColor: (Long) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(QrColorTab.QR_CODE) }

    // QR-Code Studio State
    var qrTemplate by remember { mutableStateOf(QrTemplate.URL) }
    var qrUrlText by remember { mutableStateOf("https://swipedeck.local") }
    var qrFreeText by remember { mutableStateOf("Hallo von SwipeDeck Studio!") }
    var wifiSsid by remember { mutableStateOf("MeinWLAN") }
    var wifiPassword by remember { mutableStateOf("Passwort123") }
    var vcardName by remember { mutableStateOf("Max Mustermann") }
    var vcardPhone by remember { mutableStateOf("+49 170 1234567") }
    var cardTitle by remember { mutableStateOf("Gäste-WLAN / Scan me") }
    var cardSubtitle by remember { mutableStateOf("Kamera öffnen & QR-Code scannen") }
    var qrFgArgb by remember { mutableIntStateOf(0xFF0F172A.toInt()) }
    var qrBgArgb by remember { mutableIntStateOf(0xFFFFFFFF.toInt()) }

    val qrPayload = remember(qrTemplate, qrUrlText, qrFreeText, wifiSsid, wifiPassword, vcardName, vcardPhone) {
        when (qrTemplate) {
            QrTemplate.URL -> qrUrlText.ifBlank { "https://example.com" }
            QrTemplate.WLAN -> "WIFI:T:WPA;S:${wifiSsid};P:${wifiPassword};;"
            QrTemplate.TEXT -> qrFreeText.ifBlank { "SwipeDeck" }
            QrTemplate.VCARD -> "BEGIN:VCARD\nFN:${vcardName}\nTEL:${vcardPhone}\nEND:VCARD"
        }
    }
    val qrMatrix = remember(qrPayload) {
        QrColorEngine.generateQrMatrix(qrPayload)
    }

    // Color Palette & Contrast Studio State
    var extractedPalette by remember {
        mutableStateOf(
            listOf(
                QrColorEngine.toColorInfo(0xFF38BDF8.toInt()),
                QrColorEngine.toColorInfo(0xFF8B5CF6.toInt()),
                QrColorEngine.toColorInfo(0xFF34D399.toInt()),
                QrColorEngine.toColorInfo(0xFFFBBF24.toInt()),
                QrColorEngine.toColorInfo(0xFFF472B6.toInt()),
                QrColorEngine.toColorInfo(0xFF0F172A.toInt())
            )
        )
    }
    var hueDeg by remember { mutableFloatStateOf(202f) }
    var satFrac by remember { mutableFloatStateOf(0.91f) }
    var lightFrac by remember { mutableFloatStateOf(0.58f) }
    var contrastBgArgb by remember { mutableIntStateOf(0xFF0F172A.toInt()) }

    val activeMixerArgb = remember(hueDeg, satFrac, lightFrac) {
        QrColorEngine.hslToArgb(hueDeg, satFrac, lightFrac)
    }
    val activeMixerInfo = remember(activeMixerArgb) {
        QrColorEngine.toColorInfo(activeMixerArgb)
    }
    val contrastVal = remember(activeMixerArgb, contrastBgArgb) {
        QrColorEngine.contrastRatio(activeMixerArgb, contrastBgArgb)
    }

    // Smart Auto-Sync: automatically publish active & extracted palette colors to CAD & Infinity Canvas!
    LaunchedEffect(extractedPalette, activeMixerArgb) {
        val hexes = buildList {
            add(activeMixerArgb.toLong() and 0xFFFFFFFFL)
            extractedPalette.forEach { add(it.argb.toLong() and 0xFFFFFFFFL) }
        }
        SmartMediaBridge.publishPalette(hexes)
    }

    val photoPalettePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
                if (bmp != null) {
                    val palette = QrColorEngine.extractPaletteFromBitmap(bmp, 6)
                    bmp.recycle()
                    withContext(Dispatchers.Main) {
                        if (palette.isNotEmpty()) {
                            extractedPalette = palette
                            val hsl = QrColorEngine.rgbToHsl(
                                AndroidColor.red(palette.first().argb),
                                AndroidColor.green(palette.first().argb),
                                AndroidColor.blue(palette.first().argb)
                            )
                            hueDeg = hsl[0]
                            satFrac = hsl[1]
                            lightFrac = hsl[2]
                            onShowMessage("${palette.size} Farben aus Foto extrahiert")
                        }
                    }
                }
            }
        }
    }

    // Offline CameraX & Gallery QR-Scanner State
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var scannedQrResult by remember { mutableStateOf<String?>(null) }
    var scannerActive by remember { mutableStateOf(true) }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) onShowMessage("Kamera-Berechtigung für Live-Scanner erforderlich.")
    }

    val qrPhotoScanPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
                val decoded = bmp?.let {
                    val r = QrColorEngine.decodeQrFromBitmap(it)
                    it.recycle()
                    r
                }
                withContext(Dispatchers.Main) {
                    if (decoded != null) {
                        scannedQrResult = decoded
                        onShowMessage("QR aus Foto erkannt!")
                    } else {
                        onShowMessage("Kein QR-/Barcode im Foto gefunden.")
                    }
                }
            }
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("SwipeDeck", text))
        onShowMessage("Kopiert: ${text.take(40)}")
    }

    val qrAccent = Color(0xFF06B6D4)

    StudioAtmosphereBackdrop(accentColor = qrAccent) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Color.Transparent,
        topBar = {
            StudioModuleTopBar(
                title = "QR & Farben-Studio",
                subtitle = "QR-Codes, Live-Scanner & WCAG-Farbpaletten",
                icon = Icons.Filled.QrCode2,
                accentColor = qrAccent,
                onBack = onClose,
                backTestTag = "qr_color_back_btn",
                bottomContent = {
                    val tabs = remember {
                        listOf(
                            StudioTabSpec(
                                value = QrColorTab.QR_CODE,
                                label = QrColorTab.QR_CODE.label,
                                icon = Icons.Filled.QrCode2,
                                testTag = "qr_tab_code"
                            ),
                            StudioTabSpec(
                                value = QrColorTab.QR_SCANNER,
                                label = QrColorTab.QR_SCANNER.label,
                                icon = Icons.Filled.QrCodeScanner,
                                testTag = "qr_tab_scanner"
                            ),
                            StudioTabSpec(
                                value = QrColorTab.COLOR_PALETTE,
                                label = QrColorTab.COLOR_PALETTE.label,
                                icon = Icons.Filled.Palette,
                                testTag = "qr_tab_color"
                            )
                        )
                    }
                    StudioSegmentedPillBar(
                        tabs = tabs,
                        selected = activeTab,
                        accentColor = qrAccent,
                        onSelect = { tab ->
                            activeTab = tab
                            if (tab == QrColorTab.QR_SCANNER && !hasCameraPermission) {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeTab == QrColorTab.QR_CODE) {
                // Template Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QrTemplate.entries.forEach { tpl ->
                        FilterChip(
                            selected = qrTemplate == tpl,
                            onClick = { qrTemplate = tpl },
                            label = { Text(tpl.label) },
                            leadingIcon = if (tpl == QrTemplate.WLAN) {
                                { Icon(Icons.Filled.Wifi, null, modifier = Modifier.size(15.dp)) }
                            } else null,
                            modifier = Modifier.testTag("qr_tpl_${tpl.name.lowercase()}")
                        )
                    }
                }

                // Live Scannable QR Preview Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF111A2E),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(qrBgArgb))
                                .padding(12.dp)
                                .testTag("qr_live_preview")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize().aspectRatio(1f)) {
                                val cell = size.width / qrMatrix.size.toFloat()
                                val fg = Color(qrFgArgb)
                                for (r in 0 until qrMatrix.size) {
                                    for (c in 0 until qrMatrix.size) {
                                        if (qrMatrix.modules[r][c]) {
                                            drawRect(
                                                color = fg,
                                                topLeft = Offset(c * cell, r * cell),
                                                size = Size(cell + 0.5f, cell + 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Version ${qrMatrix.version} (${qrMatrix.size}×${qrMatrix.size}) · ${qrPayload.toByteArray().size} Bytes · Scanbereit",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF94A3B8)
                        )

                        // Export PNG, Printable Title-Card & Send to Web-Canvas
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    onExportQrPng("QR_${qrTemplate.name}", qrPayload, qrFgArgb, qrBgArgb)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).height(44.dp).testTag("qr_export_png_btn")
                            ) {
                                Icon(Icons.Filled.Save, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PNG", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = {
                                    onExportQrCardPng(cardTitle, cardSubtitle, qrPayload, qrFgArgb, qrBgArgb)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1.1f).height(44.dp).testTag("qr_export_card_btn")
                            ) {
                                Icon(Icons.Filled.Style, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Druck-Karte", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    onSendQrToWebCanvas("QR_${qrTemplate.name}", qrPayload, qrFgArgb, qrBgArgb)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(0.95f).height(44.dp).testTag("qr_send_webcanvas_btn")
                            ) {
                                Icon(Icons.Filled.Web, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Web", color = Color(0xFF38BDF8), style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        val shareDir = java.io.File(context.cacheDir, "shared_qr").apply { mkdirs() }
                                        val pngFile = java.io.File(shareDir, "QR_${qrTemplate.name}_${System.currentTimeMillis()}.png")
                                        val bmp = QrColorEngine.renderQrBitmap(qrMatrix, 768, qrFgArgb, qrBgArgb)
                                        runCatching {
                                            pngFile.outputStream().use { out ->
                                                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                                            }
                                        }
                                        bmp.recycle()
                                        withContext(Dispatchers.Main) {
                                            if (pngFile.exists()) {
                                                SmartMediaBridge.shareFile(context, pngFile, "QR-Code teilen")
                                            } else {
                                                onShowMessage("QR-Code konnte nicht geteilt werden.")
                                            }
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.7f)),
                                modifier = Modifier.height(44.dp).testTag("qr_share_png_btn")
                            ) {
                                Icon(Icons.Filled.Share, "Teilen", tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                            }
                        }

                        // Cross-Studio Bridge: QR -> 3D-Printable Binary STL Relief / Keychain
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onExportQr3DReliefStl("QR_${qrTemplate.name}_Anhanger", qrPayload, 52.0f, 0.80f, true)
                                },
                                border = BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.weight(1f).height(42.dp).testTag("qr_export_3d_keychain_btn")
                            ) {
                                Icon(Icons.Filled.ViewInAr, null, tint = Color(0xFF2DD4BF), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("3D-STL Anhänger (0,80mm)", color = Color(0xFF5EEAD4), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onExportQr3DReliefStl("QR_${qrTemplate.name}_Schild", qrPayload, 70.0f, 1.00f, false)
                                },
                                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.weight(0.85f).height(42.dp).testTag("qr_export_3d_plate_btn")
                            ) {
                                Text("3D-Platte 70mm", color = Color(0xFFFDE68A), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Template Input Form
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF111A2E),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (qrTemplate) {
                            QrTemplate.URL -> {
                                OutlinedTextField(
                                    value = qrUrlText,
                                    onValueChange = { qrUrlText = it.take(128) },
                                    label = { Text("Web-Link / URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("qr_url_input")
                                )
                            }
                            QrTemplate.WLAN -> {
                                OutlinedTextField(
                                    value = wifiSsid,
                                    onValueChange = { wifiSsid = it.take(48) },
                                    label = { Text("WLAN-Name (SSID)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = wifiPassword,
                                    onValueChange = { wifiPassword = it.take(64) },
                                    label = { Text("WLAN-Passwort (WPA/WPA2)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            QrTemplate.TEXT -> {
                                OutlinedTextField(
                                    value = qrFreeText,
                                    onValueChange = { qrFreeText = it.take(128) },
                                    label = { Text("Nachricht / Freitext (max. 128 Zeichen)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            QrTemplate.VCARD -> {
                                OutlinedTextField(
                                    value = vcardName,
                                    onValueChange = { vcardName = it.take(48) },
                                    label = { Text("Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = vcardPhone,
                                    onValueChange = { vcardPhone = it.take(32) },
                                    label = { Text("Telefonnummer") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // QR Colors
                        Text("QR-Farbe & Hintergrund", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            QR_FG_SWATCHES.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(if (qrFgArgb == argb) 30.dp else 24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (qrFgArgb == argb) 2.5.dp else 1.dp, Color.White, CircleShape)
                                        .clickable { qrFgArgb = argb }
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            QR_BG_SWATCHES.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(if (qrBgArgb == argb) 30.dp else 24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(argb))
                                        .border(if (qrBgArgb == argb) 2.5.dp else 1.dp, Color(0xFF38BDF8), RoundedCornerShape(6.dp))
                                        .clickable { qrBgArgb = argb }
                                )
                            }
                        }

                        // Printable Card Title & Subtitle
                        Text("Druck-Karten Text (für Export mit Rahmen)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                        OutlinedTextField(
                            value = cardTitle,
                            onValueChange = { cardTitle = it.take(32) },
                            label = { Text("Karten-Titel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = cardSubtitle,
                            onValueChange = { cardSubtitle = it.take(46) },
                            label = { Text("Untertitel / Hinweis") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Local QR History Strip
                if (qrHistory.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF111A2E),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "QR-Verlauf (${qrHistory.size} · Antippen zum Laden)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                qrHistory.forEach { entry ->
                                    FilterChip(
                                        selected = qrPayload == entry.payload,
                                        onClick = {
                                            qrTemplate = QrTemplate.TEXT
                                            qrFreeText = entry.payload
                                            cardTitle = entry.label
                                            qrFgArgb = entry.fgArgb
                                            qrBgArgb = entry.bgArgb
                                            onShowMessage("QR geladen: ${entry.label}")
                                        },
                                        label = { Text(entry.label.take(20), maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (activeTab == QrColorTab.QR_SCANNER) {
                // =============================================================
                // TAB 2: LIVE OFFLINE CAMERAX + ZXING QR / BARCODE SCANNER
                // =============================================================
                QrLiveScannerPanel(
                    hasCameraPermission = hasCameraPermission,
                    scannerActive = scannerActive,
                    scannedResult = scannedQrResult,
                    onRequestPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                    onToggleScanner = { scannerActive = !scannerActive },
                    onScanFromGallery = {
                        qrPhotoScanPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCodeDetected = { code ->
                        if (code != scannedQrResult) {
                            scannedQrResult = code
                            onShowMessage("QR erkannt!")
                        }
                    },
                    onCopy = { copyToClipboard(it) },
                    onOpenLink = { url ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        }.onFailure { onShowMessage("Link konnte nicht geöffnet werden.") }
                    },
                    onDesignAsCard = { payload ->
                        if (payload.startsWith("http://", ignoreCase = true) || payload.startsWith("https://", ignoreCase = true)) {
                            qrTemplate = QrTemplate.URL
                            qrUrlText = payload.take(128)
                        } else {
                            qrTemplate = QrTemplate.TEXT
                            qrFreeText = payload.take(128)
                        }
                        cardTitle = "Gescannter QR-Code"
                        cardSubtitle = payload.take(44)
                        activeTab = QrColorTab.QR_CODE
                        onShowMessage("In QR-Studio geladen!")
                    }
                )
            } else {
                // =============================================================
                // TAB 3: GALLERY PHOTO PALETTE EXTRACTOR + HSL MIXER + WCAG
                // =============================================================
                Button(
                    onClick = {
                        photoPalettePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("color_extract_photo_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, null)
                    Spacer(Modifier.width(8.dp))
                    Text("6 Farben aus Galerie-Foto extrahieren", fontWeight = FontWeight.Bold)
                }

                // Extracted 6-Color Palette Strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF111A2E),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Extrahierte Palette (Antippen)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            OutlinedButton(
                                onClick = {
                                    val css = buildString {
                                        appendLine(":root {")
                                        extractedPalette.forEachIndexed { idx, col ->
                                            appendLine("  --color-${idx + 1}: ${col.hex};")
                                        }
                                        append("}")
                                    }
                                    copyToClipboard(css)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp).testTag("color_copy_css_btn")
                            ) {
                                Icon(Icons.Filled.Code, null, modifier = Modifier.size(14.dp), tint = Color(0xFF38BDF8))
                                Spacer(Modifier.width(4.dp))
                                Text("CSS kopieren", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            extractedPalette.forEach { info ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val hsl = QrColorEngine.rgbToHsl(
                                                AndroidColor.red(info.argb),
                                                AndroidColor.green(info.argb),
                                                AndroidColor.blue(info.argb)
                                            )
                                            hueDeg = hsl[0]
                                            satFrac = hsl[1]
                                            lightFrac = hsl[2]
                                            copyToClipboard(info.hex)
                                        }
                                        .padding(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(info.argb))
                                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = info.hex,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Live HSL Color Mixer + Copy Codes
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF111A2E),
                    border = BorderStroke(1.dp, Color(activeMixerArgb).copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(activeMixerArgb))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeMixerInfo.hex,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${activeMixerInfo.rgbLabel} · ${activeMixerInfo.hslLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            IconButton(onClick = { copyToClipboard(activeMixerInfo.hex) }) {
                                Icon(Icons.Filled.ContentCopy, "HEX kopieren", tint = Color(0xFF38BDF8))
                            }
                        }

                        ColorSliderRow("Farbton (Hue)", "${hueDeg.roundToInt()}°", hueDeg, 0f..360f) { hueDeg = it }
                        ColorSliderRow("Sättigung (Sat)", "${(satFrac * 100).roundToInt()}%", satFrac, 0f..1f) { satFrac = it }
                        ColorSliderRow("Helligkeit (Light)", "${(lightFrac * 100).roundToInt()}%", lightFrac, 0f..1f) { lightFrac = it }

                        Button(
                            onClick = {
                                val accentLong = (activeMixerArgb.toLong() and 0x00FFFFFFL) or 0xFF000000L
                                onApplyAppAccentColor(accentLong)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(activeMixerArgb)),
                            modifier = Modifier.fillMaxWidth().height(42.dp).testTag("color_apply_app_accent_btn")
                        ) {
                            Icon(
                                Icons.Filled.Brush,
                                null,
                                tint = if (QrColorEngine.relativeLuminance(activeMixerArgb) > 0.45) Color.Black else Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Als SwipeDeck App-Akzentfarbe setzen (${activeMixerInfo.hex})",
                                color = if (QrColorEngine.relativeLuminance(activeMixerArgb) > 0.45) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                // Live WCAG 2.1 AA / AAA Contrast Checker
                val passAA = contrastVal >= 4.5
                val passAAA = contrastVal >= 7.0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(contrastBgArgb),
                    border = BorderStroke(1.dp, if (passAA) Color(0xFF34D399) else Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "WCAG Kontrast-Test: ${String.format(Locale.GERMANY, "%.2f", contrastVal)} : 1",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(activeMixerArgb)
                        )
                        Text(
                            text = "AA Normal (≥4,5): ${if (passAA) "BESTANDEN ✓" else "ZU NIEDRIG"} · AAA (≥7,0): ${if (passAAA) "BESTANDEN ✓" else "NEIN"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(activeMixerArgb)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { contrastBgArgb = 0xFF0F172A.toInt() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("Dunkel-BG", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { contrastBgArgb = 0xFFFFFFFF.toInt() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("Weiß-BG", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { contrastBgArgb = activeMixerArgb },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("Als BG setzen", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))
            Text(valueText, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = Color(0xFF38BDF8))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}

@Composable
private fun QrLiveScannerPanel(
    hasCameraPermission: Boolean,
    scannerActive: Boolean,
    scannedResult: String?,
    onRequestPermission: () -> Unit,
    onToggleScanner: () -> Unit,
    onScanFromGallery: () -> Unit,
    onCodeDetected: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onDesignAsCard: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF111A2E),
        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Offline QR- & Barcode-Scanner",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "100% lokal (CameraX + ZXing) · QR, EAN-13, Code-128",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                if (hasCameraPermission) {
                    OutlinedButton(
                        onClick = onToggleScanner,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (scannerActive) "Pause" else "Start", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (hasCameraPermission && scannerActive) {
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                DisposableEffect(Unit) {
                    onDispose {
                        runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
                        runCatching { analysisExecutor.shutdown() }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(2.dp, Color(0xFF34D399), RoundedCornerShape(16.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                runCatching {
                                    val provider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    var lastScanMs = 0L
                                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                        val now = System.currentTimeMillis()
                                        if (now - lastScanMs >= 260L) {
                                            lastScanMs = now
                                            runCatching {
                                                val plane = imageProxy.planes[0]
                                                val buffer = plane.buffer
                                                val yBytes = ByteArray(buffer.remaining())
                                                buffer.get(yBytes)
                                                val decoded = QrColorEngine.decodeQrFromLuminance(
                                                    yBytes = yBytes,
                                                    width = imageProxy.width,
                                                    height = imageProxy.height
                                                )
                                                if (decoded != null) {
                                                    ContextCompat.getMainExecutor(ctx).execute {
                                                        onCodeDetected(decoded)
                                                    }
                                                }
                                            }
                                        }
                                        imageProxy.close()
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        analysis
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize().testTag("qr_camera_preview")
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(160.dp)
                            .border(2.dp, Color(0xFF38BDF8).copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                    )
                }
            } else if (!hasCameraPermission) {
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("qr_request_camera_btn")
                ) {
                    Icon(Icons.Filled.CameraAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Kamera für Live-QR-Scanner freigeben", fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onScanFromGallery,
                modifier = Modifier.fillMaxWidth().height(44.dp).testTag("qr_scan_gallery_btn")
            ) {
                Icon(Icons.Filled.PhotoLibrary, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("QR / Barcode aus Galerie-Foto scannen", color = Color(0xFF38BDF8))
            }
        }
    }

    if (!scannedResult.isNullOrBlank()) {
        val isUrl = scannedResult.startsWith("http://", ignoreCase = true) ||
            scannedResult.startsWith("https://", ignoreCase = true)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0E1D34),
            border = BorderStroke(1.2.dp, Color(0xFF38BDF8)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ERKANNTER INHALT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF34D399)
                )
                Text(
                    text = scannedResult,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMonoFamily,
                    color = Color.White
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onCopy(scannedResult) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(40.dp).testTag("qr_scanned_copy_btn")
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Kopieren", style = MaterialTheme.typography.labelSmall)
                    }
                    if (isUrl) {
                        Button(
                            onClick = { onOpenLink(scannedResult) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(40.dp).testTag("qr_scanned_open_btn")
                        ) {
                            Icon(Icons.Filled.OpenInNew, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Link öffnen", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = { onDesignAsCard(scannedResult) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1.1f).height(40.dp).testTag("qr_scanned_to_card_btn")
                    ) {
                        Icon(Icons.Filled.Style, null, tint = Color(0xFFA78BFA), modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Als Karte", color = Color(0xFFA78BFA), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
