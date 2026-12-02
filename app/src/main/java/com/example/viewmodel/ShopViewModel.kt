package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ShopRepository
import com.example.model.AppNotification
import com.example.model.CartItem
import com.example.model.CartLine
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.Product
import com.example.model.Promotion
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.notifications.ShopNotificationManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveAlert(
    val id: String,
    val title: String,
    val body: String,
    val isPromo: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModel(
    private val repository: ShopRepository,
    private val notificationManager: ShopNotificationManager,
    val currentUserId: String,
    val currentUserEmail: String?,
    val currentUserName: String?,
    val isEmailVerified: Boolean
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(tag: String, fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "$tag error", rootError)
                emit(UiState.Error(rootError.message ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val isAdmin: StateFlow<Boolean> =
        repository.observeIsAdmin(currentUserId, currentUserEmail, isEmailVerified)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = isEmailVerified &&
                    currentUserEmail.equals(ShopRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
            )

    val userProfile: StateFlow<UserProfile?> =
        repository.observeUserProfile(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Profile error", firestoreError ?: error)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeActiveProducts()
            .toUiState("Catalog", "Unable to load phone catalog")

    val cartItemsState: StateFlow<UiState<List<CartItem>>> =
        repository.observeCart(currentUserId)
            .toUiState("Cart", "Unable to load cart")

    val cartLines: StateFlow<List<CartLine>> =
        combine(productsState, cartItemsState) { prodState, cartState ->
            val products = (prodState as? UiState.Success)?.data ?: emptyList()
            val cartItems = (cartState as? UiState.Success)?.data ?: emptyList()
            val productMap = products.associateBy { it.id }
            cartItems.mapNotNull { item ->
                val product = productMap[item.productId]
                if (product != null) CartLine(item, product) else null
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val cartItemCount: StateFlow<Int> =
        cartLines.map { lines -> lines.sumOf { it.cartItem.quantity.toInt() } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val myOrdersState: StateFlow<UiState<List<Order>>> =
        repository.observeMyOrders(currentUserId)
            .toUiState("MyOrders", "Unable to load orders")

    val activePromotionsState: StateFlow<UiState<List<Promotion>>> =
        repository.observeActivePromotions()
            .toUiState("Promotions", "Unable to load promotions")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId)
            .toUiState("Notifications", "Unable to load alerts")

    val unreadNotificationCount: StateFlow<Int> =
        notificationsState.map { state ->
            (state as? UiState.Success)?.data?.count { !it.read } ?: 0
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val adminProductsState: StateFlow<UiState<List<Product>>> =
        isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllProductsForAdmin().map<List<Product>, UiState<List<Product>>> {
                    UiState.Success(it)
                }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load admin inventory"))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val adminOrdersState: StateFlow<UiState<List<Order>>> =
        isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllOrdersForAdmin().map<List<Order>, UiState<List<Order>>> {
                    UiState.Success(it)
                }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load store orders"))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val adminPromotionsState: StateFlow<UiState<List<Promotion>>> =
        isAdmin.flatMapLatest { admin ->
            if (admin) {
                repository.observeAllPromotionsForAdmin().map<List<Promotion>, UiState<List<Promotion>>> {
                    UiState.Success(it)
                }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load campaigns"))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private val _selectedBrand = MutableStateFlow("All")
    val selectedBrand: StateFlow<String> = _selectedBrand.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _promoCodeInput = MutableStateFlow("")
    val promoCodeInput: StateFlow<String> = _promoCodeInput.asStateFlow()

    private val _liveAlert = MutableStateFlow<LiveAlert?>(null)
    val liveAlert: StateFlow<LiveAlert?> = _liveAlert.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastPlacedOrderId = MutableStateFlow<String?>(null)
    val lastPlacedOrderId: StateFlow<String?> = _lastPlacedOrderId.asStateFlow()

    private var knownOrderStatuses: MutableMap<String, String>? = null
    private var knownPromoIds: MutableSet<String>? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserName ?: "A&K Shopper",
                email = currentUserEmail ?: "shopper@akmobile.shop"
            )
        }
        startRealTimeNotificationWatchers()
    }

    private fun startRealTimeNotificationWatchers() {
        viewModelScope.launch {
            myOrdersState.collect { state ->
                val orders = (state as? UiState.Success)?.data ?: return@collect
                val previous = knownOrderStatuses
                if (previous == null) {
                    knownOrderStatuses = orders.associate { it.id to it.status }.toMutableMap()
                } else {
                    orders.forEach { order ->
                        val prevStatus = previous[order.id]
                        if (prevStatus != null && prevStatus != order.status) {
                            val title = "Order #${order.id.take(6).uppercase()}: ${order.parsedStatus.label}"
                            val body = order.statusNote?.takeIf { it.isNotBlank() }
                                ?: "Status updated to ${order.parsedStatus.label}."
                            notificationManager.showOrderAlert(order.id, title, body)
                            _liveAlert.value = LiveAlert(order.id, title, body, isPromo = false)
                        }
                        previous[order.id] = order.status
                    }
                }
            }
        }

        viewModelScope.launch {
            activePromotionsState.collect { state ->
                val promos = (state as? UiState.Success)?.data ?: return@collect
                val previous = knownPromoIds
                if (previous == null) {
                    knownPromoIds = promos.map { it.id }.toMutableSet()
                    promos.forEach { promo ->
                        repository.recordPromoNotificationIfNew(currentUserId, promo)
                    }
                } else {
                    promos.forEach { promo ->
                        if (previous.add(promo.id)) {
                            val title = "Special Discount: ${promo.discountPercent}% OFF (${promo.promoCode})"
                            val body = "${promo.title} — ${promo.subtitle}"
                            notificationManager.showPromoAlert(promo.id, title, body)
                            _liveAlert.value = LiveAlert(promo.id, title, body, isPromo = true)
                            repository.recordPromoNotificationIfNew(currentUserId, promo)
                        }
                    }
                }
            }
        }
    }

    fun selectBrand(brand: String) {
        _selectedBrand.value = brand
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updatePromoCodeInput(code: String) {
        _promoCodeInput.value = code.uppercase()
    }

    fun dismissLiveAlert() {
        _liveAlert.value = null
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun clearLastPlacedOrder() {
        _lastPlacedOrderId.value = null
    }

    fun addToCart(product: Product, delta: Long = 1L) {
        viewModelScope.launch {
            val result = repository.addToCart(currentUserId, product.id, delta, product.stockCount)
            result.onSuccess {
                if (delta > 0) {
                    _actionMessage.value = "${product.name} added to cart"
                }
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Could not update cart"
            }
        }
    }

    fun removeFromCart(productId: String) {
        viewModelScope.launch {
            repository.removeFromCart(currentUserId, productId)
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Could not remove item"
                }
        }
    }

    fun findMatchingPromotion(code: String): Promotion? {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) return null
        val promos = (activePromotionsState.value as? UiState.Success)?.data ?: return null
        return promos.firstOrNull { it.active && it.promoCode.equals(clean, ignoreCase = true) }
    }

    fun placeOrder(
        shippingAddress: String,
        contactPhone: String,
        paymentSummary: String,
        onOrderSuccess: (String) -> Unit
    ) {
        val lines = cartLines.value
        if (lines.isEmpty()) {
            _actionMessage.value = "Your cart is empty."
            return
        }
        val promo = findMatchingPromotion(_promoCodeInput.value)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.placeOrderSecurely(
                uid = currentUserId,
                customerName = currentUserName ?: "A&K Shopper",
                customerEmail = currentUserEmail ?: "shopper@akmobile.shop",
                shippingAddress = shippingAddress,
                contactPhone = contactPhone,
                paymentSummary = paymentSummary,
                cartLines = lines,
                appliedPromo = promo
            )
            _isBusy.value = false
            result.onSuccess { orderId ->
                _promoCodeInput.value = ""
                _lastPlacedOrderId.value = orderId
                notificationManager.showOrderAlert(
                    orderId = orderId,
                    title = "Order Placed (#${orderId.take(6).uppercase()})",
                    body = "Your order is confirmed and queued for dispatch."
                )
                onOrderSuccess(orderId)
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "Checkout failed. Please review your details."
            }
        }
    }

    fun cancelOrder(orderId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.cancelMyOrder(orderId)
                .onSuccess {
                    _actionMessage.value = "Order cancelled"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Unable to cancel order"
                }
            _isBusy.value = false
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(currentUserId, notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val list = (notificationsState.value as? UiState.Success)?.data ?: return
        val unreadIds = list.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllNotificationsRead(currentUserId, unreadIds)
        }
    }

    // --- ADMIN OPERATIONS ---
    fun seedStarterCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.seedInitialCatalog()
                .onSuccess {
                    _actionMessage.value = "Flagship catalog and launch offer published!"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Failed to seed catalog"
                }
            _isBusy.value = false
        }
    }

    fun saveProduct(product: Product, existingId: String? = null, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveProduct(product, existingId)
                .onSuccess {
                    _actionMessage.value = if (existingId == null) "Product added to catalog" else "Product updated"
                    onDone()
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Failed to save product"
                }
            _isBusy.value = false
        }
    }

    fun updatePriceAndStock(product: Product, newPrice: Double, newStock: Long, active: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProductPriceAndStock(product, newPrice, newStock, active)
                .onSuccess {
                    _actionMessage.value = "Updated ${product.name} price & inventory"
                    onDone()
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Failed to update inventory"
                }
            _isBusy.value = false
        }
    }

    fun updateOrderStatus(order: Order, newStatus: OrderStatus, trackingNumber: String?, note: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateOrderStatus(order, newStatus, trackingNumber, note)
                .onSuccess {
                    _actionMessage.value = "Order #${order.id.take(6).uppercase()} marked ${newStatus.label}"
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Failed to update order status"
                }
            _isBusy.value = false
        }
    }

    fun savePromotion(promo: Promotion, existingId: String? = null, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.savePromotion(promo, existingId)
                .onSuccess {
                    _actionMessage.value = if (existingId == null) "Special offer published & alert sent!" else "Promotion updated"
                    onDone()
                }
                .onFailure { err ->
                    _actionMessage.value = err.message ?: "Failed to publish promotion"
                }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
