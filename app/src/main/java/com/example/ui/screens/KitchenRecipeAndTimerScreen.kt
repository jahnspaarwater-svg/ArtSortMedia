package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.IngredientUnit
import com.example.data.MediaFileEntity
import com.example.data.NutritionTotals
import com.example.data.RecipeDocument
import com.example.data.RecipeIngredient
import com.example.data.RecipeNutritionEngine
import com.example.data.WeeklyFoodPrepPlan
import com.example.data.WeeklyPrepSlot
import com.example.media.ActiveAlertSignal
import com.example.media.KitchenAlarmItem
import com.example.media.KitchenTimerAlarmState
import com.example.media.KitchenTimerAndAlarmEngine
import com.example.media.ParallelTimerItem
import com.example.media.RamTelemetryState
import com.example.ui.components.StudioAtmosphereBackdrop
import com.example.ui.components.StudioModuleTopBar
import com.example.ui.components.StudioSegmentedPillBar
import com.example.ui.components.StudioTabSpec
import kotlin.math.roundToInt

enum class KitchenStudioTab(val label: String) {
    RECIPE("Rezept & Nährwerte"),
    FOOD_PREP("Food-Prep Woche"),
    TIMERS("Timer & Wecker")
}

// =============================================================================
// GLOBAL LIVE TIMER PILL & RINGING ALARM BANNER (visible across entire app!)
// =============================================================================

