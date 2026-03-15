package com.example.mygpsdashboard

import kotlinx.serialization.Serializable

@Serializable
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val speed: Float,
    val altitude: Double
)
