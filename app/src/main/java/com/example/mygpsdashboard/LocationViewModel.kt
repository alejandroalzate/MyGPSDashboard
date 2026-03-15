package com.example.mygpsdashboard

import android.location.Location
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel for managing location data and tracking state.
 */
class LocationViewModel(private val repository: LocationRepository) : ViewModel() {
    private val _latitude = MutableStateFlow(0.0)
    val latitude = _latitude.asStateFlow()

    private val _longitude = MutableStateFlow(0.0)
    val longitude = _longitude.asStateFlow()

    private val _speed = MutableStateFlow(0.0f)
    val speed = _speed.asStateFlow()

    private val _maxSpeed = MutableStateFlow(0.0f)
    val maxSpeed = _maxSpeed.asStateFlow()

    private val _avgSpeed = MutableStateFlow(0.0f)
    val avgSpeed = _avgSpeed.asStateFlow()

    private val _altitude = MutableStateFlow(0.0)
    val altitude = _altitude.asStateFlow()

    private val _totalDistance = MutableStateFlow(0.0f)
    val totalDistance = _totalDistance.asStateFlow()

    private val _locationHistory = MutableStateFlow<List<LocationData>>(emptyList())
    val locationHistory = _locationHistory.asStateFlow()

    private val _isTracking = MutableStateFlow(false)
    val isTracking = _isTracking.asStateFlow()

    init {
        refreshHistory()
    }

    fun setTrackingState(tracking: Boolean) {
        _isTracking.value = tracking
    }

    /**
     * Updates the current live location values.
     */
    fun updateLiveLocation(lat: Double, lon: Double, spd: Float, alt: Double) {
        _latitude.value = lat
        _longitude.value = lon
        _speed.value = spd
        _altitude.value = alt
        
        if (spd > _maxSpeed.value) {
            _maxSpeed.value = spd
        }
    }

    /**
     * Refreshes the location history and stats from the repository.
     */
    fun refreshHistory() {
        val history = repository.loadLocationHistory()
        _locationHistory.value = history
        _totalDistance.value = calculateTotalDistance(history)
        _maxSpeed.value = history.maxOfOrNull { it.speed } ?: _maxSpeed.value
        _avgSpeed.value = if (history.isNotEmpty()) history.map { it.speed }.average().toFloat() else 0.0f
        
        // If we don't have a live location yet, use the last one from history
        if (history.isNotEmpty() && _latitude.value == 0.0) {
            val last = history.last()
            _latitude.value = last.latitude
            _longitude.value = last.longitude
            _speed.value = last.speed
            _altitude.value = last.altitude
        }
    }

    private fun calculateTotalDistance(history: List<LocationData>): Float {
        var distance = 0f
        if (history.size < 2) return 0f
        for (i in 0 until history.size - 1) {
            val results = FloatArray(1)
            Location.distanceBetween(
                history[i].latitude, history[i].longitude,
                history[i+1].latitude, history[i+1].longitude,
                results
            )
            distance += results[0]
        }
        return distance
    }

    /**
     * Clears the location history and resets stats.
     */
    fun clearHistory() {
        _locationHistory.value = emptyList()
        _totalDistance.value = 0f
        _maxSpeed.value = 0f
        _avgSpeed.value = 0f
        _latitude.value = 0.0
        _longitude.value = 0.0
        _speed.value = 0.0f
        _altitude.value = 0.0
        repository.saveLocationHistory(emptyList())
    }
}
