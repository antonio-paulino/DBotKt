package pt.paulinoo.dbotkt.lyrics

/** One version of a track's lyrics, as listed by LRCLIB. */
data class Lyrics(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String?,
    val durationSeconds: Double,
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?,
) {
    val hasSynced: Boolean get() = !syncedLyrics.isNullOrBlank()
    val hasText: Boolean get() = hasSynced || !plainLyrics.isNullOrBlank()
}

/** Every version found, and the one that fits the track best. */
data class LyricsMatches(val all: List<Lyrics>, val best: Lyrics?)
