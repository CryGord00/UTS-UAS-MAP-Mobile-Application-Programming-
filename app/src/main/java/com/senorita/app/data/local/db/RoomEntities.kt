package com.senorita.app.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "menu_items")
data class MenuItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val price: Double,
    val description: String,
    val rating: Double,
    val reviewCount: Int,
    val iconEmoji: String,
    val sizesJson: String,
    val spicinessJson: String,
    val temperatureJson: String,
    val addOnsJson: String,
    val isPopular: Boolean,
    val isPromo: Boolean,
    val discountPercent: Int
)

@Entity(tableName = "outlets")
data class OutletEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val distanceKm: Double,
    val openingHours: String,
    val phoneNumber: String,
    val latitude: Double,
    val longitude: Double
)

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val id: String,
    val userId: String?,
    val itemsJson: String,
    val orderType: String,
    val outletName: String,
    val tableNumber: String,
    val subtotal: Double,
    val taxAndService: Double,
    val discount: Double,
    val totalAmount: Double,
    val paymentMethod: String,
    val status: String,
    val timestamp: Long,
    val updatedAt: Long,
    val customerName: String,
    val customerPhone: String,
    val estimatedTimeMinutes: Int,
    val syncStatus: String,
    val isDeleted: Boolean = false
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey val key: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val updatedAt: Long,
    val retryCount: Int = 0,
    val lastError: String? = null
) {
    companion object {
        const val TYPE_ORDER = "ORDER"
        const val TYPE_PROFILE = "PROFILE"
        const val TYPE_POINTS = "POINTS"

        const val OP_CREATE = "CREATE"
        const val OP_UPDATE = "UPDATE"
        const val OP_DELETE = "DELETE"

        fun keyFor(entityType: String, entityId: String): String = "$entityType:$entityId"
    }
}

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val timestampLabel: String,
    val createdAt: Long,
    val isRead: Boolean = false,
    val type: String = "Promo"
)

@Entity(tableName = "rewards")
data class RewardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val pointsCost: Int,
    val description: String,
    val discountAmount: Double,
    val validUntil: String
)

@Entity(tableName = "point_transactions")
data class PointTransactionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val points: Int,
    val isEarned: Boolean,
    val date: String,
    val createdAt: Long
)
