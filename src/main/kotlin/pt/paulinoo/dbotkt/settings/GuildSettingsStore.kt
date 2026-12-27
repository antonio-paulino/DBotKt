package pt.paulinoo.dbotkt.settings

import net.dv8tion.jda.api.utils.data.DataObject
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.audio.EqualizerPreset
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe JSON store for per-guild settings. Reads come from memory; every update rewrites
 * the file atomically, which is cheap because settings rarely change.
 */
class GuildSettingsStore(private val path: Path) {
    private val logger = LoggerFactory.getLogger(GuildSettingsStore::class.java)
    private val settings = ConcurrentHashMap<Long, GuildSettings>()
    private val writeLock = Any()

    init {
        load()
    }

    fun get(guildId: Long): GuildSettings = settings[guildId] ?: GuildSettings()

    /** Applies [transform] to the guild's settings and persists the result, or throws and changes nothing. */
    fun update(
        guildId: Long,
        transform: (GuildSettings) -> GuildSettings,
    ): GuildSettings =
        synchronized(writeLock) {
            val updated = transform(get(guildId))
            persist(settings + (guildId to updated))
            settings[guildId] = updated
            updated
        }

    private fun load() {
        if (!Files.exists(path)) return
        try {
            val json = DataObject.fromJson(Files.readString(path))
            for (key in json.keys()) {
                val guildId = key.toLongOrNull() ?: continue
                settings[guildId] = decode(json.getObject(key))
            }
            logger.info("Loaded settings for {} guild(s) from {}", settings.size, path)
        } catch (e: Exception) {
            settings.clear()
            preserveUnreadableFile(e)
        }
    }

    /** The next update would overwrite an unreadable file, so move it aside for manual recovery. */
    private fun preserveUnreadableFile(cause: Exception) {
        val backup = path.resolveSibling("${path.fileName}.corrupt")
        try {
            Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING)
            logger.error("Could not read guild settings; kept the file as {} and starting empty", backup, cause)
        } catch (e: IOException) {
            cause.addSuppressed(e)
            logger.error("Could not read guild settings from {}; starting empty", path, cause)
        }
    }

    private fun persist(all: Map<Long, GuildSettings>) {
        val json = DataObject.empty()
        all.forEach { (guildId, guildSettings) -> json.put(guildId.toString(), encode(guildSettings)) }

        path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        val temporary = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(temporary, json.toString())
        try {
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun encode(value: GuildSettings): DataObject =
        DataObject.empty().apply {
            value.prefix?.let { put("prefix", it) }
            value.volume?.let { put("volume", it) }
            put("equalizer", value.equalizer.id)
        }

    private fun decode(json: DataObject): GuildSettings =
        GuildSettings(
            prefix = json.getString("prefix", null),
            volume = if (json.isNull("volume")) null else json.getInt("volume"),
            equalizer = json.getString("equalizer", null)?.let(EqualizerPreset::fromId) ?: EqualizerPreset.FLAT,
        )
}
