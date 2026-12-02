package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CartLine
import com.example.model.Product
import com.example.model.Promotion
import com.example.model.UserProfile
import com.example.ui.components.formatCurrency
import com.example.ui.components.resolveProductDrawable
import com.example.ui.theme.EmeraldSuccess
import kotlin.math.roundToInt

@Composable
fun CartCheckoutScreen(
    cartLines: List<CartLine>,
    userProfile: UserProfile?,
    promoCodeInput: String,
    activePromos: List<Promotion>,
    isBusy: Boolean,
    lastPlacedOrderId: String?,
    onPromoCodeChange: (String) -> Unit,
    onAdjustQuantity: (Product, Long) -> Unit,
    onRemoveLine: (String) -> Unit,
    onPlaceOrder: (address: String, phone: String, paymentMethod: String) -> Unit,
    onViewOrders: () -> Unit,
    onContinueShopping: () -> Unit,
    modifier: Modifier = Modifier
) {
    var address by remember { mutableStateOf(userProfile?.defaultAddress.orEmpty()) }
    var phone by remember { mutableStateOf(userProfile?.defaultPhone.orEmpty()) }
    var selectedPayment by remember { mutableStateOf("Visa •••• 4242") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userProfile) {
        val profile = userProfile ?: return@LaunchedEffect
        if (address.isBlank() && !profile.defaultAddress.isNullOrBlank()) {
            address = profile.defaultAddress
        }
        if (phone.isBlank() && !profile.defaultPhone.isNullOrBlank()) {
            phone = profile.defaultPhone
        }
    }

    val matchedPromo = remember(promoCodeInput, activePromos) {
        val clean = promoCodeInput.trim()
        if (clean.isBlank()) null
        else activePromos.firstOrNull { it.active && it.promoCode.equals(clean, ignoreCase = true) }
    }

    val subtotal = cartLines.sumOf { it.lineTotal }
    val eligibleBase = cartLines.sumOf { line ->
        if (matchedPromo != null &&
            (matchedPromo.brandFilter.equals("All", ignoreCase = true) ||
                matchedPromo.brandFilter.equals(line.product.brand, ignoreCase = true))
        ) line.lineTotal else 0.0
    }
    val discountAmount = if (matchedPromo != null && eligibleBase > 0.0) {
        (((eligibleBase * (matchedPromo.discountPercent / 100.0)) * 100.0).roundToInt()) / 100.0
    } else 0.0
    val total = (((subtotal - discountAmount) * 100.0).roundToInt()) / 100.0

    val paymentMethods = listOf(
        "Visa •••• 4242",
        "Mastercard •••• 8810",
        "Cash on Delivery"
    )

    if (cartLines.isEmpty()) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                if (lastPlacedOrderId != null) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Order Confirmed!",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Order #${lastPlacedOrderId.take(6).uppercase()} is placed and inventory has been reserved.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                onClick = onViewOrders,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("track_placed_order_button")
                            ) {
                                Text("Track Order Status")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onContinueShopping,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Continue Shopping")
                            }
                        }
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_box_1796197650792),
                                contentDescription = "Empty cart illustration",
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Your Cart is Empty", style = MaterialTheme.typography.titleLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Browse our flagship mobile catalog to add phones and apply special promo codes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onContinueShopping,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("empty_cart_browse_button")
                            ) {
                                Icon(Icons.Rounded.ShoppingBag, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Browse Smartphones")
                            }
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "cart_header") {
            Text("Your Shopping Bag", style = MaterialTheme.typography.headlineSmall)
        }

        items(cartLines, key = { it.product.id }) { line ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = resolveProductDrawable(line.product.imageKey)),
                        contentDescription = line.product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${line.product.brand} • ${line.product.storageSpec}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = line.product.name,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = formatCurrency(line.product.price),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onAdjustQuantity(line.product, -1L) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                            }
                            Text(
                                text = line.cartItem.quantity.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { onAdjustQuantity(line.product, 1L) },
                                enabled = line.cartItem.quantity < line.product.stockCount,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                            }
                        }
                        IconButton(
                            onClick = { onRemoveLine(line.product.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove item",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Promo Code Section
        item(key = "promo_section") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Promotional Code", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = promoCodeInput,
                        onValueChange = onPromoCodeChange,
                        placeholder = { Text("Enter promo code (e.g. AKLAUNCH10)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_promo_input")
                    )
                    if (promoCodeInput.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        if (matchedPromo != null) {
                            Text(
                                text = "Applied: ${matchedPromo.title} (${matchedPromo.discountPercent}% off ${matchedPromo.brandFilter})",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSuccess,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = "No active promotion matches \"$promoCodeInput\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Shipping & Payment Form
        item(key = "shipping_payment") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Delivery & Secure Payment", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = address,
                        onValueChange = {
                            address = it
                            validationError = null
                        },
                        label = { Text("Shipping Address") },
                        placeholder = { Text("Street, City, Postal Code") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_address_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = {
                            phone = it
                            validationError = null
                        },
                        label = { Text("Contact Phone") },
                        placeholder = { Text("+1 555 010 9988") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_phone_input")
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Payment Method", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        paymentMethods.forEach { method ->
                            FilterChip(
                                selected = selectedPayment == method,
                                onClick = { selectedPayment = method },
                                label = { Text(method, maxLines = 1) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    if (validationError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Order Summary & Checkout CTA
        item(key = "order_summary") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    SummaryRow("Subtotal", formatCurrency(subtotal))
                    if (discountAmount > 0.0) {
                        SummaryRow("Promo Discount", "-${formatCurrency(discountAmount)}")
                    }
                    SummaryRow("Insured Express Shipping", "FREE")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = formatCurrency(total),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            when {
                                address.trim().length < 5 -> validationError = "Please enter a full shipping address."
                                phone.trim().length < 5 -> validationError = "Please enter a valid contact phone number."
                                else -> {
                                    validationError = null
                                    onPlaceOrder(address, phone, selectedPayment)
                                }
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("place_order_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Verifying Stock & Placing Order...")
                        } else {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Secure Checkout • ${formatCurrency(total)}",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
