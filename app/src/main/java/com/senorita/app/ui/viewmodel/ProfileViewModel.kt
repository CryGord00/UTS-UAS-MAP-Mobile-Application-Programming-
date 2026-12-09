package com.senorita.app.ui.viewmodel

import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.senorita.app.data.local.db.SyncStatusSummary
import com.senorita.app.data.repository.SenoritaRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ProfileViewModel(private val repository: SenoritaRepository) : ViewModel() {

    var userProfile by mutableStateOf(repository.getPreferencesManager().getUserProfile())
    val syncStatusSummary: StateFlow<SyncStatusSummary> = repository.syncStatusSummary
    val isRefreshing: StateFlow<Boolean> = repository.isRefreshing

    init {
        viewModelScope.launch {
            repository.isRefreshing.collect { refreshing ->
                if (!refreshing) {
                    refreshProfile()
                }
            }
        }
    }

    fun refreshAllData() {
        repository.refreshAllData()
    }

    // Edit Profile Form State
    var editName by mutableStateOf("")
    var editEmail by mutableStateOf("")
    var editPhone by mutableStateOf("")

    var editNameError by mutableStateOf<String?>(null)
    var editEmailError by mutableStateOf<String?>(null)
    var editPhoneError by mutableStateOf<String?>(null)

    var isSaving by mutableStateOf(false)
    var saveErrorMessage by mutableStateOf<String?>(null)

    fun refreshProfile() {
        userProfile = repository.getPreferencesManager().getUserProfile()
    }

    fun loadProfileForEdit() {
        refreshProfile()
        editName = userProfile.name
        editEmail = userProfile.email
        editPhone = userProfile.phone
        editNameError = null
        editEmailError = null
        editPhoneError = null
        saveErrorMessage = null
    }

    fun validateProfileEdit(): Boolean {
        var isValid = true

        if (editName.isBlank()) {
            editNameError = "Nama lengkap tidak boleh kosong"
            isValid = false
        } else {
            editNameError = null
        }

        val cleanEmail = editEmail.trim()
        if (cleanEmail.isBlank()) {
            editEmailError = "Email tidak boleh kosong"
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            editEmailError = "Format email tidak valid"
            isValid = false
        } else {
            editEmailError = null
        }

        val cleanPhone = editPhone.trim()
        if (cleanPhone.isBlank()) {
            editPhoneError = "Nomor HP tidak boleh kosong"
            isValid = false
        } else if (!cleanPhone.all { it.isDigit() }) {
            editPhoneError = "Nomor HP hanya boleh angka"
            isValid = false
        } else if (cleanPhone.length < 10) {
            editPhoneError = "Nomor HP minimal 10 digit"
            isValid = false
        } else {
            editPhoneError = null
        }

        return isValid
    }

    fun saveProfile(onSuccess: () -> Unit = {}) {
        if (isSaving || !validateProfileEdit()) return

        isSaving = true
        saveErrorMessage = null

        viewModelScope.launch {
            val result = repository.updateUserProfile(
                name = editName,
                email = editEmail,
                phone = editPhone
            )
            isSaving = false
            result.onSuccess {
                refreshProfile()
                onSuccess()
            }.onFailure { error ->
                saveErrorMessage = error.message?.takeIf { it.isNotBlank() }
                    ?.let { "Gagal menyimpan perubahan: $it" }
                    ?: "Gagal menyimpan perubahan ke server. Silakan coba lagi."
            }
        }
    }

    fun logout(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.signOut()
            refreshProfile()
            onComplete()
        }
    }
}
