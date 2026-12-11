package com.senorita.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MenuItemEntity::class,
        OutletEntity::class,
        OrderEntity::class,
        SyncQueueEntity::class,
        NotificationEntity::class,
        RewardEntity::class,
        PointTransactionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SenoritaDatabase : RoomDatabase() {
    abstract fun menuDao(): MenuDao
    abstract fun outletDao(): OutletDao
    abstract fun orderDao(): OrderDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun notificationDao(): NotificationDao
    abstract fun rewardDao(): RewardDao
    abstract fun pointTransactionDao(): PointTransactionDao

    companion object {
        @Volatile
        private var INSTANCE: SenoritaDatabase? = null

        fun getInstance(context: Context): SenoritaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SenoritaDatabase::class.java,
                    "senorita_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
