package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BudgetCategory
import com.example.data.BudgetEntry
import com.example.data.EverydayHubTab
import com.example.data.EverydayToolsEngine
import com.example.data.EverydayToolsState
import com.example.data.ShoppingCategory
import com.example.data.ShoppingItem
import com.example.data.TodoPriority
import com.example.data.TodoTask
import com.example.media.RamTelemetryState
import com.example.ui.components.StudioAtmosphereBackdrop
import com.example.ui.components.StudioModuleTopBar
import com.example.ui.components.StudioSegmentedPillBar
import com.example.ui.components.StudioTabSpec
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File

@Composable
fun EverydayToolsScreen(
    initialTab: EverydayHubTab,
    state: EverydayToolsState,
    workspaceRoot: File,
    ramTelemetry: RamTelemetryState,
    onUpdateState: ((EverydayToolsState) -> EverydayToolsState) -> Unit,
    onImportActiveRecipeToShopping: () -> Unit,
    onExportBudgetMarkdown: () -> Unit,
    onOptimizeRamNow: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    val hubAccent = Color(0xFF10B981)
    val openCount = remember(state.shoppingItems, state.tasks) {
        state.shoppingItems.count { !it.checked } + state.tasks.count { !it.done }
    }

    StudioAtmosphereBackdrop(accentColor = hubAccent) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = Color.Transparent,
            topBar = {
                StudioModuleTopBar(
                    title = "Alltags-Hub",
                    subtitle = "Einkauf, Budget, Rechner, Reader & Sensoren",
                    icon = Icons.Default.TaskAlt,
                    accentColor = hubAccent,
                    onBack = onClose,
                    backTestTag = "everyday_hub_back_btn",
                    trailingActions = {
                        Surface(
                            onClick = onOptimizeRamNow,
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF0E251F),
                            border = BorderStroke(1.dp, hubAccent.copy(alpha = 0.42f)),
                            modifier = Modifier.testTag("everyday_hub_ram_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Memory,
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
                        val tabs = remember(openCount) {
                            EverydayHubTab.entries.map { tab ->
                                val icon = when (tab) {
                                    EverydayHubTab.SHOPPING_TODO -> Icons.Filled.ShoppingCart
                                    EverydayHubTab.BUDGET -> Icons.Filled.AccountBalanceWallet
                                    EverydayHubTab.CALCULATOR -> Icons.Filled.Calculate
                                    EverydayHubTab.READER -> Icons.Filled.Description
                                    EverydayHubTab.SENSORS -> Icons.Filled.Sensors
                                }
                                StudioTabSpec(
                                    value = tab,
                                    label = tab.label,
                                    icon = icon,
                                    badge = if (tab == EverydayHubTab.SHOPPING_TODO && openCount > 0) "$openCount" else null,
                                    testTag = "everyday_tab_${tab.name.lowercase()}"
                                )
                            }
                        }
                        StudioSegmentedPillBar(
                            tabs = tabs,
                            selected = activeTab,
                            accentColor = hubAccent,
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
                    EverydayHubTab.SHOPPING_TODO -> ShoppingAndTodoTab(
                        state = state,
                        onUpdateState = onUpdateState,
                        onImportActiveRecipeToShopping = onImportActiveRecipeToShopping
                    )
                    EverydayHubTab.BUDGET -> BudgetTrackerTab(
                        state = state,
                        onUpdateState = onUpdateState,
                        onExportBudgetMarkdown = onExportBudgetMarkdown
                    )
                    EverydayHubTab.CALCULATOR -> EverydayCalculatorAndConverterTab()
                    EverydayHubTab.READER -> EverydayDocumentReaderTab(workspaceRoot = workspaceRoot)
                    EverydayHubTab.SENSORS -> EverydaySensorsTab()
                }
            }
        }
    }
}

// =============================================================================
// TAB 1: SHOPPING LIST + TO-DO & DAY PLANNER
// =============================================================================

@Composable
private fun ShoppingAndTodoTab(
    state: EverydayToolsState,
    onUpdateState: ((EverydayToolsState) -> EverydayToolsState) -> Unit,
    onImportActiveRecipeToShopping: () -> Unit
) {
    var showTasksSection by remember { mutableStateOf(false) }

    var newItemName by remember { mutableStateOf("") }
    var newItemQty by remember { mutableStateOf("1") }
    var newItemPrice by remember { mutableStateOf("") }

    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskDue by remember { mutableStateOf("Heute") }
    var newTaskPrio by remember { mutableStateOf(TodoPriority.NORMAL) }

    val openShopCount = state.shoppingItems.count { !it.checked }
    val checkedShop = state.shoppingItems.filter { it.checked }
    val openTasksCount = state.tasks.count { !it.done }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "submode_switch") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showTasksSection,
                    onClick = { showTasksSection = false },
                    label = { Text("Einkaufsliste ($openShopCount)") },
                    leadingIcon = { Icon(Icons.Filled.ShoppingCart, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f).testTag("everyday_sub_shopping")
                )
                FilterChip(
                    selected = showTasksSection,
                    onClick = { showTasksSection = true },
                    label = { Text("Aufgaben ($openTasksCount)") },
                    leadingIcon = { Icon(Icons.Filled.TaskAlt, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.weight(1f).testTag("everyday_sub_tasks")
                )
            }
        }

        if (!showTasksSection) {
            item(key = "shopping_add_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF101726),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newItemName,
                                onValueChange = { newItemName = it },
                                label = { Text("Artikel (z.B. Hafermilch)") },
                                singleLine = true,
                                modifier = Modifier.weight(1.5f).testTag("shopping_name_input")
                            )
                            OutlinedTextField(
                                value = newItemQty,
                                onValueChange = { newItemQty = it },
                                label = { Text("Menge") },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f).testTag("shopping_qty_input")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newItemPrice,
                                onValueChange = { newItemPrice = it },
                                label = { Text("€ (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("shopping_price_input")
                            )
                            Button(
                                onClick = {
                                    val clean = newItemName.trim()
                                    if (clean.isNotEmpty()) {
                                        val price = newItemPrice.replace(",", ".").toDoubleOrNull() ?: 0.0
                                        val item = ShoppingItem(
                                            name = clean,
                                            quantity = newItemQty.trim().ifBlank { "1" },
                                            category = EverydayToolsEngine.guessShoppingCategory(clean),
                                            estimatedEuro = price
                                        )
                                        onUpdateState { it.copy(shoppingItems = listOf(item) + it.shoppingItems) }
                                        newItemName = ""
                                        newItemQty = "1"
                                        newItemPrice = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(52.dp).testTag("shopping_add_btn")
                            ) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hinzufügen")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onImportActiveRecipeToShopping,
                                modifier = Modifier.testTag("shopping_import_recipe_btn")
                            ) {
                                Icon(Icons.Filled.RestaurantMenu, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Zutaten aus Rezept übernehmen")
                            }
                            if (checkedShop.isNotEmpty()) {
                                val checkedSum = checkedShop.sumOf { it.estimatedEuro }
                                if (checkedSum > 0.0) {
                                    OutlinedButton(
                                        onClick = {
                                            val entry = BudgetEntry(
                                                title = "Einkauf (${checkedShop.size} Artikel)",
                                                amountEuro = checkedSum,
                                                isIncome = false,
                                                category = BudgetCategory.GROCERIES
                                            )
                                            onUpdateState { cur ->
                                                cur.copy(
                                                    shoppingItems = cur.shoppingItems.filterNot { it.checked },
                                                    budgetEntries = listOf(entry) + cur.budgetEntries
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("shopping_book_to_budget_btn")
                                    ) {
                                        Text("Ins Budget (${EverydayToolsEngine.formatEuro(checkedSum)})")
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onUpdateState { cur -> cur.copy(shoppingItems = cur.shoppingItems.filterNot { it.checked }) }
                                    },
                                    modifier = Modifier.testTag("shopping_clear_checked_btn")
                                ) {
                                    Text("Erledigte entfernen (${checkedShop.size})", color = Color(0xFFF87171))
                                }
                            }
                        }
                    }
                }
            }

            if (state.shoppingItems.isEmpty()) {
                item(key = "shopping_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF101726),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Deine Einkaufsliste ist leer. Füge oben Artikel hinzu oder übernehme Zutaten direkt aus deinem Rezept.",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                val sortedItems = state.shoppingItems.sortedBy { it.checked }
                items(sortedItems, key = { it.id }) { item ->
                    val catColor = Color(item.category.colorHex)
                    Surface(
                        onClick = {
                            onUpdateState { cur ->
                                cur.copy(
                                    shoppingItems = cur.shoppingItems.map {
                                        if (it.id == item.id) it.copy(checked = !it.checked) else it
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (item.checked) Color(0xFF0C121D) else Color(0xFF101726),
                        border = BorderStroke(1.dp, if (item.checked) Color.White.copy(alpha = 0.04f) else catColor.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (item.checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = "Abhaken",
                                tint = if (item.checked) Color(0xFF34D399) else catColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.quantity} × ${item.name}",
                                    color = if (item.checked) Color(0xFF64748B) else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = buildString {
                                        append(item.category.label)
                                        if (item.estimatedEuro > 0.0) {
                                            append(" · ")
                                            append(EverydayToolsEngine.formatEuro(item.estimatedEuro))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = catColor.copy(alpha = if (item.checked) 0.5f else 0.9f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateState { cur -> cur.copy(shoppingItems = cur.shoppingItems.filterNot { it.id == item.id }) }
                                }
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Löschen", tint = Color(0xFF64748B), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "todo_add_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF101726),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it },
                            label = { Text("Neue Aufgabe / Tagesziel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("todo_title_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Heute", "Morgen", "Diese Woche").forEach { due ->
                                FilterChip(
                                    selected = newTaskDue == due,
                                    onClick = { newTaskDue = due },
                                    label = { Text(due) }
                                )
                            }
                            TodoPriority.entries.forEach { p ->
                                FilterChip(
                                    selected = newTaskPrio == p,
                                    onClick = { newTaskPrio = p },
                                    label = { Text(p.label) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val clean = newTaskTitle.trim()
                                if (clean.isNotEmpty()) {
                                    val task = TodoTask(
                                        title = clean,
                                        dueLabel = newTaskDue,
                                        priority = newTaskPrio
                                    )
                                    onUpdateState { cur -> cur.copy(tasks = listOf(task) + cur.tasks) }
                                    newTaskTitle = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("todo_add_btn")
                        ) {
                            Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aufgabe hinzufügen")
                        }
                    }
                }
            }

            if (state.tasks.isEmpty()) {
                item(key = "todo_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF101726),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Noch keine Aufgaben eingetragen. Plane hier deine Tages- oder Wochenaufgaben.",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                val sortedTasks = state.tasks.sortedWith(compareBy<TodoTask> { it.done }.thenBy { it.priority.ordinal })
                items(sortedTasks, key = { it.id }) { task ->
                    val prioColor = Color(task.priority.colorHex)
                    Surface(
                        onClick = {
                            onUpdateState { cur ->
                                cur.copy(tasks = cur.tasks.map { if (it.id == task.id) it.copy(done = !it.done) else it })
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (task.done) Color(0xFF0C121D) else Color(0xFF101726),
                        border = BorderStroke(1.dp, if (task.done) Color.White.copy(alpha = 0.04f) else prioColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (task.done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = "Erledigt",
                                tint = if (task.done) Color(0xFF34D399) else prioColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    color = if (task.done) Color(0xFF64748B) else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = "${task.dueLabel} · Priorität: ${task.priority.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = prioColor.copy(alpha = if (task.done) 0.5f else 0.9f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateState { cur -> cur.copy(tasks = cur.tasks.filterNot { it.id == task.id }) }
                                }
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Löschen", tint = Color(0xFF64748B), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// TAB 2: HOUSEHOLD BUDGET TRACKER
// =============================================================================

@Composable
private fun BudgetTrackerTab(
    state: EverydayToolsState,
    onUpdateState: ((EverydayToolsState) -> EverydayToolsState) -> Unit,
    onExportBudgetMarkdown: () -> Unit
) {
    var titleInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var isIncome by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(BudgetCategory.GROCERIES) }
    var limitInput by remember(state.monthlyBudgetLimitEuro) {
        mutableStateOf(state.monthlyBudgetLimitEuro.toInt().toString())
    }

    val totalExpenses = state.budgetEntries.filter { !it.isIncome }.sumOf { it.amountEuro }
    val totalIncome = state.budgetEntries.filter { it.isIncome }.sumOf { it.amountEuro }
    val remaining = state.monthlyBudgetLimitEuro - totalExpenses
    val progress = (totalExpenses / state.monthlyBudgetLimitEuro.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "budget_overview") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF101726),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.AccountBalanceWallet, null, tint = Color(0xFF34D399))
                        Text("Monatsbudget & Überblick", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = onExportBudgetMarkdown,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("budget_export_md_btn")
                        ) {
                            Icon(Icons.Filled.Description, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(".md Export", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Verbleibend", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Text(
                                text = EverydayToolsEngine.formatEuro(remaining),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (remaining >= 0) Color(0xFF34D399) else Color(0xFFF87171)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Ausgaben / Einnahmen", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                            Text(
                                text = "-${EverydayToolsEngine.formatEuro(totalExpenses)}  /  +${EverydayToolsEngine.formatEuro(totalIncome)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFamily,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(99.dp)),
                        color = when {
                            progress >= 0.95f -> Color(0xFFEF4444)
                            progress >= 0.75f -> Color(0xFFFBBF24)
                            else -> Color(0xFF34D399)
                        },
                        trackColor = Color(0xFF1E293B)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = limitInput,
                            onValueChange = { limitInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Monatslimit (€)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val nextLimit = limitInput.toDoubleOrNull()?.coerceAtLeast(50.0)
                                if (nextLimit != null) {
                                    onUpdateState { it.copy(monthlyBudgetLimitEuro = nextLimit) }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Setzen")
                        }
                    }
                }
            }
        }

        item(key = "budget_add") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF101726),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isIncome,
                            onClick = {
                                isIncome = false
                                if (category == BudgetCategory.INCOME) category = BudgetCategory.GROCERIES
                            },
                            label = { Text("Ausgabe (−)") }
                        )
                        FilterChip(
                            selected = isIncome,
                            onClick = {
                                isIncome = true
                                category = BudgetCategory.INCOME
                            },
                            label = { Text("Einnahme (+)") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            label = { Text("Beschreibung (z.B. Supermarkt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f).testTag("budget_title_input")
                        )
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("Betrag €") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f).testTag("budget_amount_input")
                        )
                    }
                    if (!isIncome) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BudgetCategory.entries.filter { it != BudgetCategory.INCOME }.forEach { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { category = cat },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val title = titleInput.trim()
                            val amt = amountInput.replace(",", ".").toDoubleOrNull() ?: 0.0
                            if (title.isNotEmpty() && amt > 0.0) {
                                val entry = BudgetEntry(
                                    title = title,
                                    amountEuro = amt,
                                    isIncome = isIncome,
                                    category = if (isIncome) BudgetCategory.INCOME else category
                                )
                                onUpdateState { cur -> cur.copy(budgetEntries = listOf(entry) + cur.budgetEntries) }
                                titleInput = ""
                                amountInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isIncome) Color(0xFF10B981) else Color(0xFF38BDF8),
                            contentColor = Color(0xFF06101B)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("budget_add_btn")
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isIncome) "Einnahme buchen" else "Ausgabe buchen", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(state.budgetEntries, key = { it.id }) { entry ->
            val tint = if (entry.isIncome) Color(0xFF34D399) else Color(entry.category.colorHex)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF101726),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entry.dateLabel} · ${entry.category.label}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
                    }
                    Text(
                        text = (if (entry.isIncome) "+" else "-") + EverydayToolsEngine.formatEuro(entry.amountEuro),
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (entry.isIncome) Color(0xFF34D399) else Color(0xFFFCA5A5)
                    )
                    IconButton(
                        onClick = {
                            onUpdateState { cur -> cur.copy(budgetEntries = cur.budgetEntries.filterNot { it.id == entry.id }) }
                        }
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Löschen", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
