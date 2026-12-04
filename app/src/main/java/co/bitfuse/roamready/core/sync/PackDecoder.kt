package co.bitfuse.roamready.core.sync

import co.bitfuse.roamready.core.network.dto.CityPackDto
import co.bitfuse.roamready.core.network.dto.SUPPORTED_PACK_FORMAT
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json

/**
 * Turns a downloaded pack file into a city and its places (7A). Pure JVM
 * code (no Android): unit-tested with real pack bytes.
 *
 *   lisbon.3f9c….json.gz  --gunzip-->  JSON bytes  --SHA-256-->  must equal the manifest's sha256
 *                                                  --parse-->    {"format": 2, "city": {...}, "places": [...]}
 *
 * WHY CHECK THE HASH? The manifest came from our API; the file may come from
 * a CDN, a proxy, a half-finished download. The hash proves the bytes are
 * exactly the ones the server built: anything else is refused BEFORE it
 * replaces a single row. (The hash is of the JSON, not the gzip: the same
 * content always has the same hash, however it was compressed.)
 *
 * A pack is at most a few hundred KB, so it's handled in memory.
 */
object PackDecoder {

    fun decode(gzipBytes: ByteArray, expectedSha256: String, json: Json): CityPackDto {
        val jsonBytes = try {
            GZIPInputStream(ByteArrayInputStream(gzipBytes)).use { it.readBytes() }
        } catch (error: IOException) {
            // Not gzip at all, or cut short (a download that stopped half-way).
            throw PackIntegrityException("A city pack couldn't be read (${error.message}). It was not installed; the next sync downloads it again.")
        }
        val actual = sha256Hex(jsonBytes)
        if (!actual.equals(expectedSha256, ignoreCase = true)) {
            throw PackIntegrityException(
                "A city pack failed its check (expected ${expectedSha256.take(12)}…, got ${actual.take(12)}…). " +
                    "It was not installed; the next sync downloads it again.",
            )
        }
        val pack = json.decodeFromString(CityPackDto.serializer(), jsonBytes.toString(Charsets.UTF_8))
        if (pack.format != SUPPORTED_PACK_FORMAT) throw PackFormatException(pack.format)
        return pack
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            hex.append(String.format("%02x", byte))
        }
        return hex.toString()
    }
}

/** The bytes aren't the ones the manifest promised. */
class PackIntegrityException(message: String) : Exception(message)

/** The server sends a pack layout this app version can't read. */
class PackFormatException(format: Int) :
    Exception("The server sends city packs of format $format; this app reads format $SUPPORTED_PACK_FORMAT. Please update the app.")
