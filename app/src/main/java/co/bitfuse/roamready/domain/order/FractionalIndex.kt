package co.bitfuse.roamready.domain.order

/**
 * SORT KEYS FOR TRIP STOPS (7A): a line-by-line port of the API's
 * app/domain/fractional_index.py, so the phone computes the same keys
 * offline that the server would.
 *
 * WHY NOT `position: Int` (what v1 of this app stored)? Moving one stop
 * renumbered all the others, so two people reordering offline would collide.
 * A sort key is a fraction between 0 and 1 written in base 62 ("V" = 0.V):
 * between any two keys there is always room for another one, so a move
 * changes ONE stop and never renumbers the rest.
 *
 *     keyBetween(null, null)  -> "V"     the first stop
 *     keyBetween("V", null)   -> "W"     at the end
 *     keyBetween(null, "V")   -> "F"     at the start
 *     keyBetween("V", "W")    -> "VV"    between two neighbours
 *
 * Stops are shown ORDER BY sortKey, id in BYTE order: "B" < "a". Kotlin's
 * String.compareTo and SQLite's default (BINARY) collation both compare that
 * way, so Room's ORDER BY and the server's agree.
 *
 * Android analogy: like the `order` strings some drag-and-drop list
 * libraries keep, instead of indexes.
 */
object FractionalIndex {
    const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val BASE = 62
    const val MAX_KEY_LENGTH = 64
    const val FIRST_KEY = "V" // the middle digit: room on both sides

    /** 1..64 digits from DIGITS, not ending in "0" (the server's rule). */
    fun isValidKey(key: String): Boolean {
        if (key.isEmpty() || key.length > MAX_KEY_LENGTH) return false
        if (key.last() == DIGITS[0]) return false
        for (character in key) {
            if (DIGITS.indexOf(character) < 0) return false
        }
        return true
    }

    /**
     * The key for a stop placed between [before] and [after] (null = the start / the end).
     * Throws IllegalArgumentException for invalid keys, or when before >= after.
     */
    fun keyBetween(before: String?, after: String?): String {
        require(before == null || isValidKey(before)) { "invalid key '$before'" }
        require(after == null || isValidKey(after)) { "invalid key '$after'" }
        if (before != null && after != null) {
            require(before < after) { "'$before' is not before '$after'" }
        }
        return when {
            before == null && after == null -> FIRST_KEY
            after == null -> keyAfter(before!!)
            before == null -> midpoint("", after)
            else -> midpoint(before, after)
        }
    }

    /** [count] increasing keys for a fresh list (the v1 -> v2 migration). */
    fun keysFor(count: Int): List<String> {
        val keys = mutableListOf<String>()
        var previous: String? = null
        repeat(count) {
            val key = keyBetween(previous, null)
            keys += key
            previous = key
        }
        return keys
    }

    /**
     * "Add at the end", the common case: increase the first digit that can
     * be increased and drop the rest ("V" -> "W", "Vk" -> "W", "zz" -> "zz1").
     * Keeps keys short: 30 appends fit in one digit after "V".
     */
    private fun keyAfter(key: String): String {
        for (index in key.indices) {
            val value = DIGITS.indexOf(key[index])
            if (value < BASE - 1) return key.substring(0, index) + DIGITS[value + 1]
        }
        return key + DIGITS[1]
    }

    /**
     * A key strictly between [low] and [high] (null = above every key;
     * low "" = below every key). Greenspan's midpoint, as on the server:
     *   1. skip the digits both share ("Vb".."Vk" -> "V" + mid("b", "k"));
     *   2. first digits far enough apart: the digit halfway;
     *   3. adjacent digits: high's first digit alone if high is longer,
     *      otherwise low's digit + a key above the rest of low.
     */
    private fun midpoint(low: String, high: String?): String {
        if (high != null) {
            var shared = 0
            while (true) {
                val lowDigit = if (shared < low.length) low[shared] else DIGITS[0]
                if (lowDigit != high[shared]) break
                shared += 1
            }
            if (shared > 0) {
                val lowRest = if (shared < low.length) low.substring(shared) else ""
                return high.substring(0, shared) + midpoint(lowRest, high.substring(shared))
            }
        }

        val lowValue = if (low.isNotEmpty()) DIGITS.indexOf(low[0]) else 0
        val highValue = if (high != null) DIGITS.indexOf(high[0]) else BASE

        if (highValue - lowValue > 1) return DIGITS[(lowValue + highValue) / 2].toString()
        if (high != null && high.length > 1) return high[0].toString()
        val lowRest = if (low.length > 1) low.substring(1) else ""
        return DIGITS[lowValue].toString() + midpoint(lowRest, null)
    }
}
