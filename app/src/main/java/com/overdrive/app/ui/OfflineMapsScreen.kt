package com.overdrive.app.ui

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.overdrive.app.R
import com.overdrive.app.maps.MapDownloadError
import com.overdrive.app.maps.MapPlace
import java.io.IOException
import kotlinx.coroutines.delay

@Composable
internal fun OfflineMapsScreen(viewModel: OfflineMapsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember(query) { mutableStateOf<List<MapPlace>?>(null) }
    var searchFailed by remember(query) { mutableStateOf(false) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val links = LocalUriHandler.current
    val hasQuery = query.trim().length >= 2

    LaunchedEffect(query) {
        if (hasQuery) {
            delay(150)
            try {
                results = viewModel.search(query)
            } catch (_: IOException) {
                searchFailed = true
            }
        }
    }

    Scaffold { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                TextButton(onClick = onBack) { Text(stringResource(R.string.maps_back)) }
                Text(stringResource(R.string.offline_maps), style = MaterialTheme.typography.headlineLarge)
                Text(
                    stringResource(R.string.maps_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (state.loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            state.downloading?.let { pending ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.maps_downloading, pending.name))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = viewModel::cancelDownload) { Text(stringResource(R.string.maps_cancel)) }
                    }
                }
            }
            state.error?.let { error ->
                item {
                    Text(stringResource(mapErrorText(error)), color = MaterialTheme.colorScheme.error)
                }
            }
            item {
                Text(stringResource(R.string.maps_saved), style = MaterialTheme.typography.titleMedium)
                if (state.maps.isEmpty() && !state.loading) {
                    Text(stringResource(R.string.maps_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.maps, key = { "saved/${it.id}" }) { map ->
                MapRow(
                    name = map.name,
                    detail = listOf(
                        map.detail,
                        stringResource(R.string.maps_span, map.spanKm, map.spanKm),
                        Formatter.formatShortFileSize(context, map.bytes),
                    )
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    action = R.string.maps_remove,
                    enabled = !state.loading && state.downloading == null,
                    onAction = { viewModel.remove(map.id) },
                )
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { if (it.length <= 100) query = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.maps_search)) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                if (!hasQuery) {
                    Text(stringResource(R.string.maps_search_help), style = MaterialTheme.typography.bodySmall)
                } else if (searchFailed) {
                    Text(stringResource(R.string.maps_search_failed), color = MaterialTheme.colorScheme.error)
                } else if (results == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                } else if (results?.isEmpty() == true) {
                    Text(stringResource(R.string.maps_no_matches), style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(results.orEmpty(), key = { "result/${it.id}" }) { place ->
                MapRow(
                    name = place.name,
                    detail = place.detail,
                    action = if (state.maps.any { it.id == place.id }) R.string.maps_refresh else R.string.maps_download,
                    enabled = !state.loading && state.downloading == null,
                    onAction = {
                        focus.clearFocus()
                        viewModel.download(place)
                    },
                )
            }
            item {
                TextButton(onClick = { links.openUri("https://www.openstreetmap.org/copyright") }) {
                    Text(stringResource(R.string.road_map_credit))
                }
                TextButton(onClick = { links.openUri("https://www.geonames.org/about.html") }) {
                    Text(stringResource(R.string.maps_place_credit))
                }
            }
        }
    }
}

@Composable
private fun MapRow(name: String, detail: String, action: Int, enabled: Boolean, onAction: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            if (action == R.string.maps_remove) {
                TextButton(onClick = onAction, enabled = enabled) { Text(stringResource(action)) }
            } else {
                Button(onClick = onAction, enabled = enabled) { Text(stringResource(action)) }
            }
        }
    }
}

private fun mapErrorText(error: MapDownloadError): Int = when (error) {
    MapDownloadError.Network -> R.string.maps_error_network
    MapDownloadError.ProviderUnavailable -> R.string.maps_error_provider
    MapDownloadError.AreaTooDense -> R.string.maps_error_dense
    MapDownloadError.NoMappedLimits -> R.string.maps_error_no_limits
    MapDownloadError.Storage -> R.string.maps_error_storage
    MapDownloadError.TooManyMaps -> R.string.maps_error_storage_limit
    MapDownloadError.InvalidArea -> R.string.maps_error_invalid
}
