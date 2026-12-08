package com.overdrive.app.artwork

import com.overdrive.app.model.DriveState
import com.overdrive.app.model.SceneKey
import com.overdrive.app.model.SceneStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal suspend fun observeRegionalScenes(
    drive: MutableStateFlow<DriveState>,
    cache: RegionalSceneCache,
    fetch: suspend (SceneKey) -> SceneDownload,
) {
    drive.map { it.hostedSceneKey }.distinctUntilChanged().collectLatest { key ->
        drive.update { if (it.hostedSceneKey == key) it.copy(sceneStatus = SceneStatus.Idle) else it }
        if (key == null || drive.value.cachedScene?.key == key) return@collectLatest
        var retryMillis = 30_000L
        while (drive.value.hostedSceneKey == key) {
            drive.update { if (it.hostedSceneKey == key) it.copy(sceneStatus = SceneStatus.Loading) else it }
            try {
                val download = fetch(key)
                if (drive.value.hostedSceneKey != key) return@collectLatest
                // Finish the disk/state swap together even if selection changes during the write.
                withContext(NonCancellable) {
                    val cached = withContext(Dispatchers.IO) { cache.replace(key, download) }
                    drive.update {
                        it.copy(cachedScene = cached, sceneStatus = if (it.hostedSceneKey == key) SceneStatus.Idle else it.sceneStatus)
                    }
                }
                return@collectLatest
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val issue = (failure as? ArtworkRequestException)?.issue
                drive.update { if (it.hostedSceneKey == key) it.copy(sceneStatus = SceneStatus.Unavailable) else it }
                if (issue == ArtworkIssue.Input || issue == ArtworkIssue.Safety) return@collectLatest
                delay(if (issue == ArtworkIssue.DailyLimit) 300_000L else retryMillis)
                retryMillis = (retryMillis * 2).coerceAtMost(300_000L)
            }
        }
    }
}
