package co.bitfuse.roamready.core.sync

import co.bitfuse.roamready.core.network.dto.PackManifestDto
import co.bitfuse.roamready.core.testing.Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackDecoderTest {
    private val manifest = Contract.json.decodeFromString(PackManifestDto.serializer(), Contract.text("packs_manifest.json"))
    private val lisbon = manifest.packs.first { it.cityId == "lisbon" }

    /** A REAL pack file, downloaded from the dev API with its manifest. */
    @Test
    fun `a real pack decodes, and its hash is the manifest's`() {
        val pack = PackDecoder.decode(Contract.bytes("pack_lisbon.json.gz.bin"), lisbon.sha256, Contract.json)
        assertEquals(2, pack.format)
        assertEquals("lisbon", pack.city.id)
        assertEquals(lisbon.placeCount, pack.places.size)
        assertTrue(pack.places.all { it.cityId == "lisbon" && it.latitude != 0.0 })
        assertEquals("Europe/Lisbon", pack.city.timeZone)
    }

    @Test
    fun `bytes that aren't the promised ones are refused before anything is installed`() {
        val bytes = Contract.bytes("pack_lisbon.json.gz.bin")
        val wrongHash = "0".repeat(64)
        val failure = runCatching { PackDecoder.decode(bytes, wrongHash, Contract.json) }.exceptionOrNull()
        assertTrue(failure is PackIntegrityException)
    }

    @Test
    fun `sha256 is lowercase hex`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            PackDecoder.sha256Hex(ByteArray(0)),
        )
    }
}
