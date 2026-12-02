package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val name: String = "",
    val brand: String = "",
    val price: Double = 0.0,
    val originalPrice: Double = 0.0,
    val stockCount: Long = 0L,
    val storageSpec: String = "",
    val colorSpec: String = "",
    val chipsetSpec: String = "",
    val displaySpec: String = "",
    val cameraSpec: String = "",
    val batterySpec: String = "",
    val description: String = "",
    val imageKey: String = "img_phone_pro",
    val featured: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val quantity: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderItem(
    val productId: String = "",
    val productName: String = "",
    val brand: String = "",
    val unitPrice: Double = 0.0,
    val quantity: Long = 1L,
    val imageKey: String = "img_phone_pro"
)

enum class OrderStatus(val label: String, val stepIndex: Int) {
    PLACED("Order Placed", 0),
    CONFIRMED("Confirmed", 1),
    PACKED("Packed", 2),
    SHIPPED("Shipped", 3),
    DELIVERED("Delivered", 4),
    CANCELLED("Cancelled", -1);

    companion object {
        fun fromRaw(raw: String): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PLACED
    }
}

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val shippingAddress: String = "",
    val contactPhone: String = "",
    val paymentSummary: String = "",
    val items: List<OrderItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val promoCode: String? = null,
    val totalAmount: Double = 0.0,
    val status: String = OrderStatus.PLACED.name,
    val trackingNumber: String? = null,
    val statusNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: OrderStatus
        get() = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Promotion(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val promoCode: String = "",
    val discountPercent: Long = 10L,
    val brandFilter: String = "All",
    val expiresLabel: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "ORDER_STATUS",
    val orderId: String? = null,
    val promoCode: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val defaultAddress: String? = null,
    val defaultPhone: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CartLine(
    val cartItem: CartItem,
    val product: Product
) {
    val lineTotal: Double
        get() = product.price * cartItem.quantity
}
