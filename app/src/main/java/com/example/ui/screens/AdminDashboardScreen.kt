package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.Product
import com.example.model.Promotion
import com.example.model.UiState
import com.example.ui.components.OrderStatusChip
import com.example.ui.components.formatCurrency
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSuccess

@Composable
fun AdminDashboardScreen(
    productsState: UiState<List<Product>>,
    ordersState: UiState<List<Order>>,
    promotionsState: UiState<List<Promotion>>,
    isBusy: Boolean,
    onSeedCatalog: () -> Unit,
    onSaveProduct: (Product, String?, () -> Unit) -> Unit,
    onUpdatePriceAndStock: (Product, Double, Long, Boolean, () -> Unit) -> Unit,
    onUpdateOrderStatus: (Order, OrderStatus, String?, String?) -> Unit,
    onSavePromotion: (Promotion, String?, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddProductDialog by remember { mutableStateOf(false) }
    var quickStockProduct by remember { mutableStateOf<Product?>(null) }
    var orderToUpdate by remember { mutableStateOf<Order?>(null) }
    var showPromoDialog by remember { mutableStateOf(false) }

    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val promos = (promotionsState as? UiState.Success)?.data.orEmpty()

    val lowStockCount = products.count { it.stockCount <= 5L }
    val pendingOrdersCount = orders.count {
        it.parsedStatus != OrderStatus.DELIVERED && it.parsedStatus != OrderStatus.CANCELLED
    }
    val totalRevenue = orders
        .filter { it.parsedStatus != OrderStatus.CANCELLED }
        .sumOf { it.totalAmount }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Admin Metrics Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Catalog",
                    value = "${products.size} models",
                    sub = if (lowStockCount > 0) "$lowStockCount low stock" else "Healthy stock",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Active Orders",
                    value = "$pendingOrdersCount open",
                    sub = "${orders.size} total",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Revenue",
                    value = formatCurrency(totalRevenue),
                    sub = "${promos.count { it.active }} live promos",
                    modifier = Modifier.weight(1f)
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Inventory") },
                    icon = { Icon(Icons.Rounded.Inventory2, contentDescription = null) },
                    modifier = Modifier.testTag("admin_tab_inventory")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Orders") },
                    icon = { Icon(Icons.Rounded.LocalShipping, contentDescription = null) },
                    modifier = Modifier.testTag("admin_tab_orders")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Promos") },
                    icon = { Icon(Icons.Rounded.Campaign, contentDescription = null) },
                    modifier = Modifier.testTag("admin_tab_promos")
                )
            }

            when (selectedTab) {
                0 -> AdminInventoryTab(
                    productsState = productsState,
                    isBusy = isBusy,
                    onSeedCatalog = onSeedCatalog,
                    onQuickEdit = { quickStockProduct = it },
                    onFullEdit = { editingProduct = it }
                )

                1 -> AdminOrdersTab(
                    ordersState = ordersState,
                    onManageOrder = { orderToUpdate = it }
                )

                2 -> AdminPromosTab(
                    promotionsState = promotionsState,
                    onTogglePromo = { promo ->
                        onSavePromotion(promo.copy(active = !promo.active), promo.id) {}
                    }
                )
            }
        }

        if (selectedTab == 0 || selectedTab == 2) {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) showAddProductDialog = true
                    else showPromoDialog = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag(if (selectedTab == 0) "admin_add_product_fab" else "admin_add_promo_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = if (selectedTab == 0) "Add new phone" else "Publish special discount"
                )
            }
        }
    }

    if (showAddProductDialog || editingProduct != null) {
        ProductEditorDialog(
            initial = editingProduct,
            isBusy = isBusy,
            onDismiss = {
                showAddProductDialog = false
                editingProduct = null
            },
            onSave = { product, existingId ->
                onSaveProduct(product, existingId) {
                    showAddProductDialog = false
                    editingProduct = null
                }
            }
        )
    }

    quickStockProduct?.let { product ->
        QuickPriceStockDialog(
            product = product,
            isBusy = isBusy,
            onDismiss = { quickStockProduct = null },
            onSave = { price, stock, active ->
                onUpdatePriceAndStock(product, price, stock, active) {
                    quickStockProduct = null
                }
            }
        )
    }

    orderToUpdate?.let { order ->
        OrderStatusDialog(
            order = order,
            isBusy = isBusy,
            onDismiss = { orderToUpdate = null },
            onUpdate = { status, tracking, note ->
                onUpdateOrderStatus(order, status, tracking, note)
                orderToUpdate = null
            }
        )
    }

    if (showPromoDialog) {
        CreatePromotionDialog(
            isBusy = isBusy,
            onDismiss = { showPromoDialog = false },
            onPublish = { promo ->
                onSavePromotion(promo, null) {
                    showPromoDialog = false
                }
            }
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AdminInventoryTab(
    productsState: UiState<List<Product>>,
    isBusy: Boolean,
    onSeedCatalog: () -> Unit,
    onQuickEdit: (Product) -> Unit,
    onFullEdit: (Product) -> Unit
) {
    when (productsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Text(productsState.message, color = MaterialTheme.colorScheme.error)
        }

        is UiState.Success -> {
            val products = productsState.data
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (products.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No inventory yet", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tap + to add your first phone or load our 6 starter flagship phones.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onSeedCatalog,
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("admin_seed_catalog_button")
                                ) {
                                    Text("Load Starter Inventory")
                                }
                            }
                        }
                    }
                } else {
                    items(products, key = { it.id }) { product ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${product.brand} • ${product.storageSpec}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = product.name,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        text = formatCurrency(product.price),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Stock: ${product.stockCount} • ${if (product.active) "Listed" else "Hidden"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            product.stockCount <= 0L -> CoralError
                                            product.stockCount <= 5L -> AmberGold
                                            else -> EmeraldSuccess
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onQuickEdit(product) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("quick_edit_${product.id}")
                                        ) {
                                            Text("Price / Stock")
                                        }
                                        TextButton(
                                            onClick = { onFullEdit(product) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit details", modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Edit")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOrdersTab(
    ordersState: UiState<List<Order>>,
    onManageOrder: (Order) -> Unit
) {
    when (ordersState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Text(ordersState.message, color = MaterialTheme.colorScheme.error)
        }

        is UiState.Success -> {
            val orders = ordersState.data
            if (orders.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Customer orders will appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(orders, key = { it.id }) { order ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Order #${order.id.take(6).uppercase()}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${order.customerName} (${order.customerEmail})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OrderStatusChip(status = order.parsedStatus)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${order.items.sumOf { it.quantity }} item(s) • Total ${formatCurrency(order.totalAmount)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = order.shippingAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { onManageOrder(order) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manage_order_${order.id}")
                                ) {
                                    Text("Update Status & Send Alert")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPromosTab(
    promotionsState: UiState<List<Promotion>>,
    onTogglePromo: (Promotion) -> Unit
) {
    when (promotionsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Text(promotionsState.message, color = MaterialTheme.colorScheme.error)
        }

        is UiState.Success -> {
            val promos = promotionsState.data
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (promos.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Tap + to launch a special discount event and alert shoppers.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(promos, key = { it.id }) { promo ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${promo.discountPercent}% OFF • ${promo.promoCode}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = promo.title,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${promo.subtitle} • Brand: ${promo.brandFilter}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = promo.active,
                                    onCheckedChange = { onTogglePromo(promo) }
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
private fun QuickPriceStockDialog(
    product: Product,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, Long, Boolean) -> Unit
) {
    var priceText by remember { mutableStateOf(product.price.toString()) }
    var stockText by remember { mutableStateOf(product.stockCount.toString()) }
    var active by remember { mutableStateOf(product.active) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it; error = null },
                    label = { Text("Price (USD)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.testTag("quick_price_input")
                )
                OutlinedTextField(
                    value = stockText,
                    onValueChange = { stockText = it; error = null },
                    label = { Text("Inventory Stock Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("quick_stock_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Visible in Shop Catalog", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val p = priceText.toDoubleOrNull()
                    val s = stockText.toLongOrNull()
                    if (p == null || p <= 0.0) error = "Enter a valid positive price."
                    else if (s == null || s < 0L) error = "Enter a valid stock count (0+)."
                    else onSave(p, s, active)
                },
                modifier = Modifier.testTag("save_quick_stock_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ProductEditorDialog(
    initial: Product?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Product, String?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var brand by remember { mutableStateOf(initial?.brand ?: "Apple") }
    var price by remember { mutableStateOf(initial?.price?.toString().orEmpty()) }
    var originalPrice by remember { mutableStateOf(initial?.originalPrice?.toString().orEmpty()) }
    var stock by remember { mutableStateOf(initial?.stockCount?.toString() ?: "10") }
    var storage by remember { mutableStateOf(initial?.storageSpec ?: "256GB") }
    var color by remember { mutableStateOf(initial?.colorSpec ?: "Obsidian") }
    var chipset by remember { mutableStateOf(initial?.chipsetSpec ?: "Snapdragon 8 Elite") }
    var display by remember { mutableStateOf(initial?.displaySpec ?: "6.7\" AMOLED 120Hz") }
    var camera by remember { mutableStateOf(initial?.cameraSpec ?: "50MP Triple Pro") }
    var battery by remember { mutableStateOf(initial?.batterySpec ?: "5000 mAh") }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var imageKey by remember { mutableStateOf(initial?.imageKey ?: "img_phone_pro") }
    var featured by remember { mutableStateOf(initial?.featured ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add New Phone" else "Edit ${initial.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Phone Model Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("add_product_name_input")
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it; error = null },
                    label = { Text("Brand (Apple, Samsung, Google...)") },
                    singleLine = true,
                    modifier = Modifier.testTag("add_product_brand_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it; error = null },
                        label = { Text("Price ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("add_product_price_input")
                    )
                    OutlinedTextField(
                        value = stock,
                        onValueChange = { stock = it; error = null },
                        label = { Text("Stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("add_product_stock_input")
                    )
                }
                OutlinedTextField(
                    value = originalPrice,
                    onValueChange = { originalPrice = it },
                    label = { Text("MSRP / Original Price (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = storage,
                        onValueChange = { storage = it },
                        label = { Text("Storage") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = color,
                        onValueChange = { color = it },
                        label = { Text("Finish") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = chipset,
                    onValueChange = { chipset = it },
                    label = { Text("Chipset") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = display,
                    onValueChange = { display = it },
                    label = { Text("Display") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = camera,
                    onValueChange = { camera = it },
                    label = { Text("Camera") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = battery,
                    onValueChange = { battery = it },
                    label = { Text("Battery") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.testTag("add_product_description_input")
                )
                Text("Studio Photo Style", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = imageKey == "img_phone_pro",
                        onClick = { imageKey = "img_phone_pro" },
                        label = { Text("Titanium Pro") }
                    )
                    FilterChip(
                        selected = imageKey == "img_phone_sleek",
                        onClick = { imageKey = "img_phone_sleek" },
                        label = { Text("Cobalt Glass") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Featured Flagship", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = featured, onCheckedChange = { featured = it })
                }
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val parsedPrice = price.toDoubleOrNull()
                    val parsedStock = stock.toLongOrNull()
                    val parsedOriginal = originalPrice.toDoubleOrNull() ?: parsedPrice ?: 0.0
                    when {
                        name.trim().length < 2 -> error = "Enter product name (min 2 chars)."
                        brand.trim().length < 2 -> error = "Enter brand name."
                        parsedPrice == null || parsedPrice <= 0.0 -> error = "Enter valid price."
                        parsedStock == null || parsedStock < 0L -> error = "Enter valid stock count."
                        description.trim().length < 5 -> error = "Enter description (min 5 chars)."
                        else -> {
                            onSave(
                                Product(
                                    name = name.trim(),
                                    brand = brand.trim(),
                                    price = parsedPrice,
                                    originalPrice = maxOf(parsedOriginal, parsedPrice),
                                    stockCount = parsedStock,
                                    storageSpec = storage.trim(),
                                    colorSpec = color.trim(),
                                    chipsetSpec = chipset.trim(),
                                    displaySpec = display.trim(),
                                    cameraSpec = camera.trim(),
                                    batterySpec = battery.trim(),
                                    description = description.trim(),
                                    imageKey = imageKey,
                                    featured = featured,
                                    active = initial?.active ?: true
                                ),
                                initial?.id
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("save_product_button")
            ) {
                Text(if (initial == null) "Add Phone" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun OrderStatusDialog(
    order: Order,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onUpdate: (OrderStatus, String?, String?) -> Unit
) {
    var selectedStatus by remember { mutableStateOf(order.parsedStatus) }
    var tracking by remember { mutableStateOf(order.trackingNumber.orEmpty()) }
    var note by remember { mutableStateOf(order.statusNote.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Order #${order.id.take(6).uppercase()}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Select Order Status", style = MaterialTheme.typography.labelLarge)
                OrderStatus.entries.forEach { status ->
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { selectedStatus = status },
                        label = { Text(status.label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = tracking,
                    onValueChange = { tracking = it },
                    label = { Text("Tracking Number (optional)") },
                    placeholder = { Text("AK-EXPRESS-9421") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Customer Alert Note") },
                    placeholder = { Text("Dispatched via Express Courier") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = { onUpdate(selectedStatus, tracking, note) },
                modifier = Modifier.testTag("confirm_order_status_button")
            ) {
                Text("Update & Notify")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreatePromotionDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPublish: (Promotion) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("15") }
    var brandFilter by remember { mutableStateOf("All") }
    var expiresLabel by remember { mutableStateOf("Ends Sunday") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Launch Special Discount Event") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("Event Title") },
                    placeholder = { Text("Weekend Flash Drop") },
                    singleLine = true,
                    modifier = Modifier.testTag("promo_title_input")
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it; error = null },
                    label = { Text("Offer Details") },
                    placeholder = { Text("Save 15% on flagship models") },
                    minLines = 2,
                    modifier = Modifier.testTag("promo_subtitle_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase(); error = null },
                        label = { Text("Promo Code") },
                        placeholder = { Text("AKFLASH15") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("promo_code_input")
                    )
                    OutlinedTextField(
                        value = discount,
                        onValueChange = { discount = it; error = null },
                        label = { Text("% Off") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
                OutlinedTextField(
                    value = brandFilter,
                    onValueChange = { brandFilter = it },
                    label = { Text("Target Brand (All or brand)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = expiresLabel,
                    onValueChange = { expiresLabel = it },
                    label = { Text("Validity Label") },
                    singleLine = true
                )
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val pct = discount.toLongOrNull()
                    when {
                        title.trim().length < 2 -> error = "Enter an event title."
                        subtitle.trim().length < 2 -> error = "Enter offer details."
                        code.trim().length < 3 -> error = "Promo code must be at least 3 chars."
                        pct == null || pct !in 1L..80L -> error = "Discount must be between 1% and 80%."
                        else -> onPublish(
                            Promotion(
                                title = title.trim(),
                                subtitle = subtitle.trim(),
                                promoCode = code.trim().uppercase(),
                                discountPercent = pct,
                                brandFilter = brandFilter.trim().ifBlank { "All" },
                                expiresLabel = expiresLabel.trim().ifBlank { "Limited Time" },
                                active = true
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("publish_promo_button")
            ) {
                Text("Publish & Alert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
