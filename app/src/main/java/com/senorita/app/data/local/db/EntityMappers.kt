package com.senorita.app.data.local.db

import com.senorita.app.data.model.CartItem
import com.senorita.app.data.model.MenuItem
import com.senorita.app.data.model.NotificationItem
import com.senorita.app.data.model.Order
import com.senorita.app.data.model.OrderStatus
import com.senorita.app.data.model.OrderType
import com.senorita.app.data.model.Outlet
import com.senorita.app.data.model.PointTransaction
import com.senorita.app.data.model.Reward
import com.senorita.app.data.remote.model.SupabaseOrder
import com.senorita.app.data.remote.model.SupabaseOrderLegacy
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val localMapperJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class LocalOptionPrice(
    val label: String,
    val price: Double
)

@Serializable
private data class LocalCartItemSnapshot(
    val id: String,
    val menuId: String,
    val menuName: String,
    val menuCategory: String,
    val menuPrice: Double,
    val menuEmoji: String = "🍽️",
    val selectedSize: String = "",
    val selectedSizePrice: Double = 0.0,
    val selectedSpiciness: String = "",
    val selectedTemperature: String = "",
    val addOns: List<LocalOptionPrice> = emptyList(),
    val specialNotes: String = "",
    val quantity: Int = 1
)

fun MenuItem.toEntity(): MenuItemEntity = MenuItemEntity(
    id = id,
    name = name,
    category = category,
    price = price,
    description = description,
    rating = rating,
    reviewCount = reviewCount,
    iconEmoji = iconEmoji,
    sizesJson = pairsToJson(sizes),
    spicinessJson = stringsToJson(spicinessLevels),
    temperatureJson = stringsToJson(temperatureOptions),
    addOnsJson = pairsToJson(addOns),
    isPopular = isPopular,
    isPromo = isPromo,
    discountPercent = discountPercent
)

fun MenuItemEntity.toDomain(): MenuItem = MenuItem(
    id = id,
    name = name,
    category = category,
    price = price,
    description = description,
    rating = rating,
    reviewCount = reviewCount,
    iconEmoji = iconEmoji,
    sizes = jsonToPairs(sizesJson),
    spicinessLevels = jsonToStrings(spicinessJson),
    temperatureOptions = jsonToStrings(temperatureJson),
    addOns = jsonToPairs(addOnsJson),
    isPopular = isPopular,
    isPromo = isPromo,
    discountPercent = discountPercent
)

fun Outlet.toEntity(): OutletEntity = OutletEntity(
    id = id,
    name = name,
    address = address,
    distanceKm = distanceKm,
    openingHours = openingHours,
    phoneNumber = phoneNumber,
    latitude = latitude,
    longitude = longitude
)

fun OutletEntity.toDomain(): Outlet = Outlet(
    id = id,
    name = name,
    address = address,
    distanceKm = distanceKm,
    openingHours = openingHours,
    phoneNumber = phoneNumber,
    latitude = latitude,
    longitude = longitude
)

fun Order.toEntity(
    userId: String?,
    syncStatus: SyncStatus,
    updatedAt: Long = System.currentTimeMillis(),
    isDeleted: Boolean = false
): OrderEntity = OrderEntity(
    id = id,
    userId = userId,
    itemsJson = cartItemsToJson(items),
    orderType = orderType.name,
    outletName = outletName,
    tableNumber = tableNumber,
    subtotal = subtotal,
    taxAndService = taxAndService,
    discount = discount,
    totalAmount = totalAmount,
    paymentMethod = paymentMethod,
    status = status.name,
    timestamp = timestamp,
    updatedAt = updatedAt,
    customerName = customerName,
    customerPhone = customerPhone,
    estimatedTimeMinutes = estimatedTimeMinutes,
    syncStatus = syncStatus.name,
    isDeleted = isDeleted
)

fun OrderEntity.toDomain(): Order = Order(
    id = id,
    items = jsonToCartItems(itemsJson),
    orderType = runCatching { OrderType.valueOf(orderType) }.getOrDefault(OrderType.DINE_IN),
    outletName = outletName,
    tableNumber = tableNumber,
    subtotal = subtotal,
    taxAndService = taxAndService,
    discount = discount,
    totalAmount = totalAmount,
    paymentMethod = paymentMethod,
    status = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.PROCESSING),
    timestamp = timestamp,
    customerName = customerName,
    customerPhone = customerPhone,
    estimatedTimeMinutes = estimatedTimeMinutes
)

