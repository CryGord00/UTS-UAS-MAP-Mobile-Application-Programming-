package com.senorita.app.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.senorita.app.data.model.PointTransaction
import com.senorita.app.data.model.Reward
import com.senorita.app.data.repository.SenoritaRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RewardsViewModel(private val repository: SenoritaRepository) : ViewModel() {

    private val preferencesManager = repository.getPreferencesManager()

    var pointsBalance by mutableStateOf(preferencesManager.getUserPoints())
    var redemptionMessage by mutableStateOf<String?>(null)

    private var rewardsCatalog by mutableStateOf(repository.rewards.value)
    val pointTransactions = mutableStateListOf<PointTransaction>().apply {
        addAll(repository.pointTransactions.value)
    }

    init {
        viewModelScope.launch {
            repository.rewards.collect { rewardsList ->
                rewardsCatalog = rewardsList
            }
        }
        viewModelScope.launch {
            repository.pointTransactions.collect { txs ->
                pointTransactions.clear()
                pointTransactions.addAll(txs)
            }
        }
    }

    fun refreshPoints() {
        pointsBalance = preferencesManager.getUserPoints()

        pointTransactions.clear()
        pointTransactions.addAll(repository.pointTransactions.value)
    }

    fun redeemReward(reward: Reward): Boolean {
        return if (repository.deductPointsAndSync(reward.pointsCost)) {
            repository.applyVoucher(reward)
            refreshPoints()

            val currentDate = try {
                SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
            } catch (_: Exception) {
                "Hari ini"
            }

            val newTransaction = PointTransaction(
                id = "pt_${System.currentTimeMillis()}",
                title = "Penukaran ${reward.title}",
                points = reward.pointsCost,
                isEarned = false,
                date = currentDate
            )
            repository.addPointTransaction(newTransaction)
            repository.addNotification(
                title = "Voucher ${reward.title} Aktif",
                message = "Kamu berhasil menukarkan ${reward.pointsCost} poin. Gunakan voucher saat checkout!",
                type = "Promo"
            )

            redemptionMessage = "Berhasil menukarkan ${reward.pointsCost} poin untuk ${reward.title}!"
            true
        } else {
            redemptionMessage = "Poin tidak mencukupi untuk menukarkan voucher ini."
            false
        }
    }

    fun getAvailableRewards(): List<Reward> = rewardsCatalog

    fun getPointTransactions(): List<PointTransaction> = pointTransactions
}
