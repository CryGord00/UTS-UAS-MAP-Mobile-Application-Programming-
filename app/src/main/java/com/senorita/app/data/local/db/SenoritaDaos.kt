package com.senorita.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MenuDao {
    @Query("SELECT * FROM menu_items")
    fun observeAll(): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_items")
    suspend fun getAll(): List<MenuItemEntity>

    @Query("SELECT COUNT(*) FROM menu_items")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MenuItemEntity>)

    @Query("DELETE FROM menu_items")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<MenuItemEntity>) {
        clearAll()
        upsertAll(items)
    }
}

@Dao
interface OutletDao {
    @Query("SELECT * FROM outlets")
    fun observeAll(): Flow<List<OutletEntity>>

    @Query("SELECT * FROM outlets")
    suspend fun getAll(): List<OutletEntity>

    @Query("SELECT COUNT(*) FROM outlets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(outlets: List<OutletEntity>)

    @Query("DELETE FROM outlets")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(outlets: List<OutletEntity>) {
        clearAll()
        upsertAll(outlets)
    }
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun observeVisibleOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE isDeleted = 0 ORDER BY timestamp DESC")
    suspend fun getVisibleOrders(): List<OrderEntity>

    @Query("SELECT * FROM orders")
    suspend fun getAllOrders(): List<OrderEntity>

    @Query("SELECT * FROM orders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OrderEntity?

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(orders: List<OrderEntity>)

    @Query("UPDATE orders SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE orders SET status = :status, syncStatus = :syncStatus, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatusAndSync(id: String, status: String, syncStatus: String, updatedAt: Long)

    @Query("UPDATE orders SET isDeleted = 1, syncStatus = :syncStatus, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markDeleted(id: String, syncStatus: String, updatedAt: Long)

    @Query("DELETE FROM orders WHERE id = :id")
    suspend fun hardDeleteById(id: String)

    @Query("DELETE FROM orders WHERE syncStatus = :syncedStatus")
    suspend fun deleteAllSynced(syncedStatus: String = SyncStatus.SYNCED.name)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT COUNT(*) FROM sync_queue")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue")
    suspend fun getPendingCount(): Int

    @Query("SELECT * FROM sync_queue ORDER BY updatedAt ASC")
    suspend fun getAllPending(): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): SyncQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE `key` = :key")
    suspend fun deleteByKey(key: String)

    @Query("UPDATE sync_queue SET retryCount = :retryCount, lastError = :error WHERE `key` = :key")
    suspend fun markRetry(key: String, retryCount: Int, error: String?)

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notification: NotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notifications: List<NotificationEntity>)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markAsRead(id: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllAsRead()
}

@Dao
interface RewardDao {
    @Query("SELECT * FROM rewards ORDER BY pointsCost ASC")
    fun observeAll(): Flow<List<RewardEntity>>

    @Query("SELECT COUNT(*) FROM rewards")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rewards: List<RewardEntity>)
}

@Dao
interface PointTransactionDao {
    @Query("SELECT * FROM point_transactions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PointTransactionEntity>>

    @Query("SELECT COUNT(*) FROM point_transactions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: PointTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<PointTransactionEntity>)

    @Query("DELETE FROM point_transactions")
    suspend fun clearAll()
}
