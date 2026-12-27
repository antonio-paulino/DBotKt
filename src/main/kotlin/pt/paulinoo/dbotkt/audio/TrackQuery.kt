package pt.paulinoo.dbotkt.audio

/** What a user asked to play: a link, loaded as is, or words to search YouTube for. */
data class TrackQuery(val identifier: String, val isSearch: Boolean) {
    companion object {
        private const val YOUTUBE_SEARCH = "ytsearch:"
        private val urlRegex = Regex("""https?://[^\s<>]+""", RegexOption.IGNORE_CASE)

        /** Uses the first link found in [input], or searches for the whole text when there is none. */
        fun parse(input: String): TrackQuery {
            val url = urlRegex.find(input)?.value
            return if (url != null) {
                TrackQuery(url, isSearch = false)
            } else {
                TrackQuery(YOUTUBE_SEARCH + input.trim(), isSearch = true)
            }
        }
    }
}
