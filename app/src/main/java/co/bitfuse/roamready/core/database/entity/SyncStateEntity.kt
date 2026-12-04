package co.bitfuse.roamready.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The sync's bookmarks (7A). ONE row (id = 1).
 *
 * pullCursor: where the last pull stopped (opaque, from the server). Kept in
 * ROOM, not DataStore, on purpose: it is written in the SAME transaction as
 * the changes it covers. A crash can't save the cursor without the changes
 * (they would be skipped forever) or the changes without the cursor (they
 * would just come again: harmless).
 *
 * manifestEtag: the pack manifest's ETag, for If-None-Match (a 304 = nothing new).
 * lastError: the last thing the server refused (shown in the Sync Center).
 */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val pullCursor: String? = null,
    val manifestEtag: String? = null,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
) {
    companion object {
        const val SINGLE_ROW = 1
    }
}
