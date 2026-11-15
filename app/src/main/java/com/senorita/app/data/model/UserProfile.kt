package com.senorita.app.data.model

data class UserProfile(
    val id: String = "",
    val name: String,
    val email: String,
    val phone: String,
    val pointsBalance: Int = 1000
)