fun OrderEntity.toSupabaseOrder(fallbackUserId: String?): SupabaseOrder = SupabaseOrder(
    id = id,
    userId = userId ?: fallbackUserId,
    customerName = customerName.ifBlank { null },
    customerPhone = customerPhone.ifBlank { null },
    outletName = outletName,
    orderType = orderType,
    tableNumber = tableNumber.ifBlank { null },
    subtotal = subtotal,
    taxAndService = taxAndService,
    discount = discount,
    totalAmount = totalAmount,
    paymentMethod = paymentMethod,
    status = status,
    itemsJson = itemsJson.takeIf { it.isNotBlank() } ?: "[]"
)

fun OrderEntity.toSupabaseOrderLegacy(fallbackUserId: String?): SupabaseOrderLegacy = SupabaseOrderLegacy(
    id = id,
    userId = userId ?: fallbackUserId,
    customerName = customerName.ifBlank { null },
    customerPhone = customerPhone.ifBlank { null },
    outletName = outletName,
    orderType = orderType,
    tableNumber = tableNumber.ifBlank { null },
    subtotal = subtotal,
    taxAndService = taxAndService,
    discount = discount,
    totalAmount = totalAmount,
    paymentMethod = paymentMethod,
    status = status
)

fun NotificationItem.toEntity(createdAt: Long = System.currentTimeMillis()): NotificationEntity =
    NotificationEntity(
        id = id,
        title = title,
        message = message,
        timestampLabel = timestamp,
        createdAt = createdAt,
        isRead = isRead,
        type = type
    )

fun NotificationEntity.toDomain(): NotificationItem = NotificationItem(
    id = id,
    title = title,
    message = message,
    timestamp = timestampLabel,
    isRead = isRead,
    type = type
)

fun Reward.toEntity(): RewardEntity = RewardEntity(
    id = id,
    title = title,
    pointsCost = pointsCost,
    description = description,
    discountAmount = discountAmount,
    validUntil = validUntil
)

fun RewardEntity.toDomain(): Reward = Reward(
    id = id,
    title = title,
    pointsCost = pointsCost,
    description = description,
    discountAmount = discountAmount,
    validUntil = validUntil
)

fun PointTransaction.toEntity(createdAt: Long = System.currentTimeMillis()): PointTransactionEntity =
    PointTransactionEntity(
        id = id,
        title = title,
        points = points,
        isEarned = isEarned,
        date = date,
        createdAt = createdAt
    )

fun PointTransactionEntity.toDomain(): PointTransaction = PointTransaction(
    id = id,
    title = title,
    points = points,
    isEarned = isEarned,
    date = date
)

private fun pairsToJson(pairs: List<Pair<String, Double>>): String =
    localMapperJson.encodeToString(pairs.map { LocalOptionPrice(it.first, it.second) })

private fun jsonToPairs(json: String): List<Pair<String, Double>> =
    runCatching {
        localMapperJson.decodeFromString<List<LocalOptionPrice>>(json)
            .map { it.label to it.price }
    }.getOrDefault(emptyList())

private fun stringsToJson(values: List<String>): String =
    localMapperJson.encodeToString(values)

private fun jsonToStrings(json: String): List<String> =
    runCatching {
        localMapperJson.decodeFromString<List<String>>(json)
    }.getOrDefault(emptyList())

fun cartItemsToJson(items: List<CartItem>): String =
    localMapperJson.encodeToString(
        items.map { item ->
            LocalCartItemSnapshot(
                id = item.id,
                menuId = item.menuItem.id,
                menuName = item.menuItem.name,
                menuCategory = item.menuItem.category,
                menuPrice = item.menuItem.price,
                menuEmoji = item.menuItem.iconEmoji,
                selectedSize = item.selectedSize,
                selectedSizePrice = item.selectedSizePrice,
                selectedSpiciness = item.selectedSpiciness,
                selectedTemperature = item.selectedTemperature,
                addOns = item.selectedAddOns.map { LocalOptionPrice(it.first, it.second) },
                specialNotes = item.specialNotes,
                quantity = item.quantity
            )
        }
    )

fun jsonToCartItems(json: String): List<CartItem> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        localMapperJson.decodeFromString<List<LocalCartItemSnapshot>>(json).map { snap ->
            val menu = MenuItem(
                id = snap.menuId,
                name = snap.menuName,
                category = snap.menuCategory,
                price = snap.menuPrice,
                description = "",
                rating = 4.8,
                reviewCount = 0,
                iconEmoji = snap.menuEmoji
            )
            CartItem(
                id = snap.id,
                menuItem = menu,
                selectedSize = snap.selectedSize,
                selectedSizePrice = snap.selectedSizePrice,
                selectedSpiciness = snap.selectedSpiciness,
                selectedTemperature = snap.selectedTemperature,
                selectedAddOns = snap.addOns.map { it.label to it.price },
                specialNotes = snap.specialNotes,
                quantity = snap.quantity
            )
        }
    }.getOrDefault(emptyList())
}
