package com.overdrive.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.overdrive.app.maps.AndroidRoadMaps
import com.overdrive.app.maps.MapPlace
import com.overdrive.app.maps.PlaceSearch
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class OfflineMapsViewModel(
    private val maps: AndroidRoadMaps,
    private val places: PlaceSearch,
) : ViewModel() {
    val state = maps.state
    private var download: Job? = null

    suspend fun search(query: String): List<MapPlace> = places.search(query)

    fun download(place: MapPlace) {
        if (download?.isActive == true) return
        download = viewModelScope.launch { maps.download(place) }
    }

    fun cancelDownload() {
        download?.cancel()
    }

    fun remove(id: String) {
        viewModelScope.launch { maps.remove(id) }
    }
}
