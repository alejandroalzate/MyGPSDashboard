package com.example.mygpsdashboard

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Repository for handling location data persistence.
 */
class LocationRepository(context: Context) {
    private val sharedPreferences = context.getSharedPreferences("location_data", Context.MODE_PRIVATE)

    /**
     * Saves the location history to SharedPreferences.
     */
    fun saveLocationHistory(history: List<LocationData>) {
        val jsonString = Json.encodeToString(ListSerializer(LocationData.serializer()), history)
        sharedPreferences.edit().putString("location_history", jsonString).apply()
    }

    /**
     * Loads the location history from SharedPreferences.
     */
    fun loadLocationHistory(): List<LocationData> {
        val jsonString = sharedPreferences.getString("location_history", null)
        return if (jsonString != null) {
            try {
                Json.decodeFromString(ListSerializer(LocationData.serializer()), jsonString)
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
    }
}
