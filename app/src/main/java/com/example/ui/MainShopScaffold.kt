package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOut
import com.example.model.UiState
import com.example.notifications.ShopNotificationManager
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.CartCheckoutScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OrdersHistoryScreen
import com.example.ui.screens.ShopCatalogScreen
import com.example.viewmodel.ShopViewModel

enum class ShopDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    CATALOG(R.string.nav_catalog, Icons.Rounded.Storefront, Icons.Outlined.Storefront, "nav_catalog"),
    CART(R.string.nav_cart, Icons.Rounded.ShoppingBag, Icons.Outlined.ShoppingBag, "nav_cart"),
    ORDERS(
        R.string.nav_orders,
        Icons.AutoMirrored.Rounded.ReceiptLong,
        Icons.AutoMirrored.Outlined.ReceiptLong,
        "nav_orders"
    ),
    ALERTS(R.string.nav_alerts, Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_alerts"),
    ADMIN(R.string.nav_admin, Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings, "nav_admin")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShopScaffold(
    viewModel: ShopViewModel,
    notificationManager: ShopNotificationManager,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val cartLines by viewModel.cartLines.collectAsStateWithLifecycle()
    val cartCount by viewModel.cartItemCount.collectAsStateWithLifecycle()
    val myOrdersState by viewModel.myOrdersState.collectAsStateWithLifecycle()
    val activePromosState by viewModel.activePromotionsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

    val adminProductsState by viewModel.adminProductsState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val adminPromosState by viewModel.adminPromotionsState.collectAsStateWithLifecycle()

    val selectedBrand by viewModel.selectedBrand.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val promoCodeInput by viewModel.promoCodeInput.collectAsStateWithLifecycle()
    val liveAlert by viewModel.liveAlert.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val lastPlacedOrderId by viewModel.lastPlacedOrderId.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ShopDestination.CATALOG) }
    var hasNotificationPermission by remember {
        mutableStateOf(notificationManager.hasNotificationPermission())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasNotificationPermission = granted }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    BackHandler(enabled = currentTab != ShopDestination.CATALOG) {
        currentTab = ShopDestination.CATALOG
    }

    val destinations = remember(isAdmin) {
        if (isAdmin) {
            ShopDestination.entries
        } else {
            ShopDestination.entries.filter { it != ShopDestination.ADMIN }
        }
    }

    if (!isAdmin && currentTab == ShopDestination.ADMIN) {
        currentTab = ShopDestination.CATALOG
    }

    val activePromos = (activePromosState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(id = R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isAdmin) "Admin & Storefront" else (viewModel.currentUserName ?: "Flagship Store"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { currentTab = ShopDestination.ALERTS },
                            modifier = Modifier.testTag("topbar_alerts_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadCount > 0) {
                                        Badge { Text(unreadCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = stringResource(id = R.string.cd_notifications)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut
                                )
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(id = R.string.cd_sign_out)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest
                            val badgeCount = when (dest) {
                                ShopDestination.CART -> cartCount
                                ShopDestination.ALERTS -> unreadCount
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (dest != ShopDestination.CART) {
                                        viewModel.clearLastPlacedOrder()
                                    }
                                    currentTab = dest
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge { Text(badgeCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(id = dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(id = dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest
                            val badgeCount = when (dest) {
                                ShopDestination.CART -> cartCount
                                ShopDestination.ALERTS -> unreadCount
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (dest != ShopDestination.CART) {
                                        viewModel.clearLastPlacedOrder()
                                    }
                                    currentTab = dest
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge { Text(badgeCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(id = dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(id = dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxSize()
                    ) {
                        AnimatedVisibility(
                            visible = liveAlert != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            liveAlert?.let { alert ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (alert.isPromo) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (alert.isPromo) {
                                                Icons.Rounded.LocalOffer
                                            } else {
                                                Icons.Rounded.NotificationsActive
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = alert.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = alert.body,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        IconButton(onClick = { viewModel.dismissLiveAlert() }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss alert")
                                        }
                                    }
                                }
                            }
                        }

                        when (currentTab) {
                            ShopDestination.CATALOG -> ShopCatalogScreen(
                                productsState = productsState,
                                promotionsState = activePromosState,
                                selectedBrand = selectedBrand,
                                searchQuery = searchQuery,
                                isAdmin = isAdmin,
                                onSelectBrand = viewModel::selectBrand,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onAddToCart = { viewModel.addToCart(it, 1L) },
                                onApplyPromoCode = { code ->
                                    viewModel.updatePromoCodeInput(code)
                                    currentTab = ShopDestination.CART
                                },
                                onSeedCatalog = viewModel::seedStarterCatalog,
                                modifier = Modifier.weight(1f)
                            )

                            ShopDestination.CART -> CartCheckoutScreen(
                                cartLines = cartLines,
                                userProfile = userProfile,
                                promoCodeInput = promoCodeInput,
                                activePromos = activePromos,
                                isBusy = isBusy,
                                lastPlacedOrderId = lastPlacedOrderId,
                                onPromoCodeChange = viewModel::updatePromoCodeInput,
                                onAdjustQuantity = { product, delta -> viewModel.addToCart(product, delta) },
                                onRemoveLine = viewModel::removeFromCart,
                                onPlaceOrder = { address, phone, payment ->
                                    viewModel.placeOrder(address, phone, payment) {}
                                },
                                onViewOrders = {
                                    viewModel.clearLastPlacedOrder()
                                    currentTab = ShopDestination.ORDERS
                                },
                                onContinueShopping = {
                                    viewModel.clearLastPlacedOrder()
                                    currentTab = ShopDestination.CATALOG
                                },
                                modifier = Modifier.weight(1f)
                            )

                            ShopDestination.ORDERS -> OrdersHistoryScreen(
                                ordersState = myOrdersState,
                                isBusy = isBusy,
                                onCancelOrder = viewModel::cancelOrder,
                                onBrowseCatalog = { currentTab = ShopDestination.CATALOG },
                                modifier = Modifier.weight(1f)
                            )

                            ShopDestination.ALERTS -> NotificationsScreen(
                                notificationsState = notificationsState,
                                activePromotions = activePromos,
                                hasSystemNotificationPermission = hasNotificationPermission,
                                onPermissionResult = { granted -> hasNotificationPermission = granted },
                                onMarkRead = viewModel::markNotificationRead,
                                onMarkAllRead = viewModel::markAllNotificationsRead,
                                onApplyPromoCode = { code ->
                                    viewModel.updatePromoCodeInput(code)
                                    currentTab = ShopDestination.CART
                                },
                                onTrackOrder = { currentTab = ShopDestination.ORDERS },
                                modifier = Modifier.weight(1f)
                            )

                            ShopDestination.ADMIN -> AdminDashboardScreen(
                                productsState = adminProductsState,
                                ordersState = adminOrdersState,
                                promotionsState = adminPromosState,
                                isBusy = isBusy,
                                onSeedCatalog = viewModel::seedStarterCatalog,
                                onSaveProduct = viewModel::saveProduct,
                                onUpdatePriceAndStock = viewModel::updatePriceAndStock,
                                onUpdateOrderStatus = viewModel::updateOrderStatus,
                                onSavePromotion = viewModel::savePromotion,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
