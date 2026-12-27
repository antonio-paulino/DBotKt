package pt.paulinoo.dbotkt.settings

/** Decides which command prefixes apply: a server's own prefix replaces the global ones. */
class PrefixResolver(
    private val settings: GuildSettingsStore,
    private val globalPrefixes: List<String>,
) {
    // Longest first, so "!!" is matched before "!".
    private val globalByLength = globalPrefixes.sortedByDescending { it.length }

    /** The prefix to show in help and usage messages. */
    fun primary(guildId: Long?): String = customPrefix(guildId) ?: globalPrefixes.first()

    /** Returns [content] without its prefix, or null when it does not start with one. */
    fun stripPrefix(
        guildId: Long,
        content: String,
    ): String? {
        val candidates = customPrefix(guildId)?.let(::listOf) ?: globalByLength
        return candidates.firstOrNull { content.startsWith(it) }?.let { content.removePrefix(it) }
    }

    private fun customPrefix(guildId: Long?): String? = guildId?.let { settings.get(it).prefix }
}
