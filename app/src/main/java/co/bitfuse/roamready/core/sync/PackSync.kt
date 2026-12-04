package co.bitfuse.roamready.core.sync

import androidx.room.withTransaction
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.entity.CityPackEntity
import co.bitfuse.roamready.core.database.entity.SyncStateEntity
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.PackManifestDto
import co.bitfuse.roamready.core.network.dto.SUPPORTED_PACK_FORMAT
import co.bitfuse.roamready.core.network.orThrow
import co.bitfuse.roamready.data.mapper.toEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/** What a pack check did, for the sync log. */
data class PackReport(
    /** true: the manifest was a 304 (nothing changed since the last check). */
    val unchanged: Boolean,
    val downloadedCities: List<String> = emptyList(),
    val downloadedBytes: Long = 0,
    val removedCities: Int = 0,
) {
    fun summary(): String = when {
        unchanged -> "City packs: up to date (304)"
        downloadedCities.isEmpty() && removedCities == 0 -> "City packs: up to date"
        else -> buildString {
            append("City packs: ")
            if (downloadedCities.isNotEmpty()) {
                append("${downloadedCities.joinToString()} downloaded (${downloadedBytes / 1024} KB)")
            }
            if (removedCities > 0) {
                if (downloadedCities.isNotEmpty()) append(", ")
                append("$removedCities retired")
            }
        }
    }
}

/**
 * "SYNC ALL" IS PACK DOWNLOADS (7A). v1 asked a fake service for every city
 * and every place, every time. Now:
 *
 *   1. GET /packs/manifest with If-None-Match: <the ETag we have>
 *        304 -> nothing changed anywhere: ONE tiny request, done
 *        200 -> for each city: is its sha256 the one we hold?
 *   2. Only the cities whose sha256 changed: download the pack file
 *      (immutable, served by nginx / a CDN), gunzip, check the hash
 *      (PackDecoder), and replace the city and its places in ONE transaction
 *   3. A city that left the manifest was retired: removed here too (saved
 *      places and trips keep their own snapshots)
 *
 * The new ETag is saved only when EVERY pack is installed: if one download
 * fails, the next check gets a 200 again (not a 304) and retries it.
 *
 * Android analogy: like checking an app's version before downloading the
 * APK, per city.
 */
@Singleton
class PackSync @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val database: RoamReadyDatabase,
    private val clock: Clock,
) {
    /** [onlyCityId]: refresh one city (City details' refresh); null = every city. */
    suspend fun sync(onlyCityId: String? = null): PackReport {
        val state = database.syncStateDao().get() ?: SyncStateEntity()
        val installed = database.cityPackDao().getAll().associateBy { it.cityId }
        // No pack installed (a fresh install, or the cache was cleared): ask
        // for the full manifest, whatever ETag we remember.
        val etag = if (installed.isEmpty()) null else state.manifestEtag

        val response = apiCall(json) {
            val answer = api.getPackManifest(etag)
            if (answer.code() != HTTP_NOT_MODIFIED) answer.orThrow()
            answer
        }
        if (response.code() == HTTP_NOT_MODIFIED) {
            confirmCatalog()
            return PackReport(unchanged = true)
        }
        val manifest: PackManifestDto = response.body() ?: error("The pack manifest was empty")
        if (manifest.format != SUPPORTED_PACK_FORMAT) throw PackFormatException(manifest.format)

        val downloaded = mutableListOf<String>()
        var downloadedBytes = 0L
        for (entry in manifest.packs) {
            if (onlyCityId != null && entry.cityId != onlyCityId) continue
            if (installed[entry.cityId]?.sha256 == entry.sha256) continue // the usual case

            val bytes = apiCall(json) { api.downloadPack(entry.url).use { it.bytes() } }
            val pack = PackDecoder.decode(bytes, entry.sha256, json)
            val now = clock.currentTimeMillis()
            database.withTransaction {
                database.cityDao().upsertCity(pack.city.toEntity(now))
                database.placeDao().deleteForCity(entry.cityId)
                database.placeDao().upsertPlaces(pack.places.map { it.toEntity(now) })
                database.cityPackDao().upsert(
                    CityPackEntity(entry.cityId, entry.sha256, entry.version, bytes.size.toLong(), now),
                )
            }
            downloaded += entry.cityName
            downloadedBytes += bytes.size
        }

        var removed = 0
        if (onlyCityId == null) {
            // Retired cities (or v1's cities the server doesn't have).
            val current = manifest.packs.map { it.cityId }.toSet()
            val local = database.cityDao().getAllIds()
            database.withTransaction {
                for (cityId in local) {
                    if (cityId in current) continue
                    database.placeDao().deleteForCity(cityId)
                    database.cityDao().delete(cityId)
                    database.cityPackDao().delete(cityId)
                    removed += 1
                }
                // Every pack is installed: from now on, an unchanged manifest is a 304.
                val newEtag = response.headers()["ETag"]
                val latest = database.syncStateDao().get() ?: SyncStateEntity()
                database.syncStateDao().upsert(latest.copy(manifestEtag = newEtag))
            }
        }
        confirmCatalog()
        return PackReport(unchanged = false, downloadedCities = downloaded, downloadedBytes = downloadedBytes, removedCities = removed)
    }

    /** The server just confirmed our copy: the cache-status chip turns FRESH. */
    private suspend fun confirmCatalog() {
        val now = clock.currentTimeMillis()
        database.withTransaction {
            database.cityDao().markAllConfirmed(now)
            database.placeDao().markAllConfirmed(now)
        }
    }

    private companion object {
        const val HTTP_NOT_MODIFIED = 304
    }
}
