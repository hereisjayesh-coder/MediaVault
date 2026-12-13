package com.mediavault.app.download

import com.mediavault.core.database.dao.MediaItemDao
import com.mediavault.core.database.entity.MediaItemEntity
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow

class FakeMediaItemDao : MediaItemDao {

    private val state = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val all: List<MediaItemEntity> get() = state.value

    override suspend fun upsert(item: MediaItemEntity) {
        state.value = state.value.filterNot { it.id == item.id } + item
    }

    override suspend fun update(item: MediaItemEntity) {
        state.value = state.value.map { if (it.id == item.id) item else it }
    }

    override suspend fun delete(item: MediaItemEntity) {
        state.value = state.value.filterNot { it.id == item.id }
    }

    override suspend fun resetWatchHistory() {
        state.value = state.value.map { it.copy(lastPlaybackPositionMs = 0, lastWatchedAtEpochMs = null) }
    }

    override suspend fun getById(id: String): MediaItemEntity? = state.value.firstOrNull { it.id == id }

    override fun observeAll() = state
    override fun observeRecent(limit: Int) = state.map { it.sortedByDescending { row -> row.addedAtEpochMs }.take(limit) }

    override fun observeFavorites() = MutableStateFlow(state.value.filter { it.isFavorite })

    override suspend fun getBySourceDownloadTaskIds(taskIds: List<String>): List<MediaItemEntity> =
        state.value.filter { it.sourceDownloadTaskId in taskIds }

    override suspend fun getRecentlyWatched(limit: Int): List<MediaItemEntity> =
        state.value.filter { it.lastWatchedAtEpochMs != null }.sortedByDescending { it.lastWatchedAtEpochMs }.take(limit)
}
