package pt.paulinoo.dbotkt.settings

import pt.paulinoo.dbotkt.audio.EqualizerPreset
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GuildSettingsStoreTest {
    private val directory = Files.createTempDirectory("guild-settings")
    private val file = directory.resolve("settings.json")

    @AfterTest
    fun cleanUp() {
        directory.toFile().deleteRecursively()
    }

    @Test
    fun persistsAndReloadsAllFields() {
        val saved = GuildSettings(prefix = "a\"b\\c", volume = 80, equalizer = EqualizerPreset.ROCK)
        GuildSettingsStore(file).update(123) { saved }
        assertEquals(saved, GuildSettingsStore(file).get(123))
    }

    @Test
    fun readsFilesWrittenByEarlierVersions() {
        Files.writeString(file, """{"1":{"prefix":"?","volume":30,"equalizer":"bass_boost"},"2":{"equalizer":"flat"}}""")
        val store = GuildSettingsStore(file)
        assertEquals(GuildSettings("?", 30, EqualizerPreset.BASS_BOOST), store.get(1))
        assertEquals(GuildSettings(), store.get(2))
    }

    @Test
    fun returnsDefaultsForUnknownGuild() {
        assertEquals(GuildSettings(), GuildSettingsStore(file).get(999))
    }

    @Test
    fun keepsAnUnreadableFileInsteadOfOverwritingIt() {
        Files.writeString(file, "{ not json")
        GuildSettingsStore(file).update(1) { it.copy(volume = 10) }
        assertEquals("{ not json", Files.readString(directory.resolve("settings.json.corrupt")))
        assertEquals(10, GuildSettingsStore(file).get(1).volume)
    }

    @Test
    fun failedWritesChangeNothing() {
        // A directory in place of the file makes the final move fail.
        val store = GuildSettingsStore(file)
        Files.createDirectories(file.resolve("child"))
        assertTrue(runCatching { store.update(1) { it.copy(volume = 10) } }.isFailure)
        assertEquals(null, store.get(1).volume)
    }
}
