package pt.paulinoo.dbotkt.audio

enum class LoopMode(val id: String, val displayName: String) {
    NONE("off", "Off"),
    SINGLE("track", "Track"),
    QUEUE("queue", "Queue"),
    ;

    fun next(): LoopMode = entries[(ordinal + 1) % entries.size]
}
