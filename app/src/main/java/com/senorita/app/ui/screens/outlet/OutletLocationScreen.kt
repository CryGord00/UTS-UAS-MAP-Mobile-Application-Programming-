package com.senorita.app.ui.screens.outlet

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.senorita.app.R
import com.senorita.app.data.local.MockData
import com.senorita.app.data.model.Outlet
import com.senorita.app.ui.components.SenoritaTopAppBar
import com.senorita.app.ui.theme.SENORITATheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private const val LOCATION_PERMISSION_PREFERENCES = "location_permission_preferences"
private const val LOCATION_PERMISSION_REQUESTED_KEY = "location_permission_requested"

private enum class LocationPermissionStatus {
    GRANTED,
    NOT_REQUESTED,
    DENIED,
    PERMANENTLY_DENIED
}

@Composable
fun OutletLocationScreen(
    outlets: List<Outlet> = MockData.outlets,
    onBackClick: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionPreferences = remember(context) {
        context.getSharedPreferences(LOCATION_PERMISSION_PREFERENCES, Context.MODE_PRIVATE)
    }
    var position by remember { mutableStateOf<Location?>(null) }
    var findingLocation by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }
    var focusedOutlet by remember { mutableStateOf<Outlet?>(null) }
    var focusRequestCount by remember { mutableIntStateOf(0) }
    var permissionRequestedBefore by remember(context) {
        mutableStateOf(permissionPreferences.getBoolean(LOCATION_PERMISSION_REQUESTED_KEY, false))
    }
    var permissionCheckVersion by remember { mutableIntStateOf(0) }
    val cancellation = remember { CancellationTokenSource() }

    fun focusOnOutlet(outlet: Outlet) {
        focusedOutlet = outlet
        focusRequestCount++
    }

    DisposableEffect(cancellation) {
        onDispose { cancellation.cancel() }
    }

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

    var locationPermissionGranted by remember(context, isPreview) {
        mutableStateOf(if (isPreview) false else hasLocationPermission())
    }

    fun findLocation() {
        val precise = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        if (!precise && !hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            locationPermissionGranted = false
            locationError = "Izinkan akses lokasi untuk mencari outlet terdekat."
            return
        }

        locationPermissionGranted = true
        findingLocation = true
        locationError = null
        val priority = if (precise) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setMaxUpdateAgeMillis(0L)
            .setDurationMillis(15_000L)
            .build()
        try {
            LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(request, cancellation.token)
                .addOnCompleteListener { task ->
                    if (!cancellation.token.isCancellationRequested) {
                        findingLocation = false
                        val current = if (task.isSuccessful) task.result else null
                        if (current != null) {
                            position = current
                        } else {
                            locationError = "Lokasi belum ditemukan. Pastikan lokasi perangkat aktif, lalu coba lagi."
                        }
                    }
                }
        } catch (_: SecurityException) {
            findingLocation = false
            locationError = "Akses lokasi tidak tersedia. Cek izin aplikasi di Pengaturan."
        }
    }

    val locationPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        locationPermissionGranted = hasLocationPermission()
        permissionCheckVersion++
        if (locationPermissionGranted) {
            findLocation()
        } else {
            locationError = "Izin lokasi ditolak. Aktifkan izin lokasi untuk melihat jarak dan outlet terdekat."
        }
    }

    val requestLocationPermission: () -> Unit = {
        permissionRequestedBefore = true
        permissionPreferences.edit()
            .putBoolean(LOCATION_PERMISSION_REQUESTED_KEY, true)
            .apply()
        locationPermissions.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    // Re-check location permission when returning from system App Settings
    DisposableEffect(lifecycleOwner, context, isPreview) {
        if (isPreview) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val grantedNow = hasLocationPermission()
                    val wasGranted = locationPermissionGranted
                    locationPermissionGranted = grantedNow
                    permissionCheckVersion++
                    if (grantedNow && (!wasGranted || position == null) && !findingLocation) {
                        findLocation()
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val locationPermissionStatus = remember(
        locationPermissionGranted,
        permissionRequestedBefore,
        permissionCheckVersion
    ) {
        val activity = context.findHostActivity()
        val canShowRationale = activity?.shouldShowRequestPermissionRationale(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == true || activity?.shouldShowRequestPermissionRationale(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == true

        when {
            locationPermissionGranted -> LocationPermissionStatus.GRANTED
            !permissionRequestedBefore -> LocationPermissionStatus.NOT_REQUESTED
            canShowRationale -> LocationPermissionStatus.DENIED
            else -> LocationPermissionStatus.PERMANENTLY_DENIED
        }
    }

    LaunchedEffect(Unit) {
        if (!isPreview) {
            if (hasLocationPermission()) {
                findLocation()
            } else if (!permissionRequestedBefore) {
                requestLocationPermission()
            } else {
                locationError = "Izin lokasi belum aktif. Aktifkan izin lokasi untuk mencari outlet terdekat."
            }
        }
    }

    val distances = remember(position, outlets) {
        position?.let { current ->
            outlets.associate { outlet ->
                val meters = FloatArray(1)
                Location.distanceBetween(
                    current.latitude, current.longitude, outlet.latitude, outlet.longitude, meters
                )
                outlet.id to meters[0] / 1000.0
            }
        }.orEmpty()
    }

    Scaffold(
        topBar = {
            SenoritaTopAppBar(
                title = "Temukan SENORITA",
                onBackClick = onBackClick
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = {
                    Text("Cari area, kota, atau outlet")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Cari outlet"
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            InteractiveOutletMap(
                outlets = outlets,
                position = position,
                focusedOutlet = focusedOutlet,
                focusRequestCount = focusRequestCount,
                onOutletSelected = { outlet -> focusOnOutlet(outlet) },
                onResetView = { focusedOutlet = null }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (locationPermissionStatus) {
                    LocationPermissionStatus.GRANTED -> {
                        TextButton(
                            onClick = { findLocation() },
                            enabled = !findingLocation
                        ) {
                            if (findingLocation) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.LocationOn, contentDescription = null)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when {
                                    findingLocation -> "Mencari lokasi…"
                                    position != null -> "Perbarui lokasi"
                                    else -> "Coba lagi"
                                }
                            )
                        }
                    }
                    LocationPermissionStatus.NOT_REQUESTED,
                    LocationPermissionStatus.DENIED -> {
                        TextButton(onClick = requestLocationPermission) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Izinkan Lokasi")
                        }
                    }
                    LocationPermissionStatus.PERMANENTLY_DENIED -> {
                        TextButton(
                            onClick = {
                                val settingsIntent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                runCatching { context.startActivity(settingsIntent) }
                            }
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Pengaturan Lokasi")
                        }
                    }
                }
            }

            val locationStatus = when {
                locationPermissionStatus == LocationPermissionStatus.PERMANENTLY_DENIED ->
                    "Izin lokasi ditolak permanen. Buka Pengaturan aplikasi lalu aktifkan izin Lokasi."
                locationError != null -> locationError
                position != null -> position?.let { current ->
                    if (current.hasAccuracy()) {
                        "Akurasi lokasi: ${current.accuracy.roundToInt()} m"
                    } else {
                        "Lokasi ditemukan"
                    }
                }
                else -> null
            }
            locationStatus?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (locationPermissionStatus != LocationPermissionStatus.GRANTED || locationError != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (distances.isEmpty()) "Daftar Outlet" else "Outlet Terdekat",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            val filteredOutlets = outlets.filter { outlet ->
                outlet.name.contains(searchQuery, ignoreCase = true) ||
                outlet.address.contains(searchQuery, ignoreCase = true)
            }.sortedBy { distances[it.id] }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredOutlets, key = { it.id }) { outlet ->
                    OutletCard(
                        outlet = outlet,
                        distanceKm = distances[outlet.id],
                        isSelected = focusedOutlet?.id == outlet.id,
                        onDirectionsClick = { focusOnOutlet(outlet) },
                        onCallClick = {
                            val dialIntent = Intent(
                                Intent.ACTION_DIAL,
                                Uri.parse("tel:${outlet.phoneNumber}")
                            )
                            runCatching { context.startActivity(dialIntent) }
                        }
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

internal fun computeOutletNormalizedAnchor(outlet: Outlet, outlets: List<Outlet>): Pair<Float, Float> {
    if (outlets.size <= 1) return 0f to 0f
    val minLat = outlets.minOf { it.latitude }
    val maxLat = outlets.maxOf { it.latitude }
    val minLng = outlets.minOf { it.longitude }
    val maxLng = outlets.maxOf { it.longitude }
    val lngSpan = maxLng - minLng
    val latSpan = maxLat - minLat
    val nx = if (lngSpan > 1e-6) (((outlet.longitude - minLng) / lngSpan - 0.5) * 0.6).toFloat() else 0f
    // Higher latitude sits higher on screen (negative Y offset relative to center).
    val ny = if (latSpan > 1e-6) ((0.5 - (outlet.latitude - minLat) / latSpan) * 0.6).toFloat() else 0f
    return nx.coerceIn(-0.35f, 0.35f) to ny.coerceIn(-0.35f, 0.35f)
}

@Composable
fun DraggableMap(
    outlets: List<Outlet> = emptyList(),
    focusedOutlet: Outlet? = null,
    focusRequestCount: Int = 0,
    onResetView: () -> Unit = {}
) {
    val initialScale = 1.6f
    val scale = remember { Animatable(initialScale) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var mapWidth by remember { mutableFloatStateOf(0f) }
    var mapHeight by remember { mutableFloatStateOf(0f) }
    val coroutineScope = rememberCoroutineScope()

    fun clampOffset(targetScale: Float, x: Float, y: Float): Pair<Float, Float> {
        val maxX = mapWidth * (targetScale - 1f) / 2f
        val maxY = mapHeight * (targetScale - 1f) / 2f
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    suspend fun animateViewport(targetScale: Float, targetX: Float, targetY: Float, durationMs: Int = 700) {
        val clampedScale = targetScale.coerceIn(1f, 4f)
        val (clampedX, clampedY) = clampOffset(clampedScale, targetX, targetY)
        val spec = tween<Float>(durationMillis = durationMs, easing = FastOutSlowInEasing)
        coroutineScope {
            launch { scale.animateTo(clampedScale, spec) }
            launch { offsetX.animateTo(clampedX, spec) }
            launch { offsetY.animateTo(clampedY, spec) }
        }
    }

    LaunchedEffect(focusedOutlet, focusRequestCount, mapWidth, mapHeight) {
        val target = focusedOutlet ?: return@LaunchedEffect
        if (focusRequestCount <= 0 || mapWidth <= 0f || mapHeight <= 0f) return@LaunchedEffect
        val targetScale = 2.8f
        val (nx, ny) = computeOutletNormalizedAnchor(target, outlets)
        animateViewport(
            targetScale = targetScale,
            targetX = -nx * mapWidth * targetScale,
            targetY = -ny * mapHeight * targetScale,
            durationMs = 800
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF5F0F5))
            .onSizeChanged { size ->
                mapWidth = size.width.toFloat()
                mapHeight = size.height.toFloat()
                val (cx, cy) = clampOffset(scale.value, offsetX.value, offsetY.value)
                coroutineScope.launch {
                    offsetX.snapTo(cx)
                    offsetY.snapTo(cy)
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale.value * zoom).coerceIn(1f, 4f)
                    val (cx, cy) = clampOffset(nextScale, offsetX.value + pan.x, offsetY.value + pan.y)
                    coroutineScope.launch {
                        scale.snapTo(nextScale)
                        offsetX.snapTo(cx)
                        offsetY.snapTo(cy)
                    }
                }
            }
    ) {
        Image(
            painter = painterResource(R.drawable.peta),
            contentDescription = "Peta outlet SENORITA",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = offsetX.value
                translationY = offsetY.value
            }
        )

        if (focusedOutlet != null) {
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = focusedOutlet.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    coroutineScope.launch {
                        animateViewport(scale.value * 1.25f, offsetX.value, offsetY.value, 280)
                    }
                },
                modifier = Modifier.size(40.dp),
                containerColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Perbesar peta")
            }
            FloatingActionButton(
                onClick = {
                    coroutineScope.launch {
                        animateViewport(scale.value / 1.25f, offsetX.value, offsetY.value, 280)
                    }
                },
                modifier = Modifier.size(40.dp),
                containerColor = Color.White
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Perkecil peta")
            }
            FloatingActionButton(
                onClick = {
                    onResetView()
                    coroutineScope.launch {
                        animateViewport(initialScale, 0f, 0f, 500)
                    }
                },
                modifier = Modifier.size(40.dp),
                containerColor = Color.White
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reset peta")
            }
        }
    }
}

@Composable
fun OutletCard(
    outlet: Outlet,
    distanceKm: Double? = null,
    isSelected: Boolean = false,
    onDirectionsClick: () -> Unit = {},
    onCallClick: () -> Unit = {}
) {
    Card(
        onClick = onDirectionsClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 6.dp else 3.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = outlet.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (distanceKm != null) Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (distanceKm < 1.0) {
                            "${(distanceKm * 1000).roundToInt()} m"
                        } else {
                            String.format(Locale.forLanguageTag("id-ID"), "%,.1f km", distanceKm)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = outlet.address,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Jam Buka: ${outlet.openingHours} • Telp: ${outlet.phoneNumber}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isSelected) {
                    Button(
                        onClick = onDirectionsClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(imageVector = Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Petunjuk Arah", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDirectionsClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(imageVector = Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Petunjuk Arah", style = MaterialTheme.typography.labelMedium)
                    }
                }

                OutlinedButton(
                    onClick = onCallClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Hubungi Outlet", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun OutletLocationScreenPreview() {
    SENORITATheme {
        OutletLocationScreen(
            onBackClick = {}
        )
    }
}
