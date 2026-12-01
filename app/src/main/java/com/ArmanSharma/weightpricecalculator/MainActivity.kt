package com.ArmanSharma.weightpricecalculator

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ArmanSharma.weightpricecalculator.ui.theme.WeightPriceCalculatorTheme
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.round

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WeightPriceCalculatorTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainAppScaffold()
                }
            }
        }
    }
}

// ---------------------------------------------------------
// DATA MODELS & PERSISTENCE
// ---------------------------------------------------------
enum class UnitType(val displayName: String, val baseUnit: String, val subUnit: String) {
    WEIGHT("Weight", "kg", "g"),
    VOLUME("Volume", "L", "mL"),
    PACKET("Packets", "pack", "pack"),
    PIECE("Pieces", "pc", "pc"),
    DOZEN("Dozen", "doz", "pcs")
}

data class RateBasis(val label: String, val unitType: UnitType, val normalizedFactor: Double)

val RATE_BASIS_OPTIONS = listOf(
    RateBasis("per 10 g", UnitType.WEIGHT, 10.0),
    RateBasis("per 50 g", UnitType.WEIGHT, 50.0),
    RateBasis("per 100 g", UnitType.WEIGHT, 100.0),
    RateBasis("per 250 g", UnitType.WEIGHT, 250.0),
    RateBasis("per 500 g", UnitType.WEIGHT, 500.0),
    RateBasis("per 1 kg", UnitType.WEIGHT, 1000.0),
    RateBasis("per 100 mL", UnitType.VOLUME, 100.0),
    RateBasis("per 250 mL", UnitType.VOLUME, 250.0),
    RateBasis("per 500 mL", UnitType.VOLUME, 500.0),
    RateBasis("per 1 L", UnitType.VOLUME, 1000.0),
    RateBasis("per 1 Packet", UnitType.PACKET, 1.0),
    RateBasis("per 1 Piece", UnitType.PIECE, 1.0),
    RateBasis("per 1 Dozen", UnitType.DOZEN, 12.0)
)

data class CategoryMeta(val name: String, val defaultBasis: RateBasis)

val CATEGORY_LIST = listOf(
    CategoryMeta("Vegetables", RATE_BASIS_OPTIONS[5]), // kg
    CategoryMeta("Fruits", RATE_BASIS_OPTIONS[5]),     // kg
    CategoryMeta("Dairy", RATE_BASIS_OPTIONS[3]),      // 250g
    CategoryMeta("Groceries", RATE_BASIS_OPTIONS[2]),  // 100g
    CategoryMeta("Beverages", RATE_BASIS_OPTIONS[9]),  // 1L
    CategoryMeta("Other", RATE_BASIS_OPTIONS[10])      // Packet
)

data class CartItem(val id: Long = System.currentTimeMillis(), val name: String, val category: String, val details: String, val unitCost: Double, val quantity: Int = 1) {
    val totalCost: Double get() = unitCost * quantity
}

data class PurchaseHistoryRecord(
    val timestamp: Long, val formattedDate: String, val grandTotal: Double, val categoryBreakdownJson: String, val itemsSummary: String
)

object BasketStorage {
    fun saveBasket(context: Context, items: List<CartItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("name", item.name); put("category", item.category)
                put("details", item.details); put("unitCost", item.unitCost); put("quantity", item.quantity)
            })
        }
        context.getSharedPreferences("smart_basket_prefs", Context.MODE_PRIVATE).edit().putString("active_cart_list", array.toString()).apply()
    }
    fun loadBasket(context: Context): List<CartItem> {
        val json = context.getSharedPreferences("smart_basket_prefs", Context.MODE_PRIVATE).getString("active_cart_list", null) ?: return emptyList()
        val list = mutableListOf<CartItem>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(CartItem(obj.optLong("id"), obj.getString("name"), obj.optString("category", "Other"), obj.getString("details"), obj.optDouble("unitCost"), obj.optInt("quantity", 1)))
            }
        } catch (_: Exception) {}
        return list
    }
    fun saveHistory(context: Context, records: List<PurchaseHistoryRecord>) {
        val array = JSONArray()
        records.forEach { record ->
            array.put(JSONObject().apply {
                put("timestamp", record.timestamp); put("formattedDate", record.formattedDate)
                put("grandTotal", record.grandTotal); put("categoryBreakdownJson", record.categoryBreakdownJson)
                put("itemsSummary", record.itemsSummary)
            })
        }
        context.getSharedPreferences("smart_basket_prefs", Context.MODE_PRIVATE).edit().putString("past_purchase_history", array.toString()).apply()
    }
    fun loadHistory(context: Context): List<PurchaseHistoryRecord> {
        val json = context.getSharedPreferences("smart_basket_prefs", Context.MODE_PRIVATE).getString("past_purchase_history", null) ?: return emptyList()
        val list = mutableListOf<PurchaseHistoryRecord>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(PurchaseHistoryRecord(obj.getLong("timestamp"), obj.getString("formattedDate"), obj.getDouble("grandTotal"), obj.optString("categoryBreakdownJson", "{}"), obj.getString("itemsSummary")))
            }
        } catch (_: Exception) {}
        return list
    }
}

