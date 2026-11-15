package com.senorita.app.ui.viewmodel

import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.senorita.app.data.remote.SupabaseManager
import com.senorita.app.data.repository.SenoritaRepository
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.gotrue.OtpType
import io.github.jan.supabase.gotrue.exception.AuthErrorCode
import io.github.jan.supabase.gotrue.exception.AuthRestException
import io.github.jan.supabase.gotrue.exception.AuthWeakPasswordException
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthViewModel(private val repository: SenoritaRepository) : ViewModel() {

    var isGuest by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var authErrorMessage by mutableStateOf<String?>(null)
    var pendingVerificationEmail by mutableStateOf("")

    // Login state
    var loginEmail by mutableStateOf("")
    var loginPassword by mutableStateOf("")
    var loginEmailError by mutableStateOf<String?>(null)
    var loginPasswordError by mutableStateOf<String?>(null)

    // Register state
    var regName by mutableStateOf("")
    var regEmail by mutableStateOf("")
    var regPhone by mutableStateOf("")
    var regPassword by mutableStateOf("")
    var regNameError by mutableStateOf<String?>(null)
    var regEmailError by mutableStateOf<String?>(null)
    var regPhoneError by mutableStateOf<String?>(null)
    var regPasswordError by mutableStateOf<String?>(null)

    // Email OTP verification state
    var otpInput by mutableStateOf("")
    var otpErrorState by mutableStateOf<String?>(null)

    fun resetFormErrors() {
        authErrorMessage = null
        loginEmailError = null
        loginPasswordError = null
        regNameError = null
        regEmailError = null
        regPhoneError = null
        regPasswordError = null
        otpErrorState = null
    }

    suspend fun checkExistingSession(): Boolean {
        val loggedIn = repository.restoreAuthSession()
        if (loggedIn) {
            isGuest = false
        }
        return loggedIn
    }

    fun validateLogin(): Boolean {
        var isValid = true
        val cleanEmail = loginEmail.trim()

        if (cleanEmail.isBlank()) {
            loginEmailError = "Email wajib diisi"
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            loginEmailError = "Format email tidak valid"
            isValid = false
        } else {
            loginEmailError = null
        }

        if (loginPassword.isBlank()) {
            loginPasswordError = "Kata sandi wajib diisi"
            isValid = false
        } else {
            loginPasswordError = null
        }

        return isValid
    }

    fun validateRegister(): Boolean {
        var isValid = true

        if (regName.isBlank()) {
            regNameError = "Nama lengkap wajib diisi"
            isValid = false
        } else {
            regNameError = null
        }

        val cleanEmail = regEmail.trim()
        if (cleanEmail.isBlank()) {
            regEmailError = "Email wajib diisi"
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            regEmailError = "Format email tidak valid (contoh: nama@email.com)"
            isValid = false
        } else {
            regEmailError = null
        }

        val cleanPhone = regPhone.trim()
        if (cleanPhone.isBlank()) {
            regPhoneError = "Nomor HP wajib diisi"
            isValid = false
        } else if (!cleanPhone.all { it.isDigit() }) {
            regPhoneError = "Nomor HP hanya boleh berisi angka"
            isValid = false
        } else if (cleanPhone.length < 10 || cleanPhone.length > 12) {
            regPhoneError = "Nomor HP minimal 10 digit dan maksimal 12 digit"
            isValid = false
        } else {
            regPhoneError = null
        }

        val password = regPassword
        val hasUppercase = password.any { it.isUpperCase() }
        val hasLowercase = password.any { it.isLowerCase() }
        val hasSpecialChar = password.any { !it.isLetterOrDigit() }

        if (password.isBlank()) {
            regPasswordError = "Kata sandi wajib diisi"
            isValid = false
        } else if (password.length < 8) {
            regPasswordError = "Kata sandi minimal 8 karakter"
            isValid = false
        } else if (!hasUppercase) {
            regPasswordError = "Kata sandi harus mengandung minimal 1 huruf besar"
            isValid = false
        } else if (!hasLowercase) {
            regPasswordError = "Kata sandi harus mengandung minimal 1 huruf kecil"
            isValid = false
        } else if (!hasSpecialChar) {
            regPasswordError = "Kata sandi harus mengandung minimal 1 karakter unik (contoh: #, $, !, ?)"
            isValid = false
        } else {
            regPasswordError = null
        }

        return isValid
    }

    fun loginWithSupabase(
        onSuccess: () -> Unit,
        onNeedsEmailVerification: (String) -> Unit = {}
    ) {
        if (isLoading || !validateLogin()) return

        val cleanEmail = loginEmail.trim()
        isLoading = true
        authErrorMessage = null

        viewModelScope.launch {
            try {
                SupabaseManager.auth.signInWith(Email) {
                    email = cleanEmail
                    password = loginPassword
                }
                repository.fetchAndCacheCurrentProfile()
                isGuest = false
                loginPassword = ""
                isLoading = false
                onSuccess()
            } catch (e: Exception) {
                isLoading = false
                if (e is AuthRestException && e.errorCode == AuthErrorCode.EmailNotConfirmed) {
                    pendingVerificationEmail = cleanEmail
                    authErrorMessage = mapAuthError(e)
                    onNeedsEmailVerification(cleanEmail)
                } else {
                    authErrorMessage = mapAuthError(e)
                }
            }
        }
    }

    fun registerWithSupabase(
        onAutoLoggedIn: () -> Unit,
        onNeedsEmailVerification: (String) -> Unit
    ) {
        if (isLoading || !validateRegister()) return

        val cleanName = regName.trim()
        val cleanEmail = regEmail.trim()
        val cleanPhone = regPhone.trim()

        isLoading = true
        authErrorMessage = null

        viewModelScope.launch {
            try {
                val signUpResult = SupabaseManager.auth.signUpWith(Email) {
                    email = cleanEmail
                    password = regPassword
                    data = buildJsonObject {
                        put("name", cleanName)
                        put("phone", cleanPhone)
                    }
                }

                // When email enumeration protection is active and the email already exists,
                // Supabase returns a UserInfo with empty identities instead of throwing.
                if (signUpResult != null && signUpResult.identities.isNullOrEmpty()) {
                    isLoading = false
                    authErrorMessage = "Email ini sudah terdaftar. Silakan masuk menggunakan akun Anda."
                    return@launch
                }

                val activeSession = SupabaseManager.auth.currentSessionOrNull()
                if (signUpResult == null || activeSession != null) {
                    repository.fetchAndCacheCurrentProfile()
                    repository.getPreferencesManager().setNewMemberAccount(true)
                    pendingVerificationEmail = cleanEmail
                    otpInput = ""
                    otpErrorState = null
                    isGuest = false
                    regPassword = ""
                    isLoading = false
                    onAutoLoggedIn()
                } else {
                    pendingVerificationEmail = cleanEmail
                    otpInput = ""
                    otpErrorState = null
                    regPassword = ""
                    isLoading = false
                    onNeedsEmailVerification(cleanEmail)
                }
            } catch (e: Exception) {
                isLoading = false
                authErrorMessage = mapAuthError(e)
            }
        }
    }

    fun verifyEmailOtpWithSupabase(
        onSuccess: () -> Unit
    ) {
        if (isLoading) return

        val code = otpInput.trim()
        if (code.length != 6 || !code.all { it.isDigit() }) {
            otpErrorState = "Masukkan 6 digit kode verifikasi"
            return
        }

        otpErrorState = null
        authErrorMessage = null
        isLoading = true

        viewModelScope.launch {
            try {
                // Opsi 1 (Confirm email OFF): sesi Supabase sudah aktif saat signUp,
                // jadi kode OTP 6 digit apa saja langsung diloloskan ke Beranda.
                if (SupabaseManager.auth.currentSessionOrNull() != null) {
                    runCatching { repository.fetchAndCacheCurrentProfile() }
                    isGuest = false
                    otpInput = ""
                    pendingVerificationEmail = ""
                    isLoading = false
                    onSuccess()
                    return@launch
                }

                val targetEmail = pendingVerificationEmail
                    .ifBlank { regEmail.ifBlank { loginEmail } }
                    .trim()
                if (targetEmail.isBlank()) {
                    isLoading = false
                    otpErrorState = "Email tujuan tidak ditemukan. Silakan daftar atau masuk ulang."
                    return@launch
                }

                SupabaseManager.auth.verifyEmailOtp(
                    type = OtpType.Email.SIGNUP,
                    email = targetEmail,
                    token = code
                )
                repository.fetchAndCacheCurrentProfile()
                repository.getPreferencesManager().setNewMemberAccount(true)
                isGuest = false
                otpInput = ""
                pendingVerificationEmail = ""
                isLoading = false
                onSuccess()
            } catch (e: Exception) {
                isLoading = false
                otpErrorState = mapAuthError(e)
            }
        }
    }

    fun resendVerificationEmail(
        onSuccess: () -> Unit = {}
    ) {
        if (isLoading) return

        if (SupabaseManager.auth.currentSessionOrNull() != null) {
            otpErrorState = null
            authErrorMessage = null
            onSuccess()
            return
        }

        val targetEmail = pendingVerificationEmail
            .ifBlank { regEmail.ifBlank { loginEmail } }
            .trim()
        if (targetEmail.isBlank()) {
            otpErrorState = "Email tujuan tidak ditemukan."
            return
        }

        otpErrorState = null
        authErrorMessage = null
        isLoading = true

        viewModelScope.launch {
            try {
                SupabaseManager.auth.resendEmail(
                    type = OtpType.Email.SIGNUP,
                    email = targetEmail
                )
                isLoading = false
                onSuccess()
            } catch (e: Exception) {
                isLoading = false
                otpErrorState = mapAuthError(e)
            }
        }
    }

    private fun mapAuthError(error: Exception): String {
        return when (error) {
            is AuthWeakPasswordException ->
                "Kata sandi terlalu lemah. Gunakan minimal 8 karakter dengan huruf besar, huruf kecil, dan karakter unik."
            is AuthRestException -> when (error.errorCode) {
                AuthErrorCode.EmailExists,
                AuthErrorCode.UserAlreadyExists ->
                    "Email ini sudah terdaftar. Silakan masuk ke akun Anda."
                AuthErrorCode.EmailNotConfirmed ->
                    "Email belum diverifikasi. Periksa kotak masuk atau folder spam email Anda."
                AuthErrorCode.WeakPassword ->
                    "Kata sandi terlalu lemah. Gunakan kombinasi huruf besar, huruf kecil, dan simbol."
                AuthErrorCode.OtpExpired ->
                    "Kode verifikasi salah atau sudah kedaluwarsa. Silakan kirim ulang kode."
                AuthErrorCode.OverEmailSendRateLimit,
                AuthErrorCode.OverRequestRateLimit ->
                    "Terlalu banyak percobaan. Tunggu beberapa saat lalu coba lagi."
                AuthErrorCode.ValidationFailed ->
                    "Data yang dimasukkan tidak valid. Periksa kembali email dan kata sandi Anda."
                else -> {
                    val msg = "${error.error} ${error.message.orEmpty()}"
                    when {
                        msg.contains("email_provider_disabled", ignoreCase = true) ||
                            msg.contains("signups are disabled", ignoreCase = true) ->
                            "Provider Email di Supabase belum aktif. Aktifkan 'Enable Email provider' di Dashboard Supabase."
                        msg.contains("invalid", ignoreCase = true) &&
                            msg.contains("credentials", ignoreCase = true) ->
                            "Email atau kata sandi salah. Periksa kembali data Anda."
                        msg.contains("already registered", ignoreCase = true) ||
                            msg.contains("already exists", ignoreCase = true) ->
                            "Email ini sudah terdaftar. Silakan masuk ke akun Anda."
                        msg.contains("token", ignoreCase = true) ||
                            msg.contains("otp", ignoreCase = true) ->
                            "Kode verifikasi tidak valid atau sudah kedaluwarsa."
                        else -> "Terjadi kesalahan autentikasi. Silakan coba lagi."
                    }
                }
            }
            is RestException -> "Permintaan ditolak oleh server. Silakan coba lagi."
            is HttpRequestTimeoutException -> "Koneksi ke server timeout. Periksa jaringan internet Anda."
            is HttpRequestException -> "Tidak dapat terhubung ke server. Periksa koneksi internet Anda."
            else -> error.message?.takeIf { it.isNotBlank() }
                ?.let { msg ->
                    if (msg.contains("Unable to resolve host", ignoreCase = true) ||
                        msg.contains("Failed to connect", ignoreCase = true)
                    ) {
                        "Tidak ada koneksi internet. Periksa jaringan Anda."
                    } else {
                        "Terjadi kesalahan: $msg"
                    }
                } ?: "Terjadi kesalahan tidak terduga. Silakan coba lagi."
        }
    }
}
