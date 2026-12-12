package com.senorita.app.data.repository

import android.content.Context
import android.util.Log
import com.senorita.app.data.local.MockData
import com.senorita.app.data.local.PreferencesManager
import com.senorita.app.data.local.db.OrderEntity
import com.senorita.app.data.local.db.SenoritaDatabase
import com.senorita.app.data.local.db.SyncIndicatorState
import com.senorita.app.data.local.db.SyncQueueEntity
import com.senorita.app.data.local.db.SyncStatus
import com.senorita.app.data.local.db.SyncStatusSummary
import com.senorita.app.data.local.db.toDomain
import com.senorita.app.data.local.db.toEntity
import com.senorita.app.data.local.db.toSupabaseOrder
import com.senorita.app.data.local.db.toSupabaseOrderLegacy
import com.senorita.app.data.model.CartItem
import com.senorita.app.data.model.MenuItem
import com.senorita.app.data.model.NotificationItem
import com.senorita.app.data.model.Order
import com.senorita.app.data.model.OrderStatus
import com.senorita.app.data.model.OrderType
import com.senorita.app.data.model.Outlet
import com.senorita.app.data.model.PointTransaction
import com.senorita.app.data.model.Reward
import com.senorita.app.data.remote.SupabaseManager
import com.senorita.app.data.remote.model.SupabaseMenuItem
import com.senorita.app.data.remote.model.SupabaseOrder
import com.senorita.app.data.remote.model.SupabaseOutlet
import com.senorita.app.data.remote.model.SupabaseProfile
import com.senorita.app.data.sync.ConnectivityObserver
import com.senorita.app.data.sync.SenoritaSyncWorker
import io.github.jan.supabase.postgrest.query.Order as PostgrestOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SenoritaRepository(private val preferencesManager: PreferencesManager) {

    private val appContext: Context = preferencesManager.appContext
    private val database = SenoritaDatabase.getInstance(appContext)
    private val menuDao = database.menuDao()
    private val outletDao = database.outletDao()
    private val orderDao = database.orderDao()
    private val syncQueueDao = database.syncQueueDao()
    private val notificationDao = database.notificationDao()
    private val rewardDao = database.rewardDao()
    private val pointTransactionDao = database.pointTransactionDao()
    private val connectivityObserver = ConnectivityObserver(appContext)

    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val syncMutex = Mutex()

    private val _menuItems = MutableStateFlow<List<MenuItem>>(MockData.menuItems)
    val menuItems: StateFlow<List<MenuItem>> = _menuItems.asStateFlow()

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _orders = MutableStateFlow<List<Order>>(MockData.initialOrders)
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _orderSyncStatuses = MutableStateFlow<Map<String, SyncStatus>>(emptyMap())
    val orderSyncStatuses: StateFlow<Map<String, SyncStatus>> = _orderSyncStatuses.asStateFlow()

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

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _rewards = MutableStateFlow<List<Reward>>(MockData.rewards)
    val rewards: StateFlow<List<Reward>> = _rewards.asStateFlow()

    private val _pointTransactions = MutableStateFlow<List<PointTransaction>>(preferencesManager.getPointTransactions())
    val pointTransactions: StateFlow<List<PointTransaction>> = _pointTransactions.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    private val _lastSyncedAt = MutableStateFlow(preferencesManager.getLastSyncedAt())
    private var lastAutoRefreshAttemptAt: Long = 0L

    private val _syncStatusSummary = MutableStateFlow(
        SyncStatusSummary(
            state = if (connectivityObserver.checkIsOnline()) SyncIndicatorState.SYNCED else SyncIndicatorState.OFFLINE,
            pendingCount = 0,
            isOnline = connectivityObserver.checkIsOnline(),
            lastSyncedAt = preferencesManager.getLastSyncedAt()
        )
    )
    val syncStatusSummary: StateFlow<SyncStatusSummary> = _syncStatusSummary.asStateFlow()

    init {
        observeLocalDatabase()
        observeSyncStatus()
        initializeOfflineFirst()
    }

    private fun observeLocalDatabase() {
        repositoryScope.launch {
            menuDao.observeAll().collect { entities ->
                if (entities.isNotEmpty()) {
                    _menuItems.value = entities.map { it.toDomain() }
                }
            }
        }

        repositoryScope.launch {
            outletDao.observeAll().collect { entities ->
                if (entities.isNotEmpty()) {
                    val mapped = entities.map { it.toDomain() }
                    _outlets.value = mapped
                    val currentSelectedId = _selectedOutlet.value.id
                    _selectedOutlet.value = mapped.find { it.id == currentSelectedId } ?: mapped.first()
                }
            }
        }

        repositoryScope.launch {
            orderDao.observeVisibleOrders().collect { entities ->
                _orders.value = entities.map { it.toDomain() }
                _orderSyncStatuses.value = entities.associate { entity ->
                    val status = runCatching { SyncStatus.valueOf(entity.syncStatus) }
                        .getOrDefault(SyncStatus.SYNCED)
                    entity.id to status
                }
            }
        }

        repositoryScope.launch {
            notificationDao.observeAll().collect { entities ->
                _notifications.value = entities.map { it.toDomain() }
            }
        }

        repositoryScope.launch {
            rewardDao.observeAll().collect { entities ->
                if (entities.isNotEmpty()) {
                    _rewards.value = entities.map { it.toDomain() }
                }
            }
        }

        repositoryScope.launch {
            pointTransactionDao.observeAll().collect { entities ->
                if (entities.isNotEmpty()) {
                    _pointTransactions.value = entities.map { it.toDomain() }
                }
            }
        }
    }

    private fun observeSyncStatus() {
        repositoryScope.launch {
            combine(
                connectivityObserver.isOnline,
                syncQueueDao.observePendingCount(),
                _isSyncing,
                _lastSyncedAt
            ) { isOnline, pendingCount, isSyncing, lastSyncedAt ->
                val state = when {
                    !isOnline -> SyncIndicatorState.OFFLINE
                    isSyncing -> SyncIndicatorState.SYNCING
                    pendingCount > 0 -> SyncIndicatorState.PENDING
                    else -> SyncIndicatorState.SYNCED
                }
                SyncStatusSummary(
                    state = state,
                    pendingCount = pendingCount,
                    isOnline = isOnline,
                    lastSyncedAt = lastSyncedAt
                )
            }.collect { summary ->
                _syncStatusSummary.value = summary
            }
        }
    }

    private fun initializeOfflineFirst() {
        SenoritaSyncWorker.schedulePeriodicSync(appContext)

        repositoryScope.launch {
            seedInitialLocalDataIfNeeded()

            var wasOffline = !connectivityObserver.checkIsOnline()
            if (!wasOffline) {
                refreshRemoteAndSyncInternal()
            } else if (syncQueueDao.getPendingCount() > 0) {
                SenoritaSyncWorker.enqueue(appContext)
            }

            connectivityObserver.isOnline.collect { isOnline ->
                if (isOnline && wasOffline) {
                    Log.d(TAG, "Internet connection restored; triggering automatic sync & refresh.")
                    refreshRemoteAndSyncInternal()
                }
                wasOffline = !isOnline
            }
        }

        // Automatically complete initial active sample orders after 30 seconds
        repositoryScope.launch {
            delay(30000L)
            val currentOrders = orderDao.getVisibleOrders()
            currentOrders
                .filter { it.id.startsWith("SNR-10") && it.status != OrderStatus.COMPLETED.name && it.status != OrderStatus.CANCELLED.name }
                .forEach { entity ->
                    orderDao.updateStatusAndSync(
                        id = entity.id,
                        status = OrderStatus.COMPLETED.name,
                        syncStatus = SyncStatus.SYNCED.name,
                        updatedAt = System.currentTimeMillis()
                    )
                }
        }
    }

    private suspend fun seedInitialLocalDataIfNeeded() {
        val existingMenuIds = menuDao.getAll().map { it.id }.toSet()
        val missingMenus = MockData.menuItems.filter { it.id !in existingMenuIds }
        if (missingMenus.isNotEmpty()) {
            menuDao.upsertAll(missingMenus.map { it.toEntity() })
        }
        if (outletDao.count() == 0) {
            outletDao.upsertAll(MockData.outlets.map { it.toEntity() })
        }
        if (orderDao.count() == 0) {
            val now = System.currentTimeMillis()
            orderDao.upsertAll(
                MockData.initialOrders.map { order ->
                    order.toEntity(
                        userId = null,
                        syncStatus = SyncStatus.SYNCED,
                        updatedAt = now
                    )
                }
            )
        }
        if (notificationDao.count() == 0) {
            val baseTime = System.currentTimeMillis()
            notificationDao.upsertAll(
                MockData.notifications.mapIndexed { index, item ->
                    item.toEntity(createdAt = baseTime - (index * 60_000L))
                }
            )
        }
        if (rewardDao.count() == 0) {
            rewardDao.upsertAll(MockData.rewards.map { it.toEntity() })
        }
        if (pointTransactionDao.count() == 0) {
            val baseTime = System.currentTimeMillis()
            val initialTxs = preferencesManager.getPointTransactions()
            pointTransactionDao.upsertAll(
                initialTxs.mapIndexed { index, tx ->
                    tx.toEntity(createdAt = baseTime - (index * 60_000L))
                }
            )
        }
    }

    fun fetchMenuItemsFromSupabase() {
        repositoryScope.launch {
            fetchMenuItemsFromSupabaseInternal()
        }
    }

    private suspend fun fetchMenuItemsFromSupabaseInternal(): Boolean {
        if (!connectivityObserver.checkIsOnline()) return false
        return try {
            val remoteItems = SupabaseManager.postgrest["menu_items"]
                .select()
                .decodeList<SupabaseMenuItem>()

            if (remoteItems.isNotEmpty()) {
                val existingById = menuDao.getAll().associateBy { it.id }
                val mapped = remoteItems.map { remote ->
                    val localMatch = MockData.menuItems.find { it.id == remote.id }
                    val existing = existingById[remote.id]?.toDomain()
                    MenuItem(
                        id = remote.id,
                        name = remote.name,
                        category = remote.category,
                        price = remote.price,
                        description = remote.description,
                        rating = remote.rating,
                        reviewCount = remote.reviewCount,
                        iconEmoji = remote.iconEmoji,
                        sizes = localMatch?.sizes ?: existing?.sizes.orEmpty(),
                        spicinessLevels = localMatch?.spicinessLevels ?: existing?.spicinessLevels.orEmpty(),
                        temperatureOptions = localMatch?.temperatureOptions ?: existing?.temperatureOptions.orEmpty(),
                        addOns = localMatch?.addOns ?: existing?.addOns.orEmpty(),
                        isPopular = remote.isPopular,
                        isPromo = remote.isPromo,
                        discountPercent = remote.discountPercent
                    )
                }
                // Merge remote menu updates into Room without deleting extra catalog items
                menuDao.upsertAll(mapped.map { it.toEntity() })
                Log.d(TAG, "Cached ${mapped.size} menus from Supabase into Room.")
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch menu items from Supabase, keeping Room cache: ${e.message}")
            false
        }
    }

    fun fetchOutletsFromSupabase() {
        repositoryScope.launch {
            fetchOutletsFromSupabaseInternal()
        }
    }

    private suspend fun fetchOutletsFromSupabaseInternal(): Boolean {
        if (!connectivityObserver.checkIsOnline()) return false
        return try {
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
                outletDao.replaceAll(mapped.map { it.toEntity() })
                Log.d(TAG, "Cached ${mapped.size} outlets from Supabase into Room.")
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch outlets from Supabase, keeping Room cache: ${e.message}")
            false
        }
    }

    fun refreshAllData() {
        repositoryScope.launch {
            _isRefreshing.value = true
            try {
                refreshRemoteAndSyncInternal()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshIfOnline(minIntervalMs: Long = 15_000L) {
        val now = System.currentTimeMillis()
        if (!connectivityObserver.checkIsOnline()) return
        if (now - lastAutoRefreshAttemptAt < minIntervalMs) return
        lastAutoRefreshAttemptAt = now
        repositoryScope.launch {
            refreshRemoteAndSyncInternal()
        }
    }

    suspend fun refreshRemoteCaches() {
        if (!connectivityObserver.checkIsOnline()) return
        runCatching { SupabaseManager.auth.awaitInitialization() }
        val menuOk = fetchMenuItemsFromSupabaseInternal()
        val outletOk = fetchOutletsFromSupabaseInternal()
        val userId = SupabaseManager.auth.currentUserOrNull()?.id
        if (userId != null) {
            runCatching { fetchAndCacheCurrentProfile() }
        }
        if (menuOk || outletOk || userId != null) {
            markSyncedTimestamp()
        }
    }

    private suspend fun refreshRemoteAndSyncInternal() {
        if (!connectivityObserver.checkIsOnline()) return
        lastAutoRefreshAttemptAt = System.currentTimeMillis()
        syncPendingChanges()
        refreshRemoteCaches()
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
        if (!connectivityObserver.checkIsOnline()) {
            return@withContext preferencesManager.isLoggedIn &&
                preferencesManager.getUserProfile().name.isNotBlank()
        }

        try {
            SupabaseManager.auth.awaitInitialization()
            val user = SupabaseManager.auth.currentUserOrNull()
            if (user == null) {
                return@withContext preferencesManager.isLoggedIn &&
                    preferencesManager.getUserProfile().name.isNotBlank()
            }
            fetchAndCacheCurrentProfile()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore auth session online, falling back to local cache: ${e.message}")
            preferencesManager.isLoggedIn && preferencesManager.getUserProfile().name.isNotBlank()
        }
    }

    suspend fun fetchAndCacheCurrentProfile(): SupabaseProfile? = withContext(Dispatchers.IO) {
        val user = SupabaseManager.auth.currentUserOrNull() ?: return@withContext null

        // Do not overwrite local pending profile/points edits before sync completes
        val hasPendingProfile = syncQueueDao.getByKey(SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_PROFILE, "current")) != null
        val hasPendingPoints = syncQueueDao.getByKey(SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_POINTS, "current")) != null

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

        val currentLocal = preferencesManager.getUserProfile()
        preferencesManager.saveUserProfile(
            name = if (hasPendingProfile && currentLocal.name.isNotBlank()) currentLocal.name else profile.name,
            email = if (hasPendingProfile && currentLocal.email.isNotBlank()) currentLocal.email else profile.email,
            phone = if (hasPendingProfile && currentLocal.phone.isNotBlank()) currentLocal.phone else profile.phone,
            userId = profile.id,
            pointsBalance = if (hasPendingPoints) preferencesManager.getUserPoints() else profile.pointsBalance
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
            val userId = user?.id ?: preferencesManager.getUserProfile().id
            val currentPoints = preferencesManager.getUserPoints()

            // Offline-first: persist locally immediately as single source of truth
            preferencesManager.saveUserProfile(
                name = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                userId = userId,
                pointsBalance = currentPoints
            )

            val payload = JSONObject()
                .put("name", cleanName)
                .put("email", cleanEmail)
                .put("phone", cleanPhone)
                .toString()

            syncQueueDao.upsert(
                SyncQueueEntity(
                    key = SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_PROFILE, "current"),
                    entityType = SyncQueueEntity.TYPE_PROFILE,
                    entityId = userId,
                    operation = SyncQueueEntity.OP_UPDATE,
                    payloadJson = payload,
                    updatedAt = System.currentTimeMillis()
                )
            )

            if (connectivityObserver.checkIsOnline()) {
                syncPendingChanges()
            } else {
                SenoritaSyncWorker.enqueue(appContext)
            }

            SupabaseProfile(
                id = userId,
                name = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                pointsBalance = currentPoints
            )
        }
    }

    fun syncPointsToSupabase(newPoints: Int) {
        repositoryScope.launch {
            val clampedPoints = newPoints.coerceAtLeast(0)
            val userId = SupabaseManager.auth.currentUserOrNull()?.id
                ?: preferencesManager.getUserProfile().id

            val payload = JSONObject()
                .put("pointsBalance", clampedPoints)
                .toString()

            syncQueueDao.upsert(
                SyncQueueEntity(
                    key = SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_POINTS, "current"),
                    entityType = SyncQueueEntity.TYPE_POINTS,
                    entityId = userId,
                    operation = SyncQueueEntity.OP_UPDATE,
                    payloadJson = payload,
                    updatedAt = System.currentTimeMillis()
                )
            )

            if (connectivityObserver.checkIsOnline()) {
                syncPendingChanges()
            } else {
                SenoritaSyncWorker.enqueue(appContext)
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
        if (!connectivityObserver.checkIsOnline()) return@withContext
        try {
            val remoteOrders = SupabaseManager.postgrest["orders"]
                .select {
                    filter { eq("user_id", userId) }
                    order("created_at", PostgrestOrder.DESCENDING)
                }
                .decodeList<SupabaseOrder>()

            val allExisting = orderDao.getAllOrders()
            val existingById = allExisting.associateBy { it.id }
            val remoteIds = remoteOrders.map { it.id }.toSet()

            // Prune synced remote orders that were deleted on Supabase
            allExisting
                .filter { local ->
                    local.userId == userId &&
                        local.syncStatus == SyncStatus.SYNCED.name &&
                        local.id !in remoteIds &&
                        !local.id.startsWith("SNR-10")
                }
                .forEach { stale ->
                    orderDao.hardDeleteById(stale.id)
                }

            val mergedRemote = remoteOrders.mapNotNull { remote ->
                val existing = existingById[remote.id]
                // Conflict strategy: local unsynced mutations take priority until queued sync finishes
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED.name) {
                    return@mapNotNull null
                }

                val resolvedItemsJson = remote.itemsJson
                    ?.takeIf { it.isNotBlank() && it != "[]" }
                    ?: existing?.itemsJson?.takeIf { it.isNotBlank() }
                    ?: "[]"

                OrderEntity(
                    id = remote.id,
                    userId = remote.userId ?: userId,
                    itemsJson = resolvedItemsJson,
                    orderType = remote.orderType,
                    outletName = remote.outletName,
                    tableNumber = remote.tableNumber.orEmpty(),
                    subtotal = remote.subtotal,
                    taxAndService = remote.taxAndService,
                    discount = remote.discount,
                    totalAmount = remote.totalAmount,
                    paymentMethod = remote.paymentMethod,
                    status = remote.status,
                    timestamp = existing?.timestamp ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    customerName = remote.customerName.orEmpty(),
                    customerPhone = remote.customerPhone.orEmpty(),
                    estimatedTimeMinutes = existing?.estimatedTimeMinutes ?: 15,
                    syncStatus = SyncStatus.SYNCED.name,
                    isDeleted = false
                )
            }

            if (mergedRemote.isNotEmpty()) {
                orderDao.upsertAll(mergedRemote)
            }
            markSyncedTimestamp()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch user orders from Supabase: ${e.message}")
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        if (connectivityObserver.checkIsOnline()) {
            runCatching { syncPendingChanges() }
        }
        runCatching { SupabaseManager.auth.signOut() }
        syncQueueDao.deleteByKey(SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_PROFILE, "current"))
        syncQueueDao.deleteByKey(SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_POINTS, "current"))
        preferencesManager.logout()
        clearCart()
        pointTransactionDao.clearAll()
        orderDao.deleteAllSynced()
        if (orderDao.count() == 0) {
            val now = System.currentTimeMillis()
            orderDao.upsertAll(
                MockData.initialOrders.map { order ->
                    order.toEntity(
                        userId = null,
                        syncStatus = SyncStatus.SYNCED,
                        updatedAt = now
                    )
                }
            )
        }
        if (notificationDao.count() == 0) {
            val baseTime = System.currentTimeMillis()
            notificationDao.upsertAll(
                MockData.notifications.mapIndexed { index, item ->
                    item.toEntity(createdAt = baseTime - (index * 60_000L))
                }
            )
        }
        val baseTime = System.currentTimeMillis()
        pointTransactionDao.upsertAll(
            preferencesManager.getPointTransactions().mapIndexed { index, tx ->
                tx.toEntity(createdAt = baseTime - (index * 60_000L))
            }
        )
    }

    fun completeOrder(orderId: String) {
        repositoryScope.launch {
            val existing = orderDao.getById(orderId) ?: return@launch
            if (existing.status == OrderStatus.COMPLETED.name || existing.status == OrderStatus.CANCELLED.name) {
                return@launch
            }

            val now = System.currentTimeMillis()
            val nextSyncStatus = if (existing.syncStatus == SyncStatus.PENDING_CREATE.name) {
                SyncStatus.PENDING_CREATE
            } else {
                SyncStatus.PENDING_UPDATE
            }

            orderDao.updateStatusAndSync(
                id = orderId,
                status = OrderStatus.COMPLETED.name,
                syncStatus = nextSyncStatus.name,
                updatedAt = now
            )

            addNotificationInternal(
                title = "Pesanan #$orderId Selesai",
                message = "Pesanan kamu di ${existing.outletName} telah selesai. Selamat menikmati!",
                type = "Order"
            )

            // Sample mock orders don't need remote sync
            if (orderId.startsWith("SNR-10")) return@launch

            val queueKey = SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_ORDER, orderId)
            val existingQueue = syncQueueDao.getByKey(queueKey)
            if (existingQueue?.operation == SyncQueueEntity.OP_CREATE) {
                syncQueueDao.upsert(existingQueue.copy(updatedAt = now))
            } else {
                val payload = JSONObject().put("status", OrderStatus.COMPLETED.name).toString()
                syncQueueDao.upsert(
                    SyncQueueEntity(
                        key = queueKey,
                        entityType = SyncQueueEntity.TYPE_ORDER,
                        entityId = orderId,
                        operation = SyncQueueEntity.OP_UPDATE,
                        payloadJson = payload,
                        updatedAt = now
                    )
                )
            }

            if (connectivityObserver.checkIsOnline()) {
                syncPendingChanges()
            } else {
                SenoritaSyncWorker.enqueue(appContext)
            }
        }
    }

    fun deleteOrder(orderId: String) {
        repositoryScope.launch {
            val existing = orderDao.getById(orderId) ?: return@launch
            val queueKey = SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_ORDER, orderId)
            val now = System.currentTimeMillis()

            // Local-only sample orders or unsynced offline creations can be removed immediately
            if (orderId.startsWith("SNR-10") || existing.syncStatus == SyncStatus.PENDING_CREATE.name) {
                syncQueueDao.deleteByKey(queueKey)
                orderDao.hardDeleteById(orderId)
                return@launch
            }

            // Soft-delete in Room immediately so UI updates, and queue remote DELETE
            orderDao.markDeleted(
                id = orderId,
                syncStatus = SyncStatus.PENDING_DELETE.name,
                updatedAt = now
            )
            syncQueueDao.upsert(
                SyncQueueEntity(
                    key = queueKey,
                    entityType = SyncQueueEntity.TYPE_ORDER,
                    entityId = orderId,
                    operation = SyncQueueEntity.OP_DELETE,
                    payloadJson = "{}",
                    updatedAt = now
                )
            )

            if (connectivityObserver.checkIsOnline()) {
                syncPendingChanges()
            } else {
                SenoritaSyncWorker.enqueue(appContext)
            }
        }
    }

    fun createOrder(paymentMethod: String): Order {
        val cartList = _cartItems.value
        val subtotal = cartList.sumOf { it.totalPrice }
        val discount = _appliedVoucher.value?.discountAmount ?: 0.0
        val taxAndService = (subtotal - discount).coerceAtLeast(0.0) * 0.1
        val total = (subtotal - discount).coerceAtLeast(0.0) + taxAndService
        val now = System.currentTimeMillis()
        val uniqueSuffix = (100..999).random()
        val orderId = "SNR-${(now % 100000).toString().padStart(5, '0')}$uniqueSuffix"

        val profile = preferencesManager.getUserProfile()
        val currentUserId = SupabaseManager.auth.currentUserOrNull()?.id ?: profile.id.ifBlank { null }

        val order = Order(
            id = orderId,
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
            timestamp = now,
            customerName = profile.name,
            customerPhone = profile.phone
        )

        val entity = order.toEntity(
            userId = currentUserId,
            syncStatus = SyncStatus.PENDING_CREATE,
            updatedAt = now
        )

        // Update in-memory list right away for immediate UI navigation, then persist & sync in Room
        _orders.value = listOf(order) + _orders.value
        _orderSyncStatuses.value = _orderSyncStatuses.value + (order.id to SyncStatus.PENDING_CREATE)

        repositoryScope.launch {
            orderDao.upsert(entity)
            addNotificationInternal(
                title = "Pesanan #${order.id} Diproses",
                message = "Pesanan di ${order.outletName} sedang disiapkan.",
                type = "Order"
            )
            syncQueueDao.upsert(
                SyncQueueEntity(
                    key = SyncQueueEntity.keyFor(SyncQueueEntity.TYPE_ORDER, order.id),
                    entityType = SyncQueueEntity.TYPE_ORDER,
                    entityId = order.id,
                    operation = SyncQueueEntity.OP_CREATE,
                    payloadJson = "{}",
                    updatedAt = now
                )
            )

            if (connectivityObserver.checkIsOnline()) {
                syncPendingChanges()
            } else {
                SenoritaSyncWorker.enqueue(appContext)
            }
        }

        // Auto-complete order 30 seconds after creation (works offline too, queued if offline)
        repositoryScope.launch {
            delay(30000L)
            completeOrder(order.id)
        }

        val pointsEarned = (total / 10000).toInt() * 10
        preferencesManager.addPoints(pointsEarned)
        syncPointsToSupabase(preferencesManager.getUserPoints())
        val currentDate = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
        val pointTx = PointTransaction(
            id = "pt_${System.currentTimeMillis()}",
            title = "Cashback Pesanan #${order.id}",
            points = pointsEarned,
            isEarned = true,
            date = currentDate
        )
        addPointTransaction(pointTx)

        clearCart()
        return order
    }

    suspend fun syncPendingChanges(): Boolean = withContext(Dispatchers.IO) {
        if (!connectivityObserver.checkIsOnline()) {
            SenoritaSyncWorker.enqueue(appContext)
            return@withContext false
        }

        syncMutex.withLock {
            val pendingItems = syncQueueDao.getAllPending()
            if (pendingItems.isEmpty()) {
                markSyncedTimestamp()
                return@withLock true
            }

            runCatching { SupabaseManager.auth.awaitInitialization() }
            _isSyncing.value = true
            var allSucceeded = true
            try {
                for (item in pendingItems) {
                    val succeeded = processSyncQueueItem(item)
                    if (!succeeded) {
                        allSucceeded = false
                    }
                }
                if (allSucceeded) {
                    markSyncedTimestamp()
                } else {
                    SenoritaSyncWorker.enqueue(appContext)
                }
            } finally {
                _isSyncing.value = false
            }
            allSucceeded
        }
    }

    private suspend fun processSyncQueueItem(item: SyncQueueEntity): Boolean {
        return try {
            when (item.entityType) {
                SyncQueueEntity.TYPE_ORDER -> processOrderSync(item)
                SyncQueueEntity.TYPE_PROFILE -> processProfileSync(item)
                SyncQueueEntity.TYPE_POINTS -> processPointsSync(item)
                else -> {
                    syncQueueDao.deleteByKey(item.key)
                    true
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed for ${item.key}: ${e.message}")
            syncQueueDao.markRetry(item.key, item.retryCount + 1, e.message)
            false
        }
    }

    private suspend fun processOrderSync(item: SyncQueueEntity): Boolean {
        val currentUserId = resolveAuthenticatedUser()?.id
        return when (item.operation) {
            SyncQueueEntity.OP_CREATE -> {
                val orderEntity = orderDao.getById(item.entityId)
                if (orderEntity == null || orderEntity.isDeleted) {
                    syncQueueDao.deleteByKey(item.key)
                    return true
                }
                // Upsert prevents duplicates if a previous attempt succeeded on server before response arrived
                try {
                    SupabaseManager.postgrest["orders"].upsert(orderEntity.toSupabaseOrder(currentUserId))
                } catch (e: Exception) {
                    if (e.message?.contains("items_json", ignoreCase = true) == true) {
                        Log.w(TAG, "Kolom items_json belum tersedia di tabel orders Supabase, fallback tanpa items_json.")
                        SupabaseManager.postgrest["orders"].upsert(orderEntity.toSupabaseOrderLegacy(currentUserId))
                    } else {
                        throw e
                    }
                }
                orderDao.updateSyncStatus(orderEntity.id, SyncStatus.SYNCED.name)
                syncQueueDao.deleteByKey(item.key)
                Log.d(TAG, "Synced offline order #${orderEntity.id} to Supabase.")
                true
            }
            SyncQueueEntity.OP_UPDATE -> {
                val orderEntity = orderDao.getById(item.entityId)
                if (orderEntity == null) {
                    syncQueueDao.deleteByKey(item.key)
                    return true
                }
                val statusToSync = runCatching {
                    JSONObject(item.payloadJson).optString("status").ifBlank { orderEntity.status }
                }.getOrDefault(orderEntity.status)

                SupabaseManager.postgrest["orders"].update({
                    set("status", statusToSync)
                }) {
                    filter {
                        eq("id", item.entityId)
                        if (currentUserId != null) {
                            eq("user_id", currentUserId)
                        }
                    }
                }
                orderDao.updateSyncStatus(item.entityId, SyncStatus.SYNCED.name)
                syncQueueDao.deleteByKey(item.key)
                true
            }
            SyncQueueEntity.OP_DELETE -> {
                val orderUserId = orderDao.getById(item.entityId)?.userId
                SupabaseManager.postgrest["orders"].delete {
                    filter {
                        eq("id", item.entityId)
                        if (orderUserId != null) {
                            eq("user_id", orderUserId)
                        }
                    }
                }
                orderDao.hardDeleteById(item.entityId)
                syncQueueDao.deleteByKey(item.key)
                Log.d(TAG, "Deleted order #${item.entityId} from Supabase.")
                true
            }
            else -> {
                syncQueueDao.deleteByKey(item.key)
                true
            }
        }
    }

    private suspend fun resolveAuthenticatedUser() =
        SupabaseManager.auth.currentUserOrNull() ?: run {
            runCatching { SupabaseManager.auth.awaitInitialization() }
            SupabaseManager.auth.currentUserOrNull() ?: run {
                runCatching { SupabaseManager.auth.refreshCurrentSession() }
                SupabaseManager.auth.currentUserOrNull()
            }
        }

    private suspend fun processProfileSync(item: SyncQueueEntity): Boolean {
        val user = resolveAuthenticatedUser()
        if (user == null) {
            // Only discard if this is genuinely a guest/logged-out local change;
            // keep the queue item for retry if a logged-in user's auth session is still restoring.
            if (!preferencesManager.isLoggedIn && item.entityId.isBlank()) {
                syncQueueDao.deleteByKey(item.key)
                return true
            }
            syncQueueDao.markRetry(item.key, item.retryCount + 1, "Menunggu sesi login aktif")
            return false
        }

        val payload = JSONObject(item.payloadJson)
        val cleanName = payload.optString("name").trim()
        val cleanEmail = payload.optString("email").trim()
        val cleanPhone = payload.optString("phone").trim()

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
        syncQueueDao.deleteByKey(item.key)
        Log.d(TAG, "Synced offline profile edit to Supabase.")
        return true
    }

    private suspend fun processPointsSync(item: SyncQueueEntity): Boolean {
        val userId = resolveAuthenticatedUser()?.id
        if (userId == null) {
            if (!preferencesManager.isLoggedIn && item.entityId.isBlank()) {
                syncQueueDao.deleteByKey(item.key)
                return true
            }
            syncQueueDao.markRetry(item.key, item.retryCount + 1, "Menunggu sesi login aktif")
            return false
        }
        val points = JSONObject(item.payloadJson).optInt("pointsBalance", preferencesManager.getUserPoints())
        SupabaseManager.postgrest["profiles"].update({
            set("points_balance", points.coerceAtLeast(0))
        }) {
            filter { eq("id", userId) }
        }
        syncQueueDao.deleteByKey(item.key)
        Log.d(TAG, "Synced points ($points) to Supabase profile.")
        return true
    }

    private fun markSyncedTimestamp() {
        val now = System.currentTimeMillis()
        preferencesManager.setLastSyncedAt(now)
        _lastSyncedAt.value = now
    }

    fun getOrderById(orderId: String): Order? {
        return _orders.value.find { it.id == orderId }
    }

    fun addPointTransaction(transaction: PointTransaction) {
        preferencesManager.addPointTransaction(transaction)
        val now = System.currentTimeMillis()
        repositoryScope.launch {
            pointTransactionDao.upsert(transaction.toEntity(createdAt = now))
        }
    }

    fun markNotificationAsRead(notificationId: String) {
        repositoryScope.launch {
            notificationDao.markAsRead(notificationId)
        }
    }

    fun markAllNotificationsAsRead() {
        repositoryScope.launch {
            notificationDao.markAllAsRead()
        }
    }

    fun addNotification(title: String, message: String, type: String = "Promo") {
        repositoryScope.launch {
            addNotificationInternal(title, message, type)
        }
    }

    private suspend fun addNotificationInternal(title: String, message: String, type: String) {
        val now = System.currentTimeMillis()
        val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
        notificationDao.upsert(
            NotificationItem(
                id = "notif_${now}_${(100..999).random()}",
                title = title,
                message = message,
                timestamp = "Hari ini, $timeLabel",
                isRead = false,
                type = type
            ).toEntity(createdAt = now)
        )
    }

    companion object {
        private const val TAG = "SenoritaRepository"

        @Volatile
        private var INSTANCE: SenoritaRepository? = null

        fun getInstance(context: Context): SenoritaRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SenoritaRepository(PreferencesManager(context.applicationContext))
                    .also { INSTANCE = it }
            }
        }
    }
}
