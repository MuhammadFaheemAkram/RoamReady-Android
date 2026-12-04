package co.bitfuse.roamready.core.testing

import kotlinx.serialization.json.Json

/**
 * The API's REAL answers, recorded from the dev server (7A) into
 * src/test/resources/contract/. If the server changes a field, these
 * tests fail here, not in a traveller's hands.
 */
object Contract {
    /** The same Json settings as the app (NetworkModule.provideJson). */
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun text(name: String): String = bytes(name).toString(Charsets.UTF_8)

    fun bytes(name: String): ByteArray {
        val stream = requireNotNull(Contract::class.java.classLoader?.getResourceAsStream("contract/$name")) {
            "Missing fixture contract/$name"
        }
        return stream.use { it.readBytes() }
    }
}
