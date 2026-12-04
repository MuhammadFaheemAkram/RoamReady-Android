package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.Serializable

/**
 * The public catalog (7A): GET /cities, /cities/{id}, /cities/{id}/places,
 * /places/{id}, and the same objects inside a city pack.
 *
 * The first fields are the ones v1's fake service returned, unchanged (the
 * server kept them on purpose). The new ones have defaults, so an older
 * server, or a field added later, never breaks the parsing
 * (Json { ignoreUnknownKeys = true } in NetworkModule).
 */
@Serializable
data class CityDto(
    val id: String,
    val name: String,
    val country: String,
    val description: String,
    val imageUrl: String,
    val travelTips: List<String>,
    // New in the API:
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** The city's clock ("Europe/Lisbon"): trip days are counted in it (7B). */
    val timeZone: String = "UTC",
    val placeCount: Int = 0,
    /** Goes up by one whenever the city or one of its places changes. */
    val version: Int = 0,
)

@Serializable
data class PlaceDto(
    val id: String,
    val cityId: String,
    val name: String,
    val description: String,
    /** LANDMARK, MUSEUM, FOOD, NATURE, SHOPPING, CULTURE (the app's PlaceCategory). */
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** "© OpenStreetMap contributors" for imported places (the ODbL asks for it), else null. */
    val attribution: String? = null,
)

/**
 * GET /packs/manifest: which pack of each city is current.
 *
 *   {"format": 2, "packs": [{"cityId": "lisbon", "version": 7, "sha256": "3f9c…",
 *                            "url": "/static/packs/lisbon.3f9c….json.gz", ...}]}
 *
 * `format` is the pack's JSON layout. This app reads format 2 (SUPPORTED_PACK_FORMAT);
 * a newer one means "update the app".
 */
@Serializable
data class PackManifestDto(
    val format: Int,
    val packs: List<PackEntryDto>,
)

@Serializable
data class PackEntryDto(
    val cityId: String,
    val cityName: String,
    val version: Int,
    /** SHA-256 (hex) of the UNCOMPRESSED JSON: checked after gunzip. */
    val sha256: String,
    /** Immutable: this URL never changes its bytes. Relative to the server ("/static/packs/…"). */
    val url: String,
    val bytes: Long,
    val gzipBytes: Long,
    val placeCount: Int,
)

/** One downloaded pack, after gunzip: the city and ALL its places, as the API returns them. */
@Serializable
data class CityPackDto(
    val format: Int,
    val city: CityDto,
    val places: List<PlaceDto>,
)

const val SUPPORTED_PACK_FORMAT = 2
