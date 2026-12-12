package com.senorita.app.ui.screens.order

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.senorita.app.data.local.PreferencesManager
import com.senorita.app.data.local.db.SyncStatus
import com.senorita.app.data.model.OrderStatus
import com.senorita.app.data.model.OrderType
import com.senorita.app.data.repository.SenoritaRepository
import com.senorita.app.ui.components.OrderSyncChip
import com.senorita.app.ui.components.SenoritaButton
import com.senorita.app.ui.components.SenoritaOutlinedButton
import com.senorita.app.ui.components.SenoritaTopAppBar
import com.senorita.app.ui.theme.SENORITATheme
import com.senorita.app.ui.viewmodel.OrderViewModel

@Composable
fun OrderTrackingScreen(
    orderId: String,
    orderViewModel: OrderViewModel,
    onBackClick: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToReceipt: (String) -> Unit = {}
) {
    val orders by orderViewModel.orders.collectAsState()
    val orderSyncStatuses by orderViewModel.orderSyncStatuses.collectAsState()
    val order = orders.find { it.id == orderId }
    val syncStatus = orderSyncStatuses[orderId] ?: SyncStatus.SYNCED
    var showCancelDialog by remember { mutableStateOf(false) }

    if (showCancelDialog && order != null) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Batalkan Pesanan?") },
            text = {
                Text(
                    text = "Pesanan #${order.id} akan dibatalkan dan dihapus dari daftar pesanan serta disinkronkan ke server."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        orderViewModel.deleteOrder(order.id)
                        onBackClick()
                    }
                ) {
                    Text("Ya, Batalkan", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Tidak")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SenoritaTopAppBar(
                title = "Status Pesanan",
                onBackClick = onBackClick
            )
        }
    ) { paddingValues ->
        if (order == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "Pesanan tidak ditemukan.")
            }
        } else {
             Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "PESANAN  #${order.id}",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            OrderSyncChip(syncStatus = syncStatus)
                        }

                        Text(
                            text = order.outletName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val (statusCaption, statusHeadline) = when (order.status) {
                                        OrderStatus.COMPLETED -> "Status pesanan" to "Pesanan Selesai"
                                        OrderStatus.READY -> "Status pesanan" to "Siap Disajikan / Diambil"
                                        OrderStatus.CANCELLED -> "Status pesanan" to "Pesanan Dibatalkan"
                                        OrderStatus.PENDING, OrderStatus.PROCESSING ->
                                            "Estimasi waktu tunggu" to "${order.estimatedTimeMinutes} menit"
                                    }
                                    Text(
                                        text = statusCaption,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
                                    )
                                    Text(
                                        text = statusHeadline,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = 3.dp
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 18.dp,
                                vertical = 24.dp
                            )
                    ) {
                        val steps = buildOrderTrackingSteps(order.status)

                        steps.forEachIndexed { index, step ->
                            val isDone = step.isDone

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(
                                                color = if (isDone) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.surface
                                                },
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(20.dp),
                                            shape = CircleShape,
                                            color = if (isDone) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            },
                                            border = if (isDone) {
                                                null
                                            } else {
                                                BorderStroke(
                                                    2.dp,
                                                    MaterialTheme.colorScheme.outlineVariant
                                                )
                                            }
                                        ) {
                                            if (isDone) {
                                                Box(
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (index < steps.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(54.dp)
                                                .background(
                                                    if (isDone && steps[index + 1].isDone) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    }
                                                )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 1.dp)
                                ) {
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isDone || step.isCurrent) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        color = if (isDone || step.isCurrent) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )

                                    if (step.statusLabel != null) {
                                        Spacer(modifier = Modifier.height(4.dp))

                                        Text(
                                            text = step.statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDone) {
                                                MaterialTheme.colorScheme.primary
                                            } else if (order.status == OrderStatus.CANCELLED) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (
                                        order.orderType == OrderType.DINE_IN
                                    ) {
                                        Icons.Filled.Restaurant
                                    } else {
                                        Icons.Filled.ShoppingBag
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (order.orderType == OrderType.DINE_IN) {
                                Text(
                                    text = "Meja ${order.tableNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Text(
                                    text = "Tunjukkan nomor meja ini jika membutuhkan bantuan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = "Take Away",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Text(
                                    text = "Pesanan untuk diambil di outlet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                SenoritaButton(
                    text = "Lihat Struk Online",
                    onClick = {
                        onNavigateToReceipt(order.id)
                    }
                )

                SenoritaOutlinedButton(
                    text = "Kembali ke Beranda",
                    onClick = onNavigateToHome
                )

                if (order.status != OrderStatus.COMPLETED && order.status != OrderStatus.CANCELLED) {
                    TextButton(
                        onClick = { showCancelDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Batalkan & Hapus Pesanan",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

internal data class OrderTrackingStep(
    val title: String,
    val isDone: Boolean,
    val isCurrent: Boolean = false,
    val statusLabel: String? = null
)

internal fun buildOrderTrackingSteps(status: OrderStatus): List<OrderTrackingStep> {
    if (status == OrderStatus.CANCELLED) {
        return listOf(
            OrderTrackingStep("Pesanan Diterima Dapur", isDone = false, statusLabel = "Dibatalkan"),
            OrderTrackingStep("Sedang Dimasak & Disiapkan", isDone = false),
            OrderTrackingStep("Siap Disajikan / Diambil", isDone = false),
            OrderTrackingStep("Pesanan Selesai", isDone = false)
        )
    }

    val completedCount = when (status) {
        OrderStatus.PENDING -> 1
        OrderStatus.PROCESSING -> 2
        OrderStatus.READY -> 3
        OrderStatus.COMPLETED -> 4
        OrderStatus.CANCELLED -> 0
    }

    val titles = listOf(
        "Pesanan Diterima Dapur",
        "Sedang Dimasak & Disiapkan",
        "Siap Disajikan / Diambil",
        "Pesanan Selesai"
    )

    return titles.mapIndexed { index, title ->
        val isDone = index < completedCount
        val isCurrent = index == completedCount && completedCount < titles.size
        val label = when {
            isDone -> "Selesai"
            isCurrent -> "Menunggu"
            else -> null
        }
        OrderTrackingStep(
            title = title,
            isDone = isDone,
            isCurrent = isCurrent,
            statusLabel = label
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun OrderTrackingScreenPreview() {
    val context = LocalContext.current
    val prefManager = remember { PreferencesManager(context) }
    val repo = remember { SenoritaRepository(prefManager) }
    val orderViewModel = remember { OrderViewModel(repo) }
    SENORITATheme {
        OrderTrackingScreen(
            orderId = "SNR-8821",
            orderViewModel = orderViewModel,
            onBackClick = {},
            onNavigateToHome = {},
            onNavigateToReceipt = {}
        )
    }
}
