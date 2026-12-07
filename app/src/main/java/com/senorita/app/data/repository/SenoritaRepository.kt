package com.senorita.app.data.repository

import android.util.Log
import com.senorita.app.data.local.MockData
import com.senorita.app.data.local.PreferencesManager
import com.senorita.app.data.model.*
import com.senorita.app.data.remote.SupabaseManager
import com.senorita.app.data.remote.model.SupabaseMenuItem
import com.senorita.app.data.remote.model.SupabaseOrder
import com.senorita.app.data.remote.model.SupabaseOutlet
import com.senorita.app.data.remote.model.SupabaseProfile
import io.github.jan.supabase.postgrest.query.Order as PostgrestOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SenoritaRepository(private val preferencesManager: PreferencesManager) {

    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _menuItems = MutableStateFlow<List<MenuItem>>(MockData.menuItems)
    val menuItems: StateFlow<List<MenuItem>> = _menuItems.asStateFlow()

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _orders = MutableStateFlow<List<Order>>(MockData.initialOrders)
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _selectedOutlet = MutableStateFlow<Outlet>(MockData.outlets[0])
    val selectedOutlet: StateFlow<Outlet> = _selectedOutlet.asStateFlow()

    private val _outlets = MutableStateFlow<List<Outlet>>(MockData.outlets)
    val outlets: StateFlow<List<Outlet>> = _outlets.asStateFlow()

    private val _selectedOrderType = MutableStateFlow<OrderType>(OrderType.DINE_IN)
    val selectedOrderType: StateFlow<OrderType> = _selectedOrderType.asStateFlow()

    private val _selectedTableNumber = MutableStateFlow<String>("")
    val selectedTableNumber: StateFlow<String> = _selectedTableNumber.asStateFlow()

    private val _appliedVoucher = MutableStateFlow<Reward?>(null)
    val appliedVoucher: StateFlow<Reward?> = _appliedVoucher.asStateFlow()

    init {
        // Fetch real-time menu items from Supabase, with automatic fallback to MockData
        fetchMenuItemsFromSupabase()
        fetchOutletsFromSupabase()

        // Automatically complete active initial orders after 30 seconds
        repositoryScope.launch {
            delay(30000L)
            val updated = _orders.value.map { order ->
                if (order.status != OrderStatus.COMPLETED && order.status != OrderStatus.CANCELLED) {
                    order.copy(status = OrderStatus.COMPLETED)
                } else {
                    order
                }
            }
            _orders.value = updated
        }
    }

    fun fetchMenuItemsFromSupabase() {
        repositoryScope.launch {
            try {
                val remoteItems = SupabaseManager.postgrest["menu_items"]
                    .select()
                    .decodeList<SupabaseMenuItem>()

                if (remoteItems.isNotEmpty()) {
                    val mapped = remoteItems.map { remote ->
                        val localMatch = MockData.menuItems.find { it.id == remote.id }
                        MenuItem(
                            id = remote.id,
                            name = remote.name,
                            category = remote.category,
                            price = remote.price,
                            description = remote.description,
                            rating = remote.rating,
                            reviewCount = remote.reviewCount,
                            iconEmoji = remote.iconEmoji,
                            sizes = localMatch?.sizes ?: emptyList(),
                            spicinessLevels = localMatch?.spicinessLevels ?: emptyList(),
                            temperatureOptions = localMatch?.temperatureOptions ?: emptyList(),
                            addOns = localMatch?.addOns ?: emptyList(),
                            isPopular = remote.isPopular,
                            isPromo = remote.isPromo,
                            discountPercent = remote.discountPercent
                        )
                    }
                    _menuItems.value = mapped
                    Log.d("SenoritaRepository", "Loaded ${mapped.size} menus from Supabase successfully.")
                }
            } catch (e: Exception) {
                Log.e("SenoritaRepository", "Failed to fetch from Supabase, using local MockData fallback: ${e.message}")
            }
        }
    }

    fun fetchOutletsFromSupabase() {
        repositoryScope.launch {
            try {
                val remoteOutlets = SupabaseManager.postgrest["outlets"]
                    .select()
                    .decodeList<SupabaseOutlet>()

                if (remoteOutlets.isNotEmpty()) {
                    val mapped = remoteOutlets.map { remote ->
                        Outlet(
                            id = remote.id,
                            name = remote.name,
                            address = remote.address,
                            distanceKm = remote.distanceKm,
                            openingHours = remote.openingHours,
                            phoneNumber = remote.phoneNumber,
                            latitude = remote.latitude,
                            longitude = remote.longitude
                        )
                    }
                    _outlets.value = mapped
                    val currentSelectedId = _selectedOutlet.value.id
                    _selectedOutlet.value = mapped.find { it.id == currentSelectedId } ?: mapped.first()
                    Log.d("SenoritaRepository", "Loaded ${mapped.size} outlets from Supabase successfully.")
                }
            } catch (e: Exception) {
                Log.e("SenoritaRepository", "Failed to fetch outlets from Supabase, using local MockData fallback: ${e.message}")
            }
        }
    }

    fun getPreferencesManager(): PreferencesManager = preferencesManager

    fun getMenuItems(): List<MenuItem> = _menuItems.value

    fun getMenuItemById(id: String): MenuItem? =
        _menuItems.value.find { it.id == id } ?: MockData.menuItems.find { it.id == id }

    fun getOutlets(): List<Outlet> = _outlets.value

    fun selectOutlet(outlet: Outlet) {
        if (_selectedOutlet.value.id != outlet.id) {
            _selectedTableNumber.value = ""
        }
        _selectedOutlet.value = outlet
    }

    fun setOrderType(orderType: OrderType) {
        _selectedOrderType.value = orderType
    }

    fun setTableNumber(tableNumber: String) {
        _selectedTableNumber.value = tableNumber
    }

    fun addToCart(
        menuItem: MenuItem,
        selectedSize: String = "",
        selectedSizePrice: Double = 0.0,
        selectedSpiciness: String = "",
        selectedTemperature: String = "",
        selectedAddOns: List<Pair<String, Double>> = emptyList(),
        specialNotes: String = "",
        quantity: Int = 1
    ) {
        val currentList = _cartItems.value.toMutableList()
        val newItem = CartItem(
            id = "cart_${System.currentTimeMillis()}",
            menuItem = menuItem,
            selectedSize = selectedSize,
            selectedSizePrice = selectedSizePrice,
            selectedSpiciness = selectedSpiciness,
            selectedTemperature = selectedTemperature,
            selectedAddOns = selectedAddOns,
            specialNotes = specialNotes,
            quantity = quantity
        )
        currentList.add(newItem)
        _cartItems.value = currentList
    }

    fun updateCartQuantity(cartItemId: String, delta: Int) {
        val currentList = _cartItems.value.mapNotNull { item ->
            if (item.id == cartItemId) {
                val newQty = item.quantity + delta
                if (newQty > 0) item.copy(quantity = newQty) else null
            } else {
                item
            }
        }
        _cartItems.value = currentList
    }

    fun removeCartItem(cartItemId: String) {
        _cartItems.value = _cartItems.value.filter { it.id != cartItemId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _appliedVoucher.value = null
        _selectedTableNumber.value = ""
    }

    fun applyVoucher(reward: Reward?) {
        _appliedVoucher.value = reward
    }

    suspend fun restoreAuthSession(): Boolean = withContext(Dispatchers.IO) {
        try {
            SupabaseManager.auth.awaitInitialization()
            val user = SupabaseManager.auth.currentUserOrNull() ?: return@withContext false
            fetchAndCacheCurrentProfile()
            true
        } catch (e: Exception) {
            Log.e("SenoritaRepository", "Failed to restore auth session: ${e.message}")
            SupabaseManager.auth.currentUserOrNull() != null &&
                preferencesManager.getUserProfile().name.isNotBlank()
        }
    }

    suspend fun fetchAndCacheCurrentProfile(): SupabaseProfile? = withContext(Dispatchers.IO) {
        val user = SupabaseManager.auth.currentUserOrNull() ?: return@withContext null
        val existingProfile = SupabaseManager.postgrest["profiles"]
            .select {
                filter { eq("id", user.id) }
            }
            .decodeSingleOrNull<SupabaseProfile>()

        val profile = existingProfile ?: run {
            val metaName = user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val metaPhone = user.userMetadata?.get("phone")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val email = user.email.orEmpty()
            val fallbackName = metaName.ifBlank {
                email.substringBefore("@").ifBlank { "Pengguna SENORITA" }
            }
            val newProfile = SupabaseProfile(
                id = user.id,
                name = fallbackName,
                email = email,
                phone = metaPhone.ifBlank { user.phone.orEmpty() },
                pointsBalance = 1000
            )
            SupabaseManager.postgrest["profiles"].upsert(newProfile)
            newProfile
        }

        preferencesManager.saveUserProfile(
            name = profile.name,
            email = profile.email,
            phone = profile.phone,
            userId = profile.id,
            pointsBalance = profile.pointsBalance
        )
        fetchUserOrdersFromSupabase(user.id)
        profile
    }

    suspend fun updateUserProfile(
        name: String,
        email: String,
        phone: String
    ): Result<SupabaseProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            val cleanEmail = email.trim()
            val cleanPhone = phone.trim()
            val user = SupabaseManager.auth.currentUserOrNull()

            if (user != null) {
                val currentEmail = user.email.orEmpty()
                if (cleanEmail.isNotBlank() && !cleanEmail.equals(currentEmail, ignoreCase = true)) {
                    SupabaseManager.auth.updateUser {
                        this.email = cleanEmail
                    }
                }
                SupabaseManager.postgrest["profiles"].update({
                    set("name", cleanName)
                    set("email", cleanEmail)
                    set("phone", cleanPhone)
                }) {
                    filter { eq("id", user.id) }
                }
            }

            val currentPoints = preferencesManager.getUserPoints()
            preferencesManager.saveUserProfile(
                name = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                userId = user?.id ?: preferencesManager.getUserProfile().id,
                pointsBalance = currentPoints
            )
            SupabaseProfile(
                id = user?.id ?: "",
                name = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                pointsBalance = currentPoints
            )
        }
    }

    fun syncPointsToSupabase(newPoints: Int) {
        repositoryScope.launch {
            val userId = SupabaseManager.auth.currentUserOrNull()?.id ?: return@launch
            try {
                SupabaseManager.postgrest["profiles"].update({
                    set("points_balance", newPoints.coerceAtLeast(0))
                }) {
                    filter { eq("id", userId) }
                }
                Log.d("SenoritaRepository", "Synced points ($newPoints) to Supabase profile.")
            } catch (e: Exception) {
                Log.e("SenoritaRepository", "Failed to sync points to Supabase: ${e.message}")
            }
        }
    }

    fun deductPointsAndSync(amount: Int): Boolean {
        val deducted = preferencesManager.deductPoints(amount)
        if (deducted) {
            syncPointsToSupabase(preferencesManager.getUserPoints())
        }
        return deducted
    }

    suspend fun fetchUserOrdersFromSupabase(userId: String) = withContext(Dispatchers.IO) {
        try {
            val remoteOrders = SupabaseManager.postgrest["orders"]
                .select {
                    filter { eq("user_id", userId) }
                    order("created_at", PostgrestOrder.DESCENDING)
                }
                .decodeList<SupabaseOrder>()

            if (remoteOrders.isEmpty()) return@withContext

            val existingById = _orders.value.associateBy { it.id }
            val mappedRemote = remoteOrders.map { remote ->
                val existing = existingById[remote.id]
                Order(
                    id = remote.id,
                    items = existing?.items ?: emptyList(),
                    orderType = runCatching { OrderType.valueOf(remote.orderType) }.getOrDefault(OrderType.DINE_IN),
                    outletName = remote.outletName,
                    tableNumber = remote.tableNumber.orEmpty(),
                    subtotal = remote.subtotal,
                    taxAndService = remote.taxAndService,
                    discount = remote.discount,
                    totalAmount = remote.totalAmount,
                    paymentMethod = remote.paymentMethod,
                    status = runCatching { OrderStatus.valueOf(remote.status) }.getOrDefault(OrderStatus.PROCESSING),
                    timestamp = existing?.timestamp ?: System.currentTimeMillis(),
                    customerName = remote.customerName.orEmpty(),
                    customerPhone = remote.customerPhone.orEmpty()
                )
            }
            val remoteIds = mappedRemote.map { it.id }.toSet()
            val localOnly = _orders.value.filter { it.id !in remoteIds }
            _orders.value = mappedRemote + localOnly
        } catch (e: Exception) {
            Log.e("SenoritaRepository", "Failed to fetch user orders from Supabase: ${e.message}")
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        runCatching { SupabaseManager.auth.signOut() }
        preferencesManager.logout()
        clearCart()
        _orders.value = MockData.initialOrders
    }

    fun completeOrder(orderId: String) {
        val updated = _orders.value.map { order ->
            if (order.id == orderId && order.status != OrderStatus.COMPLETED && order.status != OrderStatus.CANCELLED) {
                order.copy(status = OrderStatus.COMPLETED)
            } else {
                order
            }
        }
        _orders.value = updated

        val userId = SupabaseManager.auth.currentUserOrNull()?.id ?: return
        repositoryScope.launch {
            try {
                SupabaseManager.postgrest["orders"].update({
                    set("status", OrderStatus.COMPLETED.name)
                }) {
                    filter {
                        eq("id", orderId)
                        eq("user_id", userId)
                    }
                }
            } catch (e: Exception) {
                Log.e("SenoritaRepository", "Failed to update order status in Supabase: ${e.message}")
            }
        }
    }

    fun createOrder(paymentMethod: String): Order {
        val cartList = _cartItems.value
        val subtotal = cartList.sumOf { it.totalPrice }
        val discount = _appliedVoucher.value?.discountAmount ?: 0.0
        val taxAndService = (subtotal - discount).coerceAtLeast(0.0) * 0.1
        val total = (subtotal - discount).coerceAtLeast(0.0) + taxAndService

        val order = Order(
            id = "SNR-${(1000..9999).random()}",
            items = cartList,
            orderType = _selectedOrderType.value,
            outletName = _selectedOutlet.value.name,
            tableNumber = if (_selectedOrderType.value == OrderType.DINE_IN) _selectedTableNumber.value else "",
            subtotal = subtotal,
            taxAndService = taxAndService,
            discount = discount,
            totalAmount = total,
            paymentMethod = paymentMethod,
            status = OrderStatus.PROCESSING,
            customerName = preferencesManager.getUserProfile().name,
            customerPhone = preferencesManager.getUserProfile().phone
        )

        val updatedOrders = _orders.value.toMutableList()
        updatedOrders.add(0, order)
        _orders.value = updatedOrders

        val currentUserId = SupabaseManager.auth.currentUserOrNull()?.id

        // Asynchronously sync order to Supabase
        repositoryScope.launch {
            try {
                val supabaseOrder = SupabaseOrder(
                    id = order.id,
                    userId = currentUserId,
                    customerName = order.customerName.ifBlank { null },
                    customerPhone = order.customerPhone.ifBlank { null },
                    outletName = order.outletName,
                    orderType = order.orderType.name,
                    tableNumber = order.tableNumber.ifBlank { null },
                    subtotal = order.subtotal,
                    taxAndService = order.taxAndService,
                    discount = order.discount,
                    totalAmount = order.totalAmount,
                    paymentMethod = order.paymentMethod,
                    status = order.status.name
                )
                SupabaseManager.postgrest["orders"].insert(supabaseOrder)
                Log.d("SenoritaRepository", "Synced order #${order.id} to Supabase successfully.")
            } catch (e: Exception) {
                Log.e("SenoritaRepository", "Failed to sync order to Supabase (saved locally): ${e.message}")
            }
        }

        // Auto-complete order 30 seconds after creation
        repositoryScope.launch {
            delay(30000L)
            completeOrder(order.id)
        }

        val pointsEarned = (total / 10000).toInt() * 10
        preferencesManager.addPoints(pointsEarned)
        syncPointsToSupabase(preferencesManager.getUserPoints())
        val currentDate = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date())
        preferencesManager.addPointTransaction(
            PointTransaction(
                id = "pt_${System.currentTimeMillis()}",
                title = "Cashback Pesanan #${order.id}",
                points = pointsEarned,
                isEarned = true,
                date = currentDate
            )
        )

        clearCart()
        return order
    }

    fun getOrderById(orderId: String): Order? {
        return _orders.value.find { it.id == orderId }
    }
}
