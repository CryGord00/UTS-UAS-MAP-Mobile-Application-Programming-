package com.senorita.app.data.remote.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
@Serializable
data class SupabaseOutlet(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("address") val address: String,
    @SerialName("distance_km") val distanceKm: Double = 0.0,
    @SerialName("opening_hours") val openingHours: String = "",
    @SerialName("phone_number") val phoneNumber: String = "",
    @SerialName("latitude") val latitude: Double,
    @SerialName("longitude") val longitude: Double
)