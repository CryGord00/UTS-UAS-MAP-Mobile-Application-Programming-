package com.senorita.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.senorita.app.data.local.db.SyncStatus
import com.senorita.app.data.local.db.SyncStatusSummary
import com.senorita.app.data.model.NotificationItem
import com.senorita.app.data.model.Order
import com.senorita.app.data.model.OrderType
import com.senorita.app.data.model.Outlet
import com.senorita.app.data.repository.SenoritaRepository
import kotlinx.coroutines.flow.StateFlow

class OrderViewModel(private val repository: SenoritaRepository) : ViewModel() {

    val orders: StateFlow<List<Order>> = repository.orders
    val orderSyncStatuses: StateFlow<Map<String, SyncStatus>> = repository.orderSyncStatuses
    val syncStatusSummary: StateFlow<SyncStatusSummary> = repository.syncStatusSummary
    val isRefreshing: StateFlow<Boolean> = repository.isRefreshing
    val outlets: StateFlow<List<Outlet>> = repository.outlets
    val notifications: StateFlow<List<NotificationItem>> = repository.notifications
    val selectedOutlet: StateFlow<Outlet> = repository.selectedOutlet
    val selectedOrderType: StateFlow<OrderType> = repository.selectedOrderType
    val selectedTableNumber: StateFlow<String> = repository.selectedTableNumber

    // Checkout Form State
    var customerNameInput by mutableStateOf("")
    var customerPhoneInput by mutableStateOf("")
    var tableNumberInput by mutableStateOf("")
    var selectedPaymentMethod by mutableStateOf("")

    var nameError by mutableStateOf<String?>(null)
    var phoneError by mutableStateOf<String?>(null)
    var tableError by mutableStateOf<String?>(null)

    // Scanner Mock State
    var isFlashOn by mutableStateOf(false)
    var isSimulatingScan by mutableStateOf(false)

    fun initializeForm() {
        val profile = repository.getPreferencesManager().getUserProfile()
        customerNameInput = profile.name
        customerPhoneInput = profile.phone
        tableNumberInput = selectedTableNumber.value
    }

    fun selectOutlet(outlet: Outlet) {
        if (selectedOutlet.value.id != outlet.id) {
            clearTableSelection()
        }
        repository.selectOutlet(outlet)
    }

    fun setOrderType(orderType: OrderType) {
        repository.setOrderType(orderType)
    }

    fun clearTableSelection() {
        tableNumberInput = ""
        tableError = null
        repository.setTableNumber("")
    }

    fun validateOrderForm(requireTableNumber: Boolean = true): Boolean {
        var isValid = true

        if (customerNameInput.isBlank()) {
            nameError = "Nama pemesan wajib diisi"
            isValid = false
        } else {
            nameError = null
        }

        if (customerPhoneInput.isBlank()) {
            phoneError = "Nomor HP wajib diisi"
            isValid = false
        } else if (!customerPhoneInput.all { it.isDigit() }) {
            phoneError = "Nomor HP hanya boleh berisi angka"
            isValid = false
        } else if (customerPhoneInput.length < 10) {
            phoneError = "Nomor HP minimal 10 digit"
            isValid = false
        } else {
            phoneError = null
        }

        if (requireTableNumber && selectedOrderType.value == OrderType.DINE_IN && tableNumberInput.isBlank()) {
            tableError = "Nomor meja wajib diisi/discan"
            isValid = false
        } else {
            tableError = null
        }

        if (isValid && tableNumberInput.isNotBlank()) {
            repository.setTableNumber(tableNumberInput.trim())
        }

        return isValid
    }

    fun setTableFromScan(tableNum: String) {
        tableNumberInput = tableNum
        tableError = null
        repository.setTableNumber(tableNum)
    }

    fun submitOrder(): Order {
        check(selectedPaymentMethod.isNotBlank()) { "Pilih metode pembayaran terlebih dahulu" }
        val order = repository.createOrder(selectedPaymentMethod)
        resetOrderSelection()
        return order
    }

    private fun resetOrderSelection() {
        tableNumberInput = ""
        tableError = null
        selectedPaymentMethod = ""
        isFlashOn = false
    }

    fun getOrderById(orderId: String): Order? {
        return repository.getOrderById(orderId)
    }

    fun completeOrder(orderId: String) {
        repository.completeOrder(orderId)
    }

    fun deleteOrder(orderId: String) {
        repository.deleteOrder(orderId)
    }

    fun refreshData() {
        repository.refreshAllData()
    }

    fun refreshOnResume() {
        repository.refreshIfOnline()
    }

    fun markNotificationAsRead(notificationId: String) {
        repository.markNotificationAsRead(notificationId)
    }

    fun markAllNotificationsAsRead() {
        repository.markAllNotificationsAsRead()
    }
}
