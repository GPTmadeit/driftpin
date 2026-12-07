package com.gptmadeit.driftpin.store

import android.content.Context
import com.gptmadeit.driftpin.geo.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Place(val name: String, val lat: Double, val lng: Double) {
    val latLng: LatLng get() = LatLng(lat, lng)
}

/** Saved teleport destinations, persisted as JSON in SharedPreferences. */
class PlacesStore(context: Context) {

    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _places = MutableStateFlow(load())
    val places: StateFlow<List<Place>> = _places

    private fun load(): List<Place> = runCatching {
        prefs.getString("list", null)?.let { json.decodeFromString<List<Place>>(it) }
    }.getOrNull() ?: emptyList()

    private fun persist(list: List<Place>) {
        _places.value = list
        prefs.edit().putString("list", json.encodeToString(list)).apply()
    }

    fun add(name: String, at: LatLng) {
        val clean = name.trim().ifBlank { "%.4f, %.4f".format(at.lat, at.lng) }
        persist(_places.value.filterNot { it.name == clean } + Place(clean, at.lat, at.lng))
    }

    fun remove(place: Place) = persist(_places.value - place)
}
