package com.senorita.app.data.local.db

import com.senorita.app.data.local.MockData
import com.senorita.app.data.model.CartItem
import com.senorita.app.data.model.NotificationItem
import com.senorita.app.data.model.Order
import com.senorita.app.data.model.OrderStatus
import com.senorita.app.data.model.OrderType
import com.senorita.app.data.model.PointTransaction
import com.senorita.app.data.model.Reward
import org.junit.Assert.assertEquals
import org.junit.Test

class EntityMappersTest {

    @Test
    fun menuItem_roundTripsThroughRoomEntity() {
        val original = MockData.menuItems.first()
        val mappedBack = original.toEntity().toDomain()
        assertEquals(original.id, mappedBack.id)
        assertEquals(original.name, mappedBack.name)
        assertEquals(original.price, mappedBack.price, 0.001)
        assertEquals(original.sizes, mappedBack.sizes)
        assertEquals(original.addOns, mappedBack.addOns)
    }

    @Test
    fun outlet_roundTripsThroughRoomEntity() {
        val original = MockData.outlets.first()
        val mappedBack = original.toEntity().toDomain()
        assertEquals(original, mappedBack)
    }

    @Test
    fun orderWithCartItems_roundTripsThroughRoomEntity() {
        val menu = MockData.menuItems.first()
        val cartItem = CartItem(
            id = "c1",
            menuItem = menu,
            selectedSize = "Large",
            selectedSizePrice = 5000.0,
            selectedSpiciness = "Sedang",
            selectedAddOns = listOf("Extra Cheese" to 4000.0),
            specialNotes = "Tanpa bawang",
            quantity = 2
        )
        val order = Order(
            id = "SNR-99999",
            items = listOf(cartItem),
            orderType = OrderType.DINE_IN,
            outletName = "SENORITA Gading Serpong",
            tableNumber = "A-01",
            subtotal = 60000.0,
            taxAndService = 6000.0,
            discount = 0.0,
            totalAmount = 66000.0,
            paymentMethod = "QRIS",
            status = OrderStatus.PROCESSING,
            timestamp = 1700000000000L,
            customerName = "Dimas",
            customerPhone = "081234567890"
        )

        val entity = order.toEntity(userId = "user-1", syncStatus = SyncStatus.PENDING_CREATE)
        val restored = entity.toDomain()
        val supabaseDto = entity.toSupabaseOrder(fallbackUserId = "user-1")

        assertEquals(order.id, restored.id)
        assertEquals(order.orderType, restored.orderType)
        assertEquals(order.tableNumber, restored.tableNumber)
        assertEquals(order.status, restored.status)
        assertEquals(1, restored.items.size)
        assertEquals(menu.name, restored.items.first().menuItem.name)
        assertEquals("Large", restored.items.first().selectedSize)
        assertEquals(2, restored.items.first().quantity)
        assertEquals(listOf("Extra Cheese" to 4000.0), restored.items.first().selectedAddOns)
        assertEquals(entity.itemsJson, supabaseDto.itemsJson)
        assertEquals(1, jsonToCartItems(supabaseDto.itemsJson.orEmpty()).size)
    }

    @Test
    fun notification_roundTripsThroughRoomEntity() {
        val original = NotificationItem(
            id = "notif_test",
            title = "Pesanan #SNR-12345 Diproses",
            message = "Pesanan sedang disiapkan.",
            timestamp = "Hari ini, 14:20",
            isRead = false,
            type = "Order"
        )
        val restored = original.toEntity(createdAt = 123456L).toDomain()
        assertEquals(original, restored)
    }

    @Test
    fun rewardAndPointTransaction_roundTripThroughRoomEntity() {
        val reward = MockData.rewards.first()
        assertEquals(reward, reward.toEntity().toDomain())

        val tx = PointTransaction(
            id = "pt_100",
            title = "Cashback Pesanan #SNR-100",
            points = 50,
            isEarned = true,
            date = "11 Des 2026"
        )
        assertEquals(tx, tx.toEntity(createdAt = 999L).toDomain())
    }
}
