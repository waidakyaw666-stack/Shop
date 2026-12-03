package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AppNotification
import com.example.model.CartItem
import com.example.model.CartLine
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.Product
import com.example.model.Promotion
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max
import kotlin.math.roundToInt

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = com.google.firebase.Firebase.auth
) {
    constructor(context: Context) : this(
        if (com.google.firebase.FirebaseApp.getInstance().options.projectId == "gen-lang-client-0634914836") {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        } else {
            FirebaseFirestore.getInstance()
        }
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun observeIsAdmin(uid: String, email: String?, emailVerified: Boolean): Flow<Boolean> {
        if (uid.isBlank()) return flowOf(false)
        if (emailVerified && email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return flowOf(true)
        }
        val path = "admins/$uid"
        return db.collection("admins").document(uid)
            .snapshots()
            .map { snapshot -> snapshot.exists() }
            .catch { error ->
                val fsErr = unwrapFirestoreError(error)
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                }
                emit(false)
            }
    }

    suspend fun ensureUserProfile(displayName: String, email: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val existing = ref.get().await()
            val safeName = displayName.trim().ifBlank { "A&K Shopper" }.take(100)
            val safeEmail = email.trim().ifBlank { "shopper@akmobile.shop" }.take(160)
            if (!existing.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeActiveProducts(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        emitAll(
            db.collection("products")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<Product> { it.featured }.thenBy { it.name })
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllProductsForAdmin(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        emitAll(
            db.collection("products")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProduct(product: Product, existingId: String? = null): Result<Unit> {
        var docPath = "products"
        return try {
            requireUserId()
            val name = product.name.trim()
            val brand = product.brand.trim()
            require(name.length in 2..100) { "Product name must be 2-100 characters." }
            require(brand.length in 2..40) { "Brand must be 2-40 characters." }
            require(product.price > 0.0 && product.price <= 50000.0) { "Price must be between $0.01 and $50,000." }
            val originalPrice = max(product.originalPrice, product.price).coerceAtMost(60000.0)
            require(product.stockCount in 0L..100000L) { "Stock must be between 0 and 100,000." }
            require(product.description.trim().length in 5..600) { "Description must be 5-600 characters." }

            val col = db.collection("products")
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                docPath = ref.path
                val payload = mapOf(
                    "name" to name,
                    "brand" to brand,
                    "price" to product.price,
                    "originalPrice" to originalPrice,
                    "stockCount" to product.stockCount,
                    "storageSpec" to product.storageSpec.trim().ifBlank { "256GB" }.take(40),
                    "colorSpec" to product.colorSpec.trim().ifBlank { "Obsidian" }.take(40),
                    "chipsetSpec" to product.chipsetSpec.trim().ifBlank { "Flagship Octa-Core" }.take(60),
                    "displaySpec" to product.displaySpec.trim().ifBlank { "6.7\" OLED 120Hz" }.take(60),
                    "cameraSpec" to product.cameraSpec.trim().ifBlank { "50MP Pro Triple" }.take(60),
                    "batterySpec" to product.batterySpec.trim().ifBlank { "5000 mAh" }.take(40),
                    "description" to product.description.trim(),
                    "imageKey" to product.imageKey.ifBlank { "img_phone_pro" }.take(64),
                    "featured" to product.featured,
                    "active" to product.active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                docPath = ref.path
                val updates = mapOf(
                    "name" to name,
                    "brand" to brand,
                    "price" to product.price,
                    "originalPrice" to originalPrice,
                    "stockCount" to product.stockCount,
                    "storageSpec" to product.storageSpec.trim().ifBlank { "256GB" }.take(40),
                    "colorSpec" to product.colorSpec.trim().ifBlank { "Obsidian" }.take(40),
                    "chipsetSpec" to product.chipsetSpec.trim().ifBlank { "Flagship Octa-Core" }.take(60),
                    "displaySpec" to product.displaySpec.trim().ifBlank { "6.7\" OLED 120Hz" }.take(60),
                    "cameraSpec" to product.cameraSpec.trim().ifBlank { "50MP Pro Triple" }.take(60),
                    "batterySpec" to product.batterySpec.trim().ifBlank { "5000 mAh" }.take(40),
                    "description" to product.description.trim(),
                    "imageKey" to product.imageKey.ifBlank { "img_phone_pro" }.take(64),
                    "featured" to product.featured,
                    "active" to product.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductPriceAndStock(
        product: Product,
        newPrice: Double,
        newStock: Long,
        newActive: Boolean
    ): Result<Unit> {
        val docPath = "products/${product.id}"
        return try {
            requireUserId()
            require(product.id.isNotBlank()) { "Product ID missing." }
            require(newPrice > 0.0 && newPrice <= 50000.0) { "Price must be between $0.01 and $50,000." }
            require(newStock in 0L..100000L) { "Stock must be between 0 and 100,000." }
            val originalPrice = max(product.originalPrice, newPrice).coerceAtMost(60000.0)
            db.collection("products").document(product.id)
                .update(
                    mapOf(
                        "price" to newPrice,
                        "originalPrice" to originalPrice,
                        "stockCount" to newStock,
                        "active" to newActive,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedInitialCatalog(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            val starterPhones = listOf(
                mapOf(
                    "name" to "iPhone 16 Pro Max",
                    "brand" to "Apple",
                    "price" to 1149.0,
                    "originalPrice" to 1199.0,
                    "stockCount" to 18L,
                    "storageSpec" to "256GB",
                    "colorSpec" to "Desert Titanium",
                    "chipsetSpec" to "Apple A18 Pro",
                    "displaySpec" to "6.9\" LTPO Super Retina XDR",
                    "cameraSpec" to "48MP Fusion + 5x Telephoto",
                    "batterySpec" to "4685 mAh",
                    "description" to "Aerospace-grade titanium design with A18 Pro silicon, 4K 120fps Dolby Vision video, and all-day battery endurance.",
                    "imageKey" to "img_phone_pro",
                    "featured" to true,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Galaxy S25 Ultra",
                    "brand" to "Samsung",
                    "price" to 1249.0,
                    "originalPrice" to 1299.0,
                    "stockCount" to 14L,
                    "storageSpec" to "512GB",
                    "colorSpec" to "Titanium Silverblue",
                    "chipsetSpec" to "Snapdragon 8 Elite",
                    "displaySpec" to "6.9\" Dynamic AMOLED 2X",
                    "cameraSpec" to "200MP Quad Tele System",
                    "batterySpec" to "5000 mAh",
                    "description" to "Built-in S Pen precision, anti-reflective Gorilla Armor 2 glass, and pro-grade 200MP zoom optics.",
                    "imageKey" to "img_phone_sleek",
                    "featured" to true,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Pixel 9 Pro XL",
                    "brand" to "Google",
                    "price" to 999.0,
                    "originalPrice" to 1099.0,
                    "stockCount" to 12L,
                    "storageSpec" to "256GB",
                    "colorSpec" to "Obsidian",
                    "chipsetSpec" to "Google Tensor G4",
                    "displaySpec" to "6.8\" Super Actua 120Hz",
                    "cameraSpec" to "50MP Triple Rear + 42MP Selfie",
                    "batterySpec" to "5060 mAh",
                    "description" to "Clean Android flagship with industry-leading computational photography, 7 years of OS updates, and 3000-nit display.",
                    "imageKey" to "img_phone_pro",
                    "featured" to false,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "OnePlus 13",
                    "brand" to "OnePlus",
                    "price" to 849.0,
                    "originalPrice" to 899.0,
                    "stockCount" to 22L,
                    "storageSpec" to "256GB",
                    "colorSpec" to "Midnight Ocean",
                    "chipsetSpec" to "Snapdragon 8 Elite",
                    "displaySpec" to "6.82\" ProXDR 120Hz",
                    "cameraSpec" to "50MP Hasselblad Triple",
                    "batterySpec" to "6000 mAh Silicon-Carbon",
                    "description" to "Ultra-fast 100W charging, massive 6000 mAh silicon-carbon battery, and Hasselblad tuned optics.",
                    "imageKey" to "img_phone_sleek",
                    "featured" to false,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "Xiaomi 15 Ultra",
                    "brand" to "Xiaomi",
                    "price" to 1049.0,
                    "originalPrice" to 1099.0,
                    "stockCount" to 9L,
                    "storageSpec" to "512GB",
                    "colorSpec" to "Chrome Silver",
                    "chipsetSpec" to "Snapdragon 8 Elite",
                    "displaySpec" to "6.73\" WQHD+ AMOLED",
                    "cameraSpec" to "Leica 1-inch Main + 200MP Periscope",
                    "batterySpec" to "5410 mAh",
                    "description" to "Co-engineered with Leica Summilux lenses for studio-grade dynamic range and 90W HyperCharge.",
                    "imageKey" to "img_phone_pro",
                    "featured" to false,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                mapOf(
                    "name" to "iPhone 16",
                    "brand" to "Apple",
                    "price" to 799.0,
                    "originalPrice" to 799.0,
                    "stockCount" to 30L,
                    "storageSpec" to "128GB",
                    "colorSpec" to "Ultramarine",
                    "chipsetSpec" to "Apple A18",
                    "displaySpec" to "6.1\" Super Retina XDR",
                    "cameraSpec" to "48MP Dual Fusion",
                    "batterySpec" to "3561 mAh",
                    "description" to "Camera Control button, vivid Ultramarine finish, Action button, and next-gen A18 efficiency.",
                    "imageKey" to "img_phone_sleek",
                    "featured" to false,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            starterPhones.forEach { phone ->
                val ref = db.collection("products").document()
                batch.set(ref, phone)
            }
            val starterPromo = mapOf(
                "title" to "Flagship Launch Event",
                "subtitle" to "Enjoy 10% off any flagship phone checkout today",
                "promoCode" to "AKLAUNCH10",
                "discountPercent" to 10L,
                "brandFilter" to "All",
                "expiresLabel" to "Limited Time Offer",
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(db.collection("promotions").document(), starterPromo)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "products")
            Result.failure(e)
        }
    }

    fun observeCart(uid: String): Flow<List<CartItem>> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid/cart"
        emitAll(
            db.collection("users").document(uid).collection("cart")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addToCart(uid: String, productId: String, delta: Long, maxStock: Long): Result<Unit> {
        val docPath = "users/$uid/cart/$productId"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            require(productId.isNotBlank()) { "Product ID required." }
            require(maxStock > 0L) { "This device is currently out of stock." }
            val ref = db.collection("users").document(uid).collection("cart").document(productId)
            val snap = ref.get().await()
            val currentQty = if (snap.exists()) (snap.getLong("quantity") ?: 0L) else 0L
            val targetQty = (currentQty + delta).coerceIn(0L, minOf(20L, maxStock))
            if (targetQty <= 0L) {
                if (snap.exists()) ref.delete().await()
            } else if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "productId" to productId,
                        "quantity" to targetQty,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "quantity" to targetQty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromCart(uid: String, productId: String): Result<Unit> {
        val docPath = "users/$uid/cart/$productId"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            db.collection("users").document(uid).collection("cart").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeOrderSecurely(
        uid: String,
        customerName: String,
        customerEmail: String,
        shippingAddress: String,
        contactPhone: String,
        paymentSummary: String,
        cartLines: List<CartLine>,
        appliedPromo: Promotion?
    ): Result<String> {
        var docPath = "orders"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            require(cartLines.isNotEmpty() && cartLines.size <= 20) { "Cart must contain 1 to 20 items." }
            val trimmedAddress = shippingAddress.trim()
            val trimmedPhone = contactPhone.trim()
            val trimmedName = customerName.trim().ifBlank { "A&K Customer" }
            val trimmedEmail = customerEmail.trim().ifBlank { "customer@akmobile.shop" }
            require(trimmedAddress.length in 5..300) { "Please enter a valid shipping address (5-300 chars)." }
            require(trimmedPhone.length in 5..32) { "Please enter a valid contact phone number." }
            require(paymentSummary.trim().length in 3..80) { "Select a payment method." }

            val orderRef = db.collection("orders").document()
            docPath = orderRef.path
            val notifRef = db.collection("users").document(uid).collection("notifications").document()
            val userRef = db.collection("users").document(uid)

            db.runTransaction { tx ->
                // 1. ALL READS FIRST (Firestore transaction requirement)
                val productSnaps = cartLines.map { line ->
                    val pRef = db.collection("products").document(line.product.id)
                    line to tx.get(pRef)
                }

                // 2. Validate live stock & calculate authoritative pricing
                var subtotal = 0.0
                var eligibleDiscountBase = 0.0
                val orderItems = mutableListOf<Map<String, Any>>()
                val stockUpdates = mutableListOf<Pair<String, Long>>()

                for ((line, snap) in productSnaps) {
                    if (!snap.exists()) {
                        throw IllegalStateException("${line.product.name} is no longer available.")
                    }
                    val isActive = snap.getBoolean("active") ?: false
                    if (!isActive) {
                        throw IllegalStateException("${line.product.name} is currently unavailable.")
                    }
                    val currentStock = snap.getLong("stockCount") ?: 0L
                    val qty = line.cartItem.quantity
                    if (qty < 1L || currentStock < qty) {
                        throw IllegalStateException("Insufficient stock for ${line.product.name} ($currentStock left).")
                    }
                    val unitPrice = snap.getDouble("price") ?: line.product.price
                    val brand = snap.getString("brand") ?: line.product.brand
                    val name = snap.getString("name") ?: line.product.name
                    val imageKey = snap.getString("imageKey") ?: line.product.imageKey
                    val lineTotal = unitPrice * qty
                    subtotal += lineTotal

                    if (appliedPromo != null &&
                        (appliedPromo.brandFilter.equals("All", ignoreCase = true) ||
                            appliedPromo.brandFilter.equals(brand, ignoreCase = true))
                    ) {
                        eligibleDiscountBase += lineTotal
                    }

                    stockUpdates.add(line.product.id to (currentStock - qty))
                    orderItems.add(
                        mapOf(
                            "productId" to line.product.id,
                            "productName" to name,
                            "brand" to brand,
                            "unitPrice" to unitPrice,
                            "quantity" to qty,
                            "imageKey" to imageKey
                        )
                    )
                }

                val roundedSubtotal = ((subtotal * 100.0).roundToInt()) / 100.0
                val discountRaw = if (appliedPromo != null && eligibleDiscountBase > 0.0) {
                    eligibleDiscountBase * (appliedPromo.discountPercent.toDouble() / 100.0)
                } else {
                    0.0
                }
                val roundedDiscount = (((discountRaw * 100.0).roundToInt()) / 100.0)
                    .coerceIn(0.0, roundedSubtotal)
                val totalAmount = (((roundedSubtotal - roundedDiscount) * 100.0).roundToInt()) / 100.0

                // 3. ALL WRITES AFTER READS
                for ((productId, remainingStock) in stockUpdates) {
                    tx.update(
                        db.collection("products").document(productId),
                        mapOf(
                            "stockCount" to remainingStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val orderPayload = mapOf(
                    "userId" to uid,
                    "customerName" to trimmedName.take(100),
                    "customerEmail" to trimmedEmail.take(160),
                    "shippingAddress" to trimmedAddress,
                    "contactPhone" to trimmedPhone,
                    "paymentSummary" to paymentSummary.trim().take(80),
                    "items" to orderItems,
                    "subtotal" to roundedSubtotal,
                    "discountAmount" to roundedDiscount,
                    "promoCode" to appliedPromo?.promoCode?.takeIf { it.isNotBlank() && roundedDiscount > 0.0 },
                    "totalAmount" to totalAmount,
                    "status" to OrderStatus.PLACED.name,
                    "statusNote" to "Order placed securely. Awaiting store confirmation.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                tx.set(orderRef, orderPayload)

                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "title" to "Order Placed (#${orderRef.id.take(6).uppercase()})",
                        "body" to "Your order total $${"%.2f".format(totalAmount)} is confirmed and queued for dispatch.",
                        "type" to "ORDER_STATUS",
                        "orderId" to orderRef.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    userRef,
                    mapOf(
                        "defaultAddress" to trimmedAddress,
                        "defaultPhone" to trimmedPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((line, _) in productSnaps) {
                    tx.delete(
                        db.collection("users").document(uid).collection("cart").document(line.product.id)
                    )
                }
            }.await()

            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeMyOrders(uid: String): Flow<List<Order>> = flow {
        if (uid.isBlank()) return@flow
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllOrdersForAdmin(): Flow<List<Order>> = flow {
        val uid = requireUserId()
        val path = "orders"
        emitAll(
            db.collection("orders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateOrderStatus(
        order: Order,
        newStatus: OrderStatus,
        trackingNumber: String?,
        statusNote: String?
    ): Result<Unit> {
        val docPath = "orders/${order.id}"
        return try {
            requireUserId()
            require(order.id.isNotBlank()) { "Order ID required." }
            val cleanTracking = trackingNumber?.trim()?.takeIf { it.isNotBlank() }?.take(64)
            val cleanNote = statusNote?.trim()?.takeIf { it.isNotBlank() }?.take(240)
                ?: "Order status updated to ${newStatus.label}."

            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "statusNote" to cleanNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanTracking != null) {
                updates["trackingNumber"] = cleanTracking
            }

            val batch = db.batch()
            batch.update(db.collection("orders").document(order.id), updates)

            val notifRef = db.collection("users")
                .document(order.userId)
                .collection("notifications")
                .document()
            val trackingSuffix = if (cleanTracking != null) " • Tracking: $cleanTracking" else ""
            batch.set(
                notifRef,
                mapOf(
                    "userId" to order.userId,
                    "title" to "Order #${order.id.take(6).uppercase()}: ${newStatus.label}",
                    "body" to "$cleanNote$trackingSuffix".take(300),
                    "type" to "ORDER_STATUS",
                    "orderId" to order.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelMyOrder(orderId: String): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Order ID required." }
            val batch = db.batch()
            batch.update(
                db.collection("orders").document(orderId),
                mapOf(
                    "status" to OrderStatus.CANCELLED.name,
                    "statusNote" to "Cancelled by customer prior to confirmation.",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifRef = db.collection("users").document(uid).collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "userId" to uid,
                    "title" to "Order #${orderId.take(6).uppercase()}: Cancelled",
                    "body" to "Your order was cancelled as requested.",
                    "type" to "ORDER_STATUS",
                    "orderId" to orderId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeActivePromotions(): Flow<List<Promotion>> = flow {
        val uid = requireUserId()
        val path = "promotions"
        emitAll(
            db.collection("promotions")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Promotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllPromotionsForAdmin(): Flow<List<Promotion>> = flow {
        val uid = requireUserId()
        val path = "promotions"
        emitAll(
            db.collection("promotions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Promotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePromotion(promo: Promotion, existingId: String? = null): Result<Unit> {
        var docPath = "promotions"
        return try {
            val uid = requireUserId()
            val title = promo.title.trim()
            val subtitle = promo.subtitle.trim()
            val code = promo.promoCode.trim().uppercase()
            val brand = promo.brandFilter.trim().ifBlank { "All" }
            val expires = promo.expiresLabel.trim().ifBlank { "Limited Time" }
            require(title.length in 2..80) { "Promo title must be 2-80 characters." }
            require(subtitle.length in 2..200) { "Subtitle must be 2-200 characters." }
            require(code.length in 3..24) { "Promo code must be 3-24 characters." }
            require(promo.discountPercent in 1L..80L) { "Discount must be 1% to 80%." }

            if (existingId.isNullOrBlank()) {
                val ref = db.collection("promotions").document()
                docPath = ref.path
                val batch = db.batch()
                batch.set(
                    ref,
                    mapOf(
                        "title" to title,
                        "subtitle" to subtitle,
                        "promoCode" to code,
                        "discountPercent" to promo.discountPercent,
                        "brandFilter" to brand.take(40),
                        "expiresLabel" to expires.take(60),
                        "active" to promo.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (promo.active) {
                    val notifRef = db.collection("users").document(uid).collection("notifications").document()
                    batch.set(
                        notifRef,
                        mapOf(
                            "userId" to uid,
                            "title" to "Special Offer: ${promo.discountPercent}% OFF ($code)",
                            "body" to "$title — $subtitle".take(300),
                            "type" to "PROMOTION",
                            "promoCode" to code,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            } else {
                val ref = db.collection("promotions").document(existingId)
                docPath = ref.path
                ref.update(
                    mapOf(
                        "title" to title,
                        "subtitle" to subtitle,
                        "promoCode" to code,
                        "discountPercent" to promo.discountPercent,
                        "brandFilter" to brand.take(40),
                        "expiresLabel" to expires.take(60),
                        "active" to promo.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordPromoNotificationIfNew(uid: String, promo: Promotion): Result<Unit> {
        val notifId = "promo_${promo.id}"
        val docPath = "users/$uid/notifications/$notifId"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            val ref = db.collection("users").document(uid).collection("notifications").document(notifId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "title" to "${promo.discountPercent}% OFF • ${promo.title}".take(100),
                        "body" to "${promo.subtitle} Use code ${promo.promoCode} at checkout.".take(300),
                        "type" to "PROMOTION",
                        "promoCode" to promo.promoCode,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(uid: String, notificationId: String): Result<Unit> {
        val docPath = "users/$uid/notifications/$notificationId"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            db.collection("users").document(uid).collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(uid: String, unreadIds: List<String>): Result<Unit> {
        val docPath = "users/$uid/notifications"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user mismatch." }
            if (unreadIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unreadIds.take(400).forEach { id ->
                batch.update(
                    db.collection("users").document(uid).collection("notifications").document(id),
                    mapOf("read" to true)
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "waidakyaw666@gmail.com"
    }
}
