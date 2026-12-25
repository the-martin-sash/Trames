package app.slipnet.trames.core

/**
 * Trames: which stored profile a line of an updated subscription belongs to.
 *
 * Comparing whole links is not enough: 3x-ui picks a random REALITY short id
 * and writes the traffic left into the name on every request, so each update
 * looked like new profiles — chains and the automatic choice's exclusions,
 * which refer to profile ids, broke. DNS tunnel profiles carry no link at all.
 *
 * Pure Kotlin (desktop-testable).
 */
object SubscriptionSync {
    /** What matters for matching; [link] is "" for the built-in tunnel types. */
    data class Item(val type: String, val link: String, val domain: String, val name: String)

    /** Link parameters that may differ between two downloads of the same connection. */
    private val VOLATILE = setOf("sid", "spx", "fp")

    /** wg-quick keys only the client uses: the user may tune them in the editor. */
    private val CLIENT_ONLY = setOf("jc", "jmin", "jmax", "i1", "i2", "i3", "i4", "i5", "dns", "mtu")

    /** The same for two versions of one connection. */
    fun identity(item: Item): String {
        val link = item.link.trim()
        if (link.isEmpty()) return item.type + "|" + item.domain.lowercase()
        if (AwgConf.looksLikeConf(link)) {
            return item.type + "|" + (AwgConf.parseOrNull(link)?.privateKey ?: link)
        }
        val body = link.substringBefore('#')
        val query = body.substringAfter('?', "").split('&')
            .filter { it.isNotEmpty() && it.substringBefore('=').lowercase() !in VOLATILE }
            .sorted().joinToString("&")
        return item.type + "|" + body.substringBefore('?') + "?" + query
    }

    /**
     * For every fresh item the index of the stored one it updates, or null for
     * a new one. Exact links first, then the same connection, then the same
     * type and name (the server got a new key or address). Each stored item is
     * used once; the ones left over are gone from the subscription.
     */
    fun match(stored: List<Item>, fresh: List<Item>): List<Int?> {
        val result = arrayOfNulls<Int>(fresh.size)
        val free = stored.indices.toMutableSet()
        fun pass(key: (Item) -> String?) {
            for (i in fresh.indices) {
                if (result[i] != null) continue
                val k = key(fresh[i]) ?: continue
                val found = free.firstOrNull { key(stored[it]) == k } ?: continue
                result[i] = found
                free.remove(found)
            }
        }
        pass { if (it.link.isEmpty()) null else it.type + "|" + it.link }
        pass { identity(it) }
        pass { if (it.name.isBlank()) null else it.type + "|" + it.name }
        return result.toList()
    }

    /** The AmneziaWG text to keep: the user's own if only client-side settings differ. */
    fun mergeAwg(stored: String, fresh: String): String {
        val a = AwgConf.parseOrNull(stored) ?: return fresh
        val b = AwgConf.parseOrNull(fresh) ?: return stored
        fun server(c: AwgConf) = c.copy(
            awg = c.awg.filterKeys { it !in CLIENT_ONLY }, dns = emptyList(), mtu = 0, name = ""
        )
        return if (server(a) == server(b)) stored else fresh
    }
}