fun formatNum(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else (round(value * 100.0) / 100.0).toString().removeSuffix(".0")
}

// ---------------------------------------------------------
// MAIN UI TABS
// ---------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold() {
    var activeTab by remember { mutableIntStateOf(0) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Smart Market Basket", fontWeight = FontWeight.Bold) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer, titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer)) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Calculator") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Deal Finder") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("History") })
            }
            when (activeTab) {
                0 -> CalculatorScreen()
                1 -> DealComparisonScreen()
                2 -> HistoryScreen()
            }
        }
    }
}

// ---------------------------------------------------------
// 1. CALCULATOR SCREEN
// ---------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen() {
    val context = LocalContext.current
    var catExpanded by remember { mutableStateOf(false) }
    var rateExpanded by remember { mutableStateOf(false) }

    var currentCategory by remember { mutableStateOf(CATEGORY_LIST[0]) }
    var selectedBasis by remember { mutableStateOf(currentCategory.defaultBasis) }
    var priceToUnitsMode by remember { mutableStateOf(false) }

    var userEntryUnitIsBase by remember { mutableStateOf(selectedBasis.normalizedFactor >= 1000.0) }
    LaunchedEffect(selectedBasis) { userEntryUnitIsBase = selectedBasis.normalizedFactor >= 1000.0 }

    var itemName by remember { mutableStateOf("") }
    var quotedRate by remember { mutableStateOf("") }
    var userEntry by remember { mutableStateOf("") }

    val cartList = remember { mutableStateListOf<CartItem>().apply { addAll(BasketStorage.loadBasket(context)) } }
    fun persistCart() = BasketStorage.saveBasket(context, cartList)
    val grandTotal = cartList.sumOf { it.totalCost }

    // State for Editing Items
    var editingItem by remember { mutableStateOf<CartItem?>(null) }

    // Edit Item Dialog
    if (editingItem != null) {
        var editName by remember { mutableStateOf(editingItem!!.name) }
        var editPrice by remember { mutableStateOf(formatNum(editingItem!!.unitCost)) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Edit Item", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Item Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPrice,
                        onValueChange = { editPrice = it },
                        label = { Text("Total Price (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newPrice = editPrice.toDoubleOrNull() ?: editingItem!!.unitCost
                    val index = cartList.indexOfFirst { it.id == editingItem!!.id }
                    if (index != -1) {
                        cartList[index] = editingItem!!.copy(name = editName, unitCost = newPrice)
                        persistCart()
                    }
                    editingItem = null
                }) { Text("Save Changes") }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("Cancel") }
            }
        )
    }

    val isBasisBaseUnit = selectedBasis.normalizedFactor >= 1000.0
    val calculationResult = remember(quotedRate, userEntry, priceToUnitsMode, selectedBasis, userEntryUnitIsBase) {
        val rate = quotedRate.toDoubleOrNull()
        val entry = userEntry.toDoubleOrNull()

        if (rate != null && entry != null && rate > 0 && entry > 0) {
            when (selectedBasis.unitType) {
                UnitType.WEIGHT, UnitType.VOLUME -> {
                    val ratePerSmallUnit = rate / selectedBasis.normalizedFactor
                    if (priceToUnitsMode) {
                        val totalSmallUnits = entry / ratePerSmallUnit
                        val display = if (totalSmallUnits >= 1000) "${formatNum(totalSmallUnits / 1000)} ${selectedBasis.unitType.baseUnit}" else "${formatNum(totalSmallUnits)} ${selectedBasis.unitType.subUnit}"
                        Triple(display, entry, display)
                    } else {
                        val actualSmallUnits = if (userEntryUnitIsBase) entry * 1000.0 else entry
                        val cost = actualSmallUnits * ratePerSmallUnit
                        val display = "₹${formatNum(cost)}"
                        val qtyLabel = if (userEntryUnitIsBase) "${formatNum(entry)} ${selectedBasis.unitType.baseUnit}" else "${formatNum(entry)} ${selectedBasis.unitType.subUnit}"
                        Triple(display, cost, qtyLabel)
                    }
                }
                UnitType.PACKET, UnitType.PIECE -> {
                    val cost = rate * entry; val display = "₹${formatNum(cost)}"; val label = "${formatNum(entry)} ${selectedBasis.unitType.baseUnit}"
                    Triple(display, cost, label)
                }
                UnitType.DOZEN -> {
                    val cost = entry * (rate / 12.0); val display = "₹${formatNum(cost)}"; val label = "${formatNum(entry)} pcs"
                    Triple(display, cost, label)
                }
            }
        } else null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp).padding(bottom = if (cartList.isNotEmpty()) 90.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = !catExpanded }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(readOnly = true, value = currentCategory.name, onValueChange = {}, label = { Text("Category") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) }, modifier = Modifier.menuAnchor(), colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors())
                        ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            CATEGORY_LIST.forEach { cat ->
                                DropdownMenuItem(text = { Text(cat.name) }, onClick = { currentCategory = cat; selectedBasis = cat.defaultBasis; catExpanded = false })
                            }
                        }
                    }
                    ExposedDropdownMenuBox(expanded = rateExpanded, onExpandedChange = { rateExpanded = !rateExpanded }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(readOnly = true, value = selectedBasis.label, onValueChange = {}, label = { Text("Quoted Rate For") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = rateExpanded) }, modifier = Modifier.menuAnchor(), colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors())
                        ExposedDropdownMenu(expanded = rateExpanded, onDismissRequest = { rateExpanded = false }) {
                            RATE_BASIS_OPTIONS.forEach { basis ->
                                DropdownMenuItem(text = { Text(basis.label) }, onClick = { selectedBasis = basis; rateExpanded = false })
                            }
                        }
                    }
                }
            }

            if (selectedBasis.unitType == UnitType.WEIGHT || selectedBasis.unitType == UnitType.VOLUME) {
                item {
                    val modeName = selectedBasis.unitType.displayName
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!priceToUnitsMode) {
                            Button(onClick = { }, modifier = Modifier.weight(1f)) { Text("$modeName → ₹") }
                            OutlinedButton(onClick = { priceToUnitsMode = true; userEntry = "" }, modifier = Modifier.weight(1f)) { Text("₹ → $modeName") }
                        } else {
                            OutlinedButton(onClick = { priceToUnitsMode = false; userEntry = "" }, modifier = Modifier.weight(1f)) { Text("$modeName → ₹") }
                            Button(onClick = { }, modifier = Modifier.weight(1f)) { Text("₹ → $modeName") }
                        }
                    }
                }
            }

            // REBALANCED 50/50 WIDTH FOR NAME & PRICE
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text("Item Name (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = quotedRate,
                        onValueChange = { quotedRate = it },
                        label = { Text("Price (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            item {
                val isWeightVolume = selectedBasis.unitType == UnitType.WEIGHT || selectedBasis.unitType == UnitType.VOLUME
                val activeInputUnit = if (userEntryUnitIsBase) selectedBasis.unitType.baseUnit else selectedBasis.unitType.subUnit
                val inputLabel = if (!isWeightVolume) "Total Quantity" else if (priceToUnitsMode) "Money you want to spend (₹)" else "Quantity needed"

                OutlinedTextField(
                    value = userEntry,
                    onValueChange = { userEntry = it },
                    label = { Text(inputLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        if (!priceToUnitsMode && isWeightVolume) {
                            TextButton(onClick = { userEntryUnitIsBase = !userEntryUnitIsBase }) {
                                Text(activeInputUnit, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
                            }
                        }
                    }
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedBasis.unitType == UnitType.WEIGHT || selectedBasis.unitType == UnitType.VOLUME) {
                        if (priceToUnitsMode) {
                            items(listOf("10", "20", "50", "100", "200", "500")) { amt ->
                                FilledTonalButton(onClick = { userEntry = amt }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) { Text("₹$amt") }
                            }
                        } else {
                            val presets = if (userEntryUnitIsBase) listOf("0.25", "0.5", "1", "1.5", "2", "5") else listOf("50", "100", "200", "250", "500")
                            val activeUnit = if (userEntryUnitIsBase) selectedBasis.unitType.baseUnit else selectedBasis.unitType.subUnit
                            items(presets) { p ->
                                FilledTonalButton(onClick = { userEntry = p }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) { Text("$p $activeUnit") }
                            }
                        }
                    } else {
                        items(listOf("1", "2", "3", "4", "5", "6", "10", "12")) { c ->
                            FilledTonalButton(onClick = { userEntry = c }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) { Text("$c") }
                        }
                    }
                }
            }

            calculationResult?.let { (displayResult, numericCost, qtyLabel) ->
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = if (priceToUnitsMode && (selectedBasis.unitType == UnitType.WEIGHT || selectedBasis.unitType == UnitType.VOLUME)) "YOU WILL GET" else "TOTAL PRICE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = displayResult, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = {
                                cartList.add(0, CartItem(name = itemName.ifBlank { "Item" }, category = currentCategory.name, details = "Rate: ₹$quotedRate (${selectedBasis.label}) | Qty: $qtyLabel", unitCost = numericCost))
                                persistCart()
                                itemName = ""; userEntry = ""
                            }) { Text("+ Add to Basket") }
                        }
                    }
                }
            }

            if (cartList.isNotEmpty()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active Basket", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        TextButton(onClick = { cartList.clear(); persistCart() }) { Text("Clear All", color = MaterialTheme.colorScheme.error) }
                    }
                }
                items(cartList, key = { it.id }) { item ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row { Text(item.name, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("  (${item.category})", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline) }
                                Text(item.details, style = MaterialTheme.typography.bodySmall)
                                Text(text = "₹${formatNum(item.totalCost)}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val idx = cartList.indexOf(item)
                                        if (idx != -1) {
                                            if (item.quantity > 1) cartList[idx] = item.copy(quantity = item.quantity - 1)
                                            else cartList.removeAt(idx)
                                            persistCart()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(36.dp).width(36.dp)
                                ) { Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                                Text(text = "${item.quantity}", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))

                                OutlinedButton(
                                    onClick = {
                                        val idx = cartList.indexOf(item)
                                        if (idx != -1) { cartList[idx] = item.copy(quantity = item.quantity + 1); persistCart() }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(36.dp).width(36.dp)
                                ) { Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                                TextButton(
                                    onClick = { editingItem = item },
                                    modifier = Modifier.padding(start = 4.dp)
                                ) { Text("✎", fontSize = 20.sp, color = MaterialTheme.colorScheme.primary) }

                                TextButton(onClick = { cartList.remove(item); persistCart() }) {
                                    Text("✕", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (cartList.isNotEmpty()) {
            Surface(tonalElevation = 10.dp, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(text = "Total (${cartList.size} items)", style = MaterialTheme.typography.bodySmall)
                        Text(text = "₹${formatNum(grandTotal)}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            val catBreakdown = JSONObject()
                            cartList.groupBy { it.category }.forEach { (cat, list) -> catBreakdown.put(cat, list.sumOf { it.totalCost }) }
                            val summary = cartList.joinToString("\n") { "• ${it.quantity}x ${it.name} (${it.category}): ₹${formatNum(it.totalCost)}" }
                            val record = PurchaseHistoryRecord(System.currentTimeMillis(), SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()), grandTotal, catBreakdown.toString(), summary)
                            val history = BasketStorage.loadHistory(context).toMutableList()
                            history.add(0, record); BasketStorage.saveHistory(context, history)
                            cartList.clear(); persistCart()
                        }, colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)) { Text("Checkout") }

                        Button(onClick = {
                            val receipt = buildString {
                                appendLine("🛒 *Smart Market Basket*")
                                appendLine("─────────────────")
                                cartList.forEach { item ->
                                    val qtyPrefix = if (item.quantity > 1) "${item.quantity}x " else ""
                                    appendLine("• *${qtyPrefix}${item.name}* [${item.category}]: ₹${formatNum(item.totalCost)}")
                                    appendLine("  ${item.details}")
                                }
                                appendLine("─────────────────")
                                appendLine("💰 *Grand Total: ₹${formatNum(grandTotal)}*")
                            }
                            val shareIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, receipt)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Bill"))
                        }) { Text("Share") }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------
// 2. DEAL FINDER
// ---------------------------------------------------------
data class DealUnit(val label: String, val inputLabel: String, val outputSuffix: String, val factor: Double)
val DEAL_UNIT_OPTIONS = listOf(
    DealUnit("kg", "Weight (kg)", "/kg", 1.0),
    DealUnit("g", "Weight (g)", "/kg", 1000.0),
    DealUnit("L", "Volume (L)", "/L", 1.0),
    DealUnit("mL", "Volume (mL)", "/L", 1000.0),
    DealUnit("Pieces", "Pieces", "/pc", 1.0),
    DealUnit("Packets", "Packets", "/pack", 1.0)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DealComparisonScreen() {
    var expanded by remember { mutableStateOf(false) }
    var selectedUnit by remember { mutableStateOf(DEAL_UNIT_OPTIONS[1]) }
    var wA by remember { mutableStateOf("") }; var pA by remember { mutableStateOf("") }
    var wB by remember { mutableStateOf("") }; var pB by remember { mutableStateOf("") }

    val comparison = remember(wA, pA, wB, pB, selectedUnit) {
        val wa = wA.toDoubleOrNull(); val pa = pA.toDoubleOrNull(); val wb = wB.toDoubleOrNull(); val pb = pB.toDoubleOrNull()
        if (wa != null && pa != null && wb != null && pb != null && wa > 0 && pa > 0 && wb > 0 && pb > 0) {
            val rA = (pa / wa) * selectedUnit.factor; val rB = (pb / wb) * selectedUnit.factor
            val diff = if (rA < rB) ((rB - rA) / rB) * 100 else if (rB < rA) ((rA - rB) / rA) * 100 else 0.0
            val win = if (rA < rB) "Pack A is Cheaper!" else if (rB < rA) "Pack B is Cheaper!" else "Same Price!"
            Triple(win, rA, rB to diff)
        } else null
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(readOnly = true, value = "Comparing in: ${selectedUnit.label}", onValueChange = {}, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors())
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DEAL_UNIT_OPTIONS.forEach { u -> DropdownMenuItem(text = { Text(u.label) }, onClick = { selectedUnit = u; expanded = false }) }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pack A", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom=4.dp))
                        OutlinedTextField(value = wA, onValueChange = { wA = it }, label = { Text(selectedUnit.inputLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(value = pA, onValueChange = { pA = it }, label = { Text("Price (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pack B", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom=4.dp))
                        OutlinedTextField(value = wB, onValueChange = { wB = it }, label = { Text(selectedUnit.inputLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(value = pB, onValueChange = { pB = it }, label = { Text("Price (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        comparison?.let { (win, rA, bData) ->
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(modifier = Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(win, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (bData.second > 0.0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("You save ${formatNum(bData.second)}%", fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Text("Pack A: ₹${formatNum(rA)}${selectedUnit.outputSuffix}")
                            Text("Pack B: ₹${formatNum(bData.first)}${selectedUnit.outputSuffix}")
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------
// 3. HISTORY SCREEN
// ---------------------------------------------------------
@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    var historyList by remember { mutableStateOf(BasketStorage.loadHistory(context)) }

    if (historyList.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No past purchase records found.", color = MaterialTheme.colorScheme.outline) }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Past Purchases (${historyList.size})", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    TextButton(onClick = { BasketStorage.saveHistory(context, emptyList()); historyList = emptyList() }) { Text("Clear All", color = MaterialTheme.colorScheme.error) }
                }
            }
            items(historyList, key = { it.timestamp }) { record ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(record.formattedDate, style = MaterialTheme.typography.labelSmall)
                            Text(text = "₹${formatNum(record.grandTotal)}", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Category Breakdown:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        val breakdownObj = try { JSONObject(record.categoryBreakdownJson) } catch (_: Exception) { JSONObject() }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val keys = breakdownObj.keys().asSequence().toList()
                            items(keys) { key ->
                                val amount = breakdownObj.optDouble(key, 0.0)
                                AssistChip(onClick = {}, label = { Text("$key: ₹${formatNum(amount)}") })
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Divider()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(record.itemsSummary, style = MaterialTheme.typography.bodySmall)

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(
                                onClick = {
                                    val receipt = buildString {
                                        appendLine("🛒 *Smart Market Basket Receipt*")
                                        appendLine("📅 *Date:* ${record.formattedDate}")
                                        appendLine("─────────────────")
                                        appendLine(record.itemsSummary)
                                        appendLine("─────────────────")
                                        appendLine("💰 *Grand Total: ₹${formatNum(record.grandTotal)}*")
                                    }
                                    val shareIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, receipt)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Receipt"))
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Share Receipt", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}