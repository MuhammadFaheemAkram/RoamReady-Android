package co.bitfuse.roamready.domain.model

data class SyncState(
    val isOnline: Boolean,
    val isSyncing: Boolean,
    val lastSuccessfulSync: Long?,
    val lastFailedSync: Long?,
    val cacheStatus: CacheStatus,
    val cachedCitiesCount: Int,
    val cachedPlacesCount: Int,
    val savedPlacesCount: Int,
    /** 7A: changes in the outbox, not yet accepted by the server. */
    val pendingLocalChangesCount: Int = 0,
    /** 7A: the last thing the server refused or the last sync error, for the Sync Center. */
    val lastError: String? = null,
)

data class SyncLog(
    val id: Long,
    val timestamp: Long,
    val operation: String,
    val isSuccess: Boolean,
    val message: String,
)