@Composable
fun GlobalTimerAndAlertOverlay(
    timerState: KitchenTimerAlarmState,
    onStopAlert: () -> Unit,
    onSnoozeAlert: () -> Unit,
    onOpenTimerStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        timerState.activeAlert?.let { alert ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF3B0D18),
                border = BorderStroke(1.5.dp, Color(0xFFFB7185)),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_ringing_alert_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.NotificationsActive,
                        contentDescription = "Alarm aktiv",
                        tint = Color(0xFFFB7185),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = alert.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFDA4AF)
                        )
                    }
                    OutlinedButton(
                        onClick = onSnoozeAlert,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                        modifier = Modifier.testTag("global_alert_snooze_btn")
                    ) {
                        Icon(Icons.Default.Snooze, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+5m", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = onStopAlert,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB7185), contentColor = Color(0xFF1A050A)),
                        modifier = Modifier.testTag("global_alert_stop_btn")
                    ) {
                        Icon(Icons.Default.Stop, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stopp", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        val running = timerState.runningTimerCount
        val next = timerState.nextFinishingTimer
        if (running > 0 && next != null && timerState.activeAlert == null) {
            Surface(
                onClick = onOpenTimerStudio,
                shape = RoundedCornerShape(99.dp),
                color = Color(0xFF0E1729).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                shadowElevation = 8.dp,
                modifier = Modifier.testTag("global_running_timer_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                    Text(
                        text = if (running == 1) {
                            "${next.label}: ${KitchenTimerAndAlarmEngine.formatDurationMs(next.remainingMs)}"
                        } else {
                            "$running Timer aktiv · ${next.label}: ${KitchenTimerAndAlarmEngine.formatDurationMs(next.remainingMs)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// =============================================================================
// MAIN KITCHEN, RECIPE NUTRITION, FOOD-PREP & MULTI-TIMER/ALARM STUDIO
// =============================================================================

@Composable
fun KitchenRecipeAndTimerScreen(
    initialTab: KitchenStudioTab,
    activeRecipe: RecipeDocument,
    savedRecipes: List<RecipeDocument>,
    weeklyPlan: WeeklyFoodPrepPlan,
    timerState: KitchenTimerAlarmState,
    ramTelemetry: RamTelemetryState,
    libraryImages: List<MediaFileEntity>,
    onUpdateRecipe: (RecipeDocument) -> Unit,
    onSelectSavedRecipe: (RecipeDocument) -> Unit,
    onCreateNewRecipe: () -> Unit,
    onSaveRecipeMarkdown: () -> Unit,
    onSendRecipeToWebCanvas: () -> Unit,
    onUpdateWeeklyPlan: (WeeklyFoodPrepPlan) -> Unit,
    onExportWeeklyShoppingMarkdown: (String) -> Unit,
    onAddTimer: (label: String, seconds: Long, colorHex: Long) -> Unit,
    onToggleTimer: (String) -> Unit,
    onExtendTimer: (String, Long) -> Unit,
    onResetTimer: (String) -> Unit,
    onRemoveTimer: (String) -> Unit,
    onAddAlarm: (label: String, hour: Int, minute: Int, repeatDays: Set<Int>) -> Unit,
    onToggleAlarm: (String) -> Unit,
    onRemoveAlarm: (String) -> Unit,
    onStopAlert: () -> Unit,
    onSnoozeAlert: () -> Unit,
    onOptimizeRamNow: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    val kitchenAccent = Color(0xFFF59E0B)

    StudioAtmosphereBackdrop(accentColor = kitchenAccent) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = Color.Transparent,
            topBar = {
                StudioModuleTopBar(
                    title = "Küchen- & Timer-Studio",
                    subtitle = "Rezepte, Nährwerte, Wochenplan & Timer",
                    icon = Icons.Default.RestaurantMenu,
                    accentColor = kitchenAccent,
                    onBack = onClose,
                    backTestTag = "kitchen_back_btn",
                    trailingActions = {
                        Surface(
                            onClick = onOptimizeRamNow,
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF10261F),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.42f)),
                            modifier = Modifier.testTag("kitchen_ram_cleanup_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Memory,
                                    contentDescription = "Speicher optimieren",
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${ramTelemetry.usedHeapMb} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF6EE7B7)
                                )
                            }
                        }
                    },
                    bottomContent = {
                        val tabs = remember(timerState.runningTimerCount) {
                            listOf(
                                StudioTabSpec(
                                    value = KitchenStudioTab.RECIPE,
                                    label = "Rezepte",
                                    icon = Icons.Default.RestaurantMenu,
                                    testTag = "kitchen_tab_${KitchenStudioTab.RECIPE.name.lowercase()}"
                                ),
                                StudioTabSpec(
                                    value = KitchenStudioTab.FOOD_PREP,
                                    label = "Wochenplan",
                                    icon = Icons.Default.CalendarMonth,
                                    testTag = "kitchen_tab_${KitchenStudioTab.FOOD_PREP.name.lowercase()}"
                                ),
                                StudioTabSpec(
                                    value = KitchenStudioTab.TIMERS,
                                    label = "Timer",
                                    icon = Icons.Default.Timer,
                                    badge = if (timerState.runningTimerCount > 0) "${timerState.runningTimerCount}" else null,
                                    testTag = "kitchen_tab_${KitchenStudioTab.TIMERS.name.lowercase()}"
                                )
                            )
                        }
                        StudioSegmentedPillBar(
                            tabs = tabs,
                            selected = activeTab,
                            accentColor = kitchenAccent,
                            onSelect = { activeTab = it }
                        )
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                when (activeTab) {
                    KitchenStudioTab.RECIPE -> RecipeNutritionTabContent(
                        recipe = activeRecipe,
                        savedRecipes = savedRecipes,
                        libraryImages = libraryImages,
                        onUpdateRecipe = onUpdateRecipe,
                        onSelectSavedRecipe = onSelectSavedRecipe,
                        onCreateNewRecipe = onCreateNewRecipe,
                        onSaveMarkdown = onSaveRecipeMarkdown,
                        onSendToWebCanvas = onSendRecipeToWebCanvas,
                        onStartStepTimer = { label, secs ->
                            onAddTimer(label, secs, 0xFFF59E0BL)
                            activeTab = KitchenStudioTab.TIMERS
                        }
                    )

                    KitchenStudioTab.FOOD_PREP -> WeeklyFoodPrepTabContent(
                        activeRecipe = activeRecipe,
                        savedRecipes = savedRecipes,
                        weeklyPlan = weeklyPlan,
                        onUpdatePlan = onUpdateWeeklyPlan,
                        onExportShoppingMarkdown = onExportWeeklyShoppingMarkdown
                    )

                    KitchenStudioTab.TIMERS -> ParallelTimerAndAlarmTabContent(
                        state = timerState,
                        onAddTimer = onAddTimer,
                        onToggleTimer = onToggleTimer,
                        onExtendTimer = onExtendTimer,
                        onResetTimer = onResetTimer,
                        onRemoveTimer = onRemoveTimer,
                        onAddAlarm = onAddAlarm,
                        onToggleAlarm = onToggleAlarm,
                        onRemoveAlarm = onRemoveAlarm,
                        onStopAlert = onStopAlert,
                        onSnoozeAlert = onSnoozeAlert
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 1: RECIPE EDITOR + AUTO NUTRITION + PORTION/FOOD-PREP CALCULATOR
// =============================================================================

@Composable
private fun RecipeNutritionTabContent(
    recipe: RecipeDocument,
    savedRecipes: List<RecipeDocument>,
    libraryImages: List<MediaFileEntity>,
    onUpdateRecipe: (RecipeDocument) -> Unit,
    onSelectSavedRecipe: (RecipeDocument) -> Unit,
    onCreateNewRecipe: () -> Unit,
    onSaveMarkdown: () -> Unit,
    onSendToWebCanvas: () -> Unit,
    onStartStepTimer: (label: String, seconds: Long) -> Unit
) {
    val context = LocalContext.current
    val summary = remember(recipe) { RecipeNutritionEngine.calculate(recipe) }

    var showAddIngredientDialog by remember { mutableStateOf(false) }
    var editingIngredient by remember { mutableStateOf<RecipeIngredient?>(null) }
    var showPickPhotoDialog by remember { mutableStateOf(false) }
    var newStepText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Saved Recipes Switcher Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onCreateNewRecipe,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("recipe_new_btn")
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Neues Rezept", style = MaterialTheme.typography.labelMedium)
            }
            savedRecipes.forEach { saved ->
                val selected = saved.id == recipe.id
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSavedRecipe(saved) },
                    label = { Text(saved.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        // Dual Export Action Row: Save .md AND Show on Web-Canvas (.html)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSaveMarkdown,
                modifier = Modifier
                    .weight(1f)
                    .testTag("recipe_save_md_btn"),
                contentPadding = PaddingValues(vertical = 11.dp)
            ) {
                Icon(Icons.Default.Description, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Als .md speichern", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = onSendToWebCanvas,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF06111D)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("recipe_send_canvas_btn"),
                contentPadding = PaddingValues(vertical = 11.dp)
            ) {
                Icon(Icons.Default.DashboardCustomize, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auf Web-Canvas (.html)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            }
        }

        // Photo + Title Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1B2438))
                        .clickable { showPickPhotoDialog = true }
                        .testTag("recipe_pick_photo_box"),
                    contentAlignment = Alignment.Center
                ) {
                    if (recipe.imageUriString.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(recipe.imageUriString).crossfade(true).build(),
                            contentDescription = recipe.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                        ) {
                            Text(
                                "Bild ändern",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddPhotoAlternate, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(4.dp))
                            Text("Rezept-Foto aus Bibliothek wählen", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                        }
                    }
                }

                OutlinedTextField(
                    value = recipe.title,
                    onValueChange = { onUpdateRecipe(recipe.copy(title = it)) },
                    label = { Text("Rezeptname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Personen- & Food-Prep-Rechner Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Personen- & Food-Prep-Rechner", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                    Surface(shape = RoundedCornerShape(99.dp), color = Color(0xFF38BDF8).copy(alpha = 0.16f)) {
                        Text(
                            text = "${summary.totalPortions} Portionen gesamt",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7DD3FC),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CompactStepperBox(
                        label = "Personen",
                        value = recipe.targetPersons,
                        onMinus = { onUpdateRecipe(recipe.copy(targetPersons = (recipe.targetPersons - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdateRecipe(recipe.copy(targetPersons = (recipe.targetPersons + 1).coerceAtMost(20))) },
                        modifier = Modifier.weight(1f)
                    )
                    CompactStepperBox(
                        label = "Food-Prep Tage",
                        value = recipe.prepDays,
                        onMinus = { onUpdateRecipe(recipe.copy(prepDays = (recipe.prepDays - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdateRecipe(recipe.copy(prepDays = (recipe.prepDays + 1).coerceAtMost(14))) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    CompactStepperBox(
                        label = "Mahlz. / Tag",
                        value = recipe.mealsPerDay,
                        onMinus = { onUpdateRecipe(recipe.copy(mealsPerDay = (recipe.mealsPerDay - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdateRecipe(recipe.copy(mealsPerDay = (recipe.mealsPerDay + 1).coerceAtMost(4))) },
                        modifier = Modifier.weight(1f)
                    )
                    CompactStepperBox(
                        label = "Basis-Port.",
                        value = recipe.baseServings,
                        onMinus = { onUpdateRecipe(recipe.copy(baseServings = (recipe.baseServings - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdateRecipe(recipe.copy(baseServings = (recipe.baseServings + 1).coerceAtMost(12))) },
                        modifier = Modifier.weight(1f)
                    )
                    CompactStepperBox(
                        label = "Haltbar (T.)",
                        value = recipe.shelfLifeDays,
                        onMinus = { onUpdateRecipe(recipe.copy(shelfLifeDays = (recipe.shelfLifeDays - 1).coerceAtLeast(1))) },
                        onPlus = { onUpdateRecipe(recipe.copy(shelfLifeDays = (recipe.shelfLifeDays + 1).coerceAtMost(14))) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (summary.exceedsShelfLife) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                            Text(
                                text = "Food-Prep (${recipe.prepDays} Tage) übersteigt Kühlschrank-Haltbarkeit (${recipe.shelfLifeDays} Tage) – Portionen ab Tag ${recipe.shelfLifeDays + 1} einfrieren!",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFDE68A)
                            )
                        }
                    }
                }
            }
        }

        // Automatic Nutrition Breakdown Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Automatische Nährwerte", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                    Text(
                        text = "${summary.matchedIngredientCount}/${recipe.ingredients.size} erkannt",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }

                // Macro ratio bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF1E293B))
                ) {
                    if (summary.macroProteinPct > 0) {
                        Box(Modifier.weight(summary.macroProteinPct.toFloat()).fillMaxSize().background(Color(0xFF38BDF8)))
                    }
                    if (summary.macroCarbsPct > 0) {
                        Box(Modifier.weight(summary.macroCarbsPct.toFloat()).fillMaxSize().background(Color(0xFFF59E0B)))
                    }
                    if (summary.macroFatPct > 0) {
                        Box(Modifier.weight(summary.macroFatPct.toFloat()).fillMaxSize().background(Color(0xFFF472B6)))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Eiweiß ${summary.macroProteinPct}%", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    Text("KH ${summary.macroCarbsPct}%", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold)
                    Text("Fett ${summary.macroFatPct}%", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF472B6), fontWeight = FontWeight.Bold)
                }

                NutritionColumnsTable(
                    perPortion = summary.perPortion,
                    perPersonDay = summary.perPersonDay,
                    totalBatch = summary.totalBatch,
                    totalPortions = summary.totalPortions
                )
            }
        }

        // Ingredients Section
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Zutaten (skaliert ×${RecipeNutritionEngine.formatAmount(summary.scaleFactor)})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Button(
                        onClick = { showAddIngredientDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("recipe_add_ingredient_btn")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Zutat", style = MaterialTheme.typography.labelMedium)
                    }
                }

                summary.breakdowns.forEach { b ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF182236),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingIngredient = b.ingredient }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (b.matchedFoodName != null) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (b.matchedFoodName != null) Color(0xFF34D399) else Color(0xFFF59E0B),
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${RecipeNutritionEngine.formatAmount(b.scaledAmount)} ${b.ingredient.unit.label} ${b.ingredient.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (b.matchedFoodName != null) {
                                        "${b.totals.kcal.roundToInt()} kcal · ${RecipeNutritionEngine.formatAmount(b.totals.proteinG)}g P · ${RecipeNutritionEngine.formatAmount(b.totals.carbsG)}g KH · ${RecipeNutritionEngine.formatAmount(b.totals.fatG)}g F"
                                    } else {
                                        "Nicht in DB – tippen für eigene Nährwerte"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateRecipe(recipe.copy(ingredients = recipe.ingredients.filterNot { it.id == b.ingredient.id }))
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Entfernen", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Steps Section with Automatic 1-Tap Parallel Timers!
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Zubereitung (erkennt Garzeiten für Timer)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)

                recipe.steps.forEachIndexed { idx, step ->
                    val timerHint = summary.stepTimerHints.firstOrNull { it.stepIndex == idx }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF182236),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${idx + 1}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        onUpdateRecipe(recipe.copy(steps = recipe.steps.filterIndexed { i, _ -> i != idx }))
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Schritt löschen", tint = Color(0xFF64748B), modifier = Modifier.size(15.dp))
                                }
                            }
                            if (timerHint != null) {
                                OutlinedButton(
                                    onClick = { onStartStepTimer(timerHint.label, timerHint.durationSeconds) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Default.Timer, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Parallel-Timer starten (${KitchenTimerAndAlarmEngine.formatDurationMs(timerHint.durationSeconds * 1000L)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFDE68A)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newStepText,
                        onValueChange = { newStepText = it },
                        label = { Text("Neuer Schritt (z. B. 15 Min. backen)") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newStepText.isNotBlank()) {
                                onUpdateRecipe(recipe.copy(steps = recipe.steps + newStepText.trim()))
                                newStepText = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Schritt hinzufügen")
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showAddIngredientDialog || editingIngredient != null) {
        IngredientEditDialog(
            initial = editingIngredient,
            onSave = { savedIng ->
                val exists = recipe.ingredients.any { it.id == savedIng.id }
                val updatedList = if (exists) {
                    recipe.ingredients.map { if (it.id == savedIng.id) savedIng else it }
                } else {
                    recipe.ingredients + savedIng
                }
                onUpdateRecipe(recipe.copy(ingredients = updatedList))
                showAddIngredientDialog = false
                editingIngredient = null
            },
            onDismiss = {
                showAddIngredientDialog = false
                editingIngredient = null
            }
        )
    }

    if (showPickPhotoDialog) {
        AlertDialog(
            onDismissRequest = { showPickPhotoDialog = false },
            title = { Text("Rezept-Bild auswählen", fontWeight = FontWeight.Bold) },
            text = {
                if (libraryImages.isEmpty()) {
                    Text("Keine Bilder in der Bibliothek vorhanden.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(libraryImages.take(40), key = { it.id }) { img ->
                            Surface(
                                onClick = {
                                    onUpdateRecipe(recipe.copy(imageUriString = img.uriString))
                                    showPickPhotoDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(img.uriString).crossfade(true).build(),
                                        contentDescription = img.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(img.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPickPhotoDialog = false }) { Text("Schließen") } }
        )
    }
}

@Composable
private fun CompactStepperBox(
    label: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF182236),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color(0xFF94A3B8), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onMinus, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Remove, contentDescription = "Weniger", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Text(value.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                IconButton(onClick = onPlus, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Add, contentDescription = "Mehr", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun NutritionColumnsTable(
    perPortion: NutritionTotals,
    perPersonDay: NutritionTotals,
    totalBatch: NutritionTotals,
    totalPortions: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Nährstoff", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), modifier = Modifier.weight(1.2f))
            Text("1 Portion", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Tag/Pers.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${totalPortions}× Batch", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        NutritionRowLine("Kalorien", "${perPortion.kcal.roundToInt()} kcal", "${perPersonDay.kcal.roundToInt()} kcal", "${totalBatch.kcal.roundToInt()} kcal")
        NutritionRowLine("Eiweiß", "${RecipeNutritionEngine.formatAmount(perPortion.proteinG)} g", "${RecipeNutritionEngine.formatAmount(perPersonDay.proteinG)} g", "${RecipeNutritionEngine.formatAmount(totalBatch.proteinG)} g")
        NutritionRowLine("Kohlenhydr.", "${RecipeNutritionEngine.formatAmount(perPortion.carbsG)} g", "${RecipeNutritionEngine.formatAmount(perPersonDay.carbsG)} g", "${RecipeNutritionEngine.formatAmount(totalBatch.carbsG)} g")
        NutritionRowLine("Fett", "${RecipeNutritionEngine.formatAmount(perPortion.fatG)} g", "${RecipeNutritionEngine.formatAmount(perPersonDay.fatG)} g", "${RecipeNutritionEngine.formatAmount(totalBatch.fatG)} g")
        NutritionRowLine("Ballaststoffe", "${RecipeNutritionEngine.formatAmount(perPortion.fiberG)} g", "${RecipeNutritionEngine.formatAmount(perPersonDay.fiberG)} g", "${RecipeNutritionEngine.formatAmount(totalBatch.fiberG)} g")
    }
}

@Composable
private fun NutritionRowLine(label: String, col1: String, col2: String, col3: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1), modifier = Modifier.weight(1.2f))
        Text(col1, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
        Text(col2, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
        Text(col3, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun IngredientEditDialog(
    initial: RecipeIngredient?,
    onSave: (RecipeIngredient) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amountText by remember { mutableStateOf(initial?.amount?.let { RecipeNutritionEngine.formatAmount(it) } ?: "150") }
    var unit by remember { mutableStateOf(initial?.unit ?: IngredientUnit.GRAM) }
    var showCustomNutrition by remember { mutableStateOf(initial?.customKcal100 != null) }
    var customKcal by remember { mutableStateOf(initial?.customKcal100?.roundToInt()?.toString() ?: "") }
    var customProt by remember { mutableStateOf(initial?.customProtein100?.toString() ?: "") }
    var customCarb by remember { mutableStateOf(initial?.customCarbs100?.toString() ?: "") }
    var customFat by remember { mutableStateOf(initial?.customFat100?.toString() ?: "") }

    val suggestions = remember(name) { RecipeNutritionEngine.searchSuggestions(name, limit = 6) }
    val matched = remember(name) { RecipeNutritionEngine.findNutritionForIngredient(name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Zutat hinzufügen" else "Zutat bearbeiten", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Lebensmittel (z. B. Hähnchenbrust, Reis)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (matched != null) {
                    Text(
                        text = "✓ Erkannt: ${matched.name} (${matched.kcalPer100g.roundToInt()} kcal · ${matched.proteinPer100g}g P / 100g)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF34D399)
                    )
                }
                if (suggestions.isNotEmpty() && name.length >= 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { entry ->
                            FilterChip(
                                selected = name.equals(entry.name, ignoreCase = true),
                                onClick = { name = entry.name },
                                label = { Text(entry.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Menge (für Basis-Portionen)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IngredientUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.label) }
                        )
                    }
                }
                TextButton(onClick = { showCustomNutrition = !showCustomNutrition }) {
                    Text(if (showCustomNutrition) "Eigene Nährwerte ausblenden" else "+ Eigene Nährwerte pro 100g überschreiben")
                }
                if (showCustomNutrition) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customKcal,
                            onValueChange = { customKcal = it },
                            label = { Text("kcal") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customProt,
                            onValueChange = { customProt = it },
                            label = { Text("Eiweiß g") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = customCarb,
                            onValueChange = { customCarb = it },
                            label = { Text("KH g") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customFat,
                            onValueChange = { customFat = it },
                            label = { Text("Fett g") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 100.0
                    if (name.isNotBlank()) {
                        onSave(
                            (initial ?: RecipeIngredient(name = name.trim(), amount = amt, unit = unit)).copy(
                                name = name.trim(),
                                amount = amt,
                                unit = unit,
                                customKcal100 = if (showCustomNutrition) customKcal.replace(',', '.').toDoubleOrNull() else null,
                                customProtein100 = if (showCustomNutrition) customProt.replace(',', '.').toDoubleOrNull() else null,
                                customCarbs100 = if (showCustomNutrition) customCarb.replace(',', '.').toDoubleOrNull() else null,
                                customFat100 = if (showCustomNutrition) customFat.replace(',', '.').toDoubleOrNull() else null
                            )
                        )
                    }
                }
            ) {
                Text("Übernehmen")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

// =============================================================================
// TAB 2: WEEKLY FOOD-PREP PLANNER & COMBINED SHOPPING LIST
// =============================================================================

@Composable
private fun WeeklyFoodPrepTabContent(
    activeRecipe: RecipeDocument,
    savedRecipes: List<RecipeDocument>,
    weeklyPlan: WeeklyFoodPrepPlan,
    onUpdatePlan: (WeeklyFoodPrepPlan) -> Unit,
    onExportShoppingMarkdown: (String) -> Unit
) {
    val allRecipes = remember(activeRecipe, savedRecipes) {
        (listOf(activeRecipe) + savedRecipes).distinctBy { it.id }
    }
    val recipeById = remember(allRecipes) { allRecipes.associateBy { it.id } }
    val calcById = remember(allRecipes) { allRecipes.associate { it.id to RecipeNutritionEngine.calculate(it) } }

    var selectedDay by remember { mutableIntStateOf(0) }
    var assignSlotTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }

    // Compute per-recipe coverage across the entire week
    val recipeCoverage = remember(weeklyPlan.slots) {
        weeklyPlan.slots.groupBy { it.recipeId }.mapValues { (_, list) ->
            val distinctDays = list.map { it.dayIndex }.distinct().size
            val totalPortions = list.sumOf { it.persons }
            distinctDays to totalPortions
        }
    }

    // Combined weekly shopping list aggregated by (ingredient name, unit)
    val weeklyShoppingLines = remember(weeklyPlan.slots, recipeById) {
        val totalsMap = linkedMapOf<Pair<String, IngredientUnit>, Double>()
        weeklyPlan.slots.forEach { slot ->
            val r = recipeById[slot.recipeId] ?: return@forEach
            val factor = slot.persons.toDouble() / r.baseServings.coerceAtLeast(1).toDouble()
            r.ingredients.forEach { ing ->
                val key = ing.name.trim() to ing.unit
                totalsMap[key] = (totalsMap[key] ?: 0.0) + (ing.amount * factor)
            }
        }
        totalsMap.entries.map { (k, amt) ->
            "- **${RecipeNutritionEngine.formatAmount(amt)} ${k.second.label}** ${k.first}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Quick Fill Current Recipe across Prep Days
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Food-Prep Schnellzuweisung", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                Text(
                    text = "„${activeRecipe.title}“ hält ${activeRecipe.shelfLifeDays} Tage und ist für ${activeRecipe.prepDays} Tage × ${activeRecipe.targetPersons} Pers. konfiguriert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1)
                )
                Button(
                    onClick = {
                        val daysToFill = activeRecipe.prepDays.coerceIn(1, 7)
                        val cleaned = weeklyPlan.slots.filterNot { it.dayIndex < daysToFill && it.mealSlot == "Mittag" }
                        val added = (0 until daysToFill).map { d ->
                            WeeklyPrepSlot(
                                dayIndex = d,
                                mealSlot = "Mittag",
                                recipeId = activeRecipe.id,
                                recipeTitle = activeRecipe.title,
                                persons = activeRecipe.targetPersons
                            )
                        }
                        onUpdatePlan(weeklyPlan.copy(slots = cleaned + added))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("foodprep_autofill_btn")
                ) {
                    Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Für ${activeRecipe.prepDays} Tage (Mo–${RecipeNutritionEngine.WEEK_DAYS_SHORT[(activeRecipe.prepDays - 1).coerceIn(0, 6)]}) einplanen")
                }
            }
        }

        // Day Selector Pills (Mo..So)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RecipeNutritionEngine.WEEK_DAYS_SHORT.forEachIndexed { idx, label ->
                val count = weeklyPlan.slots.count { it.dayIndex == idx }
                FilterChip(
                    selected = selectedDay == idx,
                    onClick = { selectedDay = idx },
                    label = { Text(if (count > 0) "$label ($count)" else label) }
                )
            }
        }

        // Selected Day Nutrition vs Daily Target
        val daySlots = weeklyPlan.slots.filter { it.dayIndex == selectedDay }
        val dayTotals = daySlots.fold(NutritionTotals()) { acc, slot ->
            val perPortion = calcById[slot.recipeId]?.perPortion ?: NutritionTotals()
            acc + perPortion
        }
        val kcalProgress = (dayTotals.kcal / weeklyPlan.dailyTargetKcal.coerceAtLeast(500)).toFloat().coerceIn(0f, 1f)
        val protProgress = (dayTotals.proteinG / weeklyPlan.dailyTargetProteinG.coerceAtLeast(20)).toFloat().coerceIn(0f, 1f)

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${RecipeNutritionEngine.WEEK_DAYS_SHORT[selectedDay]} — Tagesbilanz pro Person",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Kalorien: ${dayTotals.kcal.roundToInt()} / ${weeklyPlan.dailyTargetKcal} kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF38BDF8)
                )
                LinearProgressIndicator(progress = { kcalProgress }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)), color = Color(0xFF38BDF8))
                Text(
                    text = "Eiweiß: ${RecipeNutritionEngine.formatAmount(dayTotals.proteinG)} / ${weeklyPlan.dailyTargetProteinG} g  ·  KH: ${RecipeNutritionEngine.formatAmount(dayTotals.carbsG)} g  ·  Fett: ${RecipeNutritionEngine.formatAmount(dayTotals.fatG)} g",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF34D399)
                )
                LinearProgressIndicator(progress = { protProgress }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)), color = Color(0xFF34D399))

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 4.dp))

                RecipeNutritionEngine.MEAL_SLOTS.forEach { meal ->
                    val assigned = daySlots.firstOrNull { it.mealSlot == meal }
                    Surface(
                        onClick = { assignSlotTarget = selectedDay to meal },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF182236),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meal, style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                                Text(
                                    text = assigned?.let { "${it.recipeTitle} (${it.persons} Pers.)" } ?: "+ Rezept zuweisen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (assigned != null) Color.White else Color(0xFF64748B)
                                )
                            }
                            if (assigned != null) {
                                IconButton(
                                    onClick = {
                                        onUpdatePlan(weeklyPlan.copy(slots = weeklyPlan.slots.filterNot { it.dayIndex == selectedDay && it.mealSlot == meal }))
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Slot leeren", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Icon(Icons.Default.Add, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Recipe Coverage Summary ("Wie lange hält welches Rezept für die Woche?")
        if (recipeCoverage.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF121929),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Wochen-Abdeckung pro Rezept", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                    recipeCoverage.forEach { (rId, pair) ->
                        val (daysCount, totalPortions) = pair
                        val rec = recipeById[rId]
                        val title = rec?.title ?: weeklyPlan.slots.firstOrNull { it.recipeId == rId }?.recipeTitle ?: "Rezept"
                        val shelf = rec?.shelfLifeDays ?: 4
                        Text(
                            text = "• $title: deckt $daysCount Tage ab ($totalPortions Portionen gesamt · haltbar $shelf Tage${if (daysCount > shelf) " – Teil einfrieren!" else " ✓"})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Combined Weekly Shopping List
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.ShoppingCart, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Text("Wochen-Einkaufsliste (${weeklyShoppingLines.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    if (weeklyShoppingLines.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val md = buildString {
                                    appendLine("# Food-Prep Wochen-Einkaufsliste")
                                    appendLine()
                                    weeklyShoppingLines.forEach { appendLine(it) }
                                }
                                onExportShoppingMarkdown(md)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Save, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".md", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (weeklyShoppingLines.isEmpty()) {
                    Text("Plane oben Rezepte in die Wochentage ein, um automatisch alle Zutaten zusammenzurechnen.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                } else {
                    weeklyShoppingLines.forEach { line ->
                        Text(line.replace("**", ""), style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2E8F0))
                    }
                }
            }
        }
    }

    assignSlotTarget?.let { (dayIdx, mealName) ->
        AlertDialog(
            onDismissRequest = { assignSlotTarget = null },
            title = { Text("${RecipeNutritionEngine.WEEK_DAYS_SHORT[dayIdx]} · $mealName", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allRecipes.forEach { rec ->
                        Surface(
                            onClick = {
                                val filtered = weeklyPlan.slots.filterNot { it.dayIndex == dayIdx && it.mealSlot == mealName }
                                val added = WeeklyPrepSlot(
                                    dayIndex = dayIdx,
                                    mealSlot = mealName,
                                    recipeId = rec.id,
                                    recipeTitle = rec.title,
                                    persons = rec.targetPersons
                                )
                                onUpdatePlan(weeklyPlan.copy(slots = filtered + added))
                                assignSlotTarget = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(rec.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                val c = calcById[rec.id]
                                if (c != null) {
                                    Text("${c.perPortion.kcal.roundToInt()} kcal · ${RecipeNutritionEngine.formatAmount(c.perPortion.proteinG)}g Eiweiß / Portion", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assignSlotTarget = null }) { Text("Abbrechen") } }
        )
    }
}

// =============================================================================
// TAB 3: PARALLEL MULTI-ACTIVITY TIMERS & INTEGRATED ALARM CLOCK (WECKER)
// =============================================================================

@Composable
private fun ParallelTimerAndAlarmTabContent(
    state: KitchenTimerAlarmState,
    onAddTimer: (label: String, seconds: Long, colorHex: Long) -> Unit,
    onToggleTimer: (String) -> Unit,
    onExtendTimer: (String, Long) -> Unit,
    onResetTimer: (String) -> Unit,
    onRemoveTimer: (String) -> Unit,
    onAddAlarm: (label: String, hour: Int, minute: Int, repeatDays: Set<Int>) -> Unit,
    onToggleAlarm: (String) -> Unit,
    onRemoveAlarm: (String) -> Unit,
    onStopAlert: () -> Unit,
    onSnoozeAlert: () -> Unit
) {
    var showNewTimerDialog by remember { mutableStateOf(false) }
    var showNewAlarmDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Ringing Banner inside Tab
        state.activeAlert?.let { alert ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF3B0D18),
                border = BorderStroke(1.5.dp, Color(0xFFFB7185))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.NotificationsActive, null, tint = Color(0xFFFB7185))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(alert.title, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(alert.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDA4AF))
                    }
                    OutlinedButton(onClick = onSnoozeAlert, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("+5m", color = Color.White)
                    }
                    Button(
                        onClick = onStopAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB7185), contentColor = Color(0xFF1A050A))
                    ) {
                        Text("Stopp", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Parallel Timers Section
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Timer, null, tint = Color(0xFFF59E0B))
                        Text("Parallele Aktivitäten-Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Button(
                        onClick = { showNewTimerDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("timer_add_custom_btn")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Timer")
                    }
                }

                // Quick 1-Tap Parallel Presets
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("Eier / Kurz", 5L * 60L, 0xFF38BDF8L),
                        Triple("Nudeln", 9L * 60L, 0xFFF59E0BL),
                        Triple("Reis", 12L * 60L, 0xFF34D399L),
                        Triple("Ofen / Soße", 20L * 60L, 0xFFA78BFAL),
                        Triple("Backen", 30L * 60L, 0xFFFB7185L)
                    ).forEach { (lbl, secs, col) ->
                        OutlinedButton(
                            onClick = { onAddTimer(lbl, secs, col) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("+ $lbl (${secs / 60}m)", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (state.timers.isEmpty()) {
                    Text(
                        text = "Starte oben beliebig viele Timer gleichzeitig (z. B. Nudeln, Soße & Ofen parallel).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                } else {
                    state.timers.forEach { timer ->
                        ParallelTimerCard(
                            timer = timer,
                            onToggle = { onToggleTimer(timer.id) },
                            onExtend1Min = { onExtendTimer(timer.id, 60L) },
                            onReset = { onResetTimer(timer.id) },
                            onDelete = { onRemoveTimer(timer.id) }
                        )
                    }
                }
            }
        }

        // Integrated Alarm Clock (Wecker) Section
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF121929),
            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Alarm, null, tint = Color(0xFF38BDF8))
                        Text("Integrierter Wecker", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Button(
                        onClick = { showNewAlarmDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("alarm_add_btn")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Wecker")
                    }
                }

                if (state.alarms.isEmpty()) {
                    Text(
                        text = "Noch kein Wecker angelegt (z. B. für Meal-Prep, Frühstück oder feste Kochzeiten).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                } else {
                    state.alarms.forEach { alarm ->
                        AlarmItemCard(
                            alarm = alarm,
                            onToggle = { onToggleAlarm(alarm.id) },
                            onDelete = { onRemoveAlarm(alarm.id) }
                        )
                    }
                }
            }
        }
    }

    if (showNewTimerDialog) {
        NewParallelTimerDialog(
            onConfirm = { label, secs, colorHex ->
                onAddTimer(label, secs, colorHex)
                showNewTimerDialog = false
            },
            onDismiss = { showNewTimerDialog = false }
        )
    }

    if (showNewAlarmDialog) {
        NewAlarmDialog(
            onConfirm = { label, hour, minute, days ->
                onAddAlarm(label, hour, minute, days)
                showNewAlarmDialog = false
            },
            onDismiss = { showNewAlarmDialog = false }
        )
    }
}

@Composable
private fun ParallelTimerCard(
    timer: ParallelTimerItem,
    onToggle: () -> Unit,
    onExtend1Min: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(timer.colorHex)
    val progress = if (timer.totalDurationMs > 0L) {
        (timer.remainingMs.toFloat() / timer.totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF182236),
        border = BorderStroke(1.dp, if (timer.isFinished) Color(0xFFFB7185) else accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(timer.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (timer.isFinished) "FERTIG!" else if (timer.isRunning) "Läuft parallel…" else "Pausiert",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (timer.isFinished) Color(0xFFFB7185) else accent
                    )
                }
                Text(
                    text = KitchenTimerAndAlarmEngine.formatDurationMs(timer.remainingMs),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (timer.isFinished) Color(0xFFFB7185) else Color.White
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                color = if (timer.isFinished) Color(0xFFFB7185) else accent,
                trackColor = Color.White.copy(alpha = 0.1f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onToggle,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF07111D))
                ) {
                    Icon(if (timer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (timer.isRunning) "Pause" else "Start", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onExtend1Min, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("+1 Min", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onReset, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Replay, contentDescription = "Zurücksetzen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Timer entfernen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    alarm: KitchenAlarmItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val daysSummary = if (alarm.repeatDays.isEmpty()) {
        "Einmalig"
    } else if (alarm.repeatDays.size == 7) {
        "Täglich"
    } else {
        alarm.repeatDays.sorted().mapNotNull { RecipeNutritionEngine.WEEK_DAYS_SHORT.getOrNull(it) }.joinToString(", ")
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF182236),
        border = BorderStroke(1.dp, if (alarm.enabled) Color(0xFF38BDF8).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = KitchenTimerAndAlarmEngine.formatClockTime(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (alarm.enabled) Color.White else Color(0xFF64748B)
                )
                Text(
                    text = "${alarm.label} · $daysSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alarm.enabled) Color(0xFF38BDF8) else Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(checked = alarm.enabled, onCheckedChange = { onToggle() })
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Wecker löschen", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun NewParallelTimerDialog(
    onConfirm: (label: String, seconds: Long, colorHex: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("Kochen / Aktivität") }
    var minutesStr by remember { mutableStateOf("10") }
    var secondsStr by remember { mutableStateOf("0") }
    var selectedColor by remember { mutableStateOf(0xFFF59E0BL) }
    val palette = listOf(0xFF38BDF8L, 0xFFF59E0BL, 0xFF34D399L, 0xFFA78BFAL, 0xFFFB7185L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuen Parallel-Timer starten", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Aktivität (z. B. Ofen, Nudeln, Workout)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minutesStr,
                        onValueChange = { minutesStr = it.filter(Char::isDigit).take(3) },
                        label = { Text("Minuten") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secondsStr,
                        onValueChange = { secondsStr = it.filter(Char::isDigit).take(2) },
                        label = { Text("Sekunden") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (selectedColor == hex) 2.5.dp else 1.dp, Color.White, CircleShape)
                                .clickable { selectedColor = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = minutesStr.toLongOrNull() ?: 0L
                    val s = secondsStr.toLongOrNull() ?: 0L
                    val total = (m * 60L + s).coerceAtLeast(5L)
                    onConfirm(label.ifBlank { "Timer" }, total, selectedColor)
                }
            ) {
                Text("Starten")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
private fun NewAlarmDialog(
    onConfirm: (label: String, hour: Int, minute: Int, repeatDays: Set<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("Meal-Prep Wecker") }
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(30) }
    var repeatDays by remember { mutableStateOf(setOf<Int>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuen Wecker stellen", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Bezeichnung") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    CompactStepperBox(
                        label = "Stunde",
                        value = hour,
                        onMinus = { hour = (hour + 23) % 24 },
                        onPlus = { hour = (hour + 1) % 24 },
                        modifier = Modifier.weight(1f)
                    )
                    CompactStepperBox(
                        label = "Minute",
                        value = minute,
                        onMinus = { minute = (minute + 55) % 60 },
                        onPlus = { minute = (minute + 5) % 60 },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Wiederholen (leer = einmalig):", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RecipeNutritionEngine.WEEK_DAYS_SHORT.forEachIndexed { idx, d ->
                        val active = idx in repeatDays
                        FilterChip(
                            selected = active,
                            onClick = {
                                repeatDays = if (active) repeatDays - idx else repeatDays + idx
                            },
                            label = { Text(d, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(label, hour, minute, repeatDays) }) {
                Text("Speichern")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
