package pt.paulinoo.dbotkt.command

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ArgumentParserTest {
    private val query = CommandOption.Text("query", "What to play")
    private val level = CommandOption.Number("level", "Level", 0..200)
    private val preset = CommandOption.Text("preset", "Preset", choices = listOf(Choice("bass_boost", "Bass Boost")))

    private fun parse(
        options: List<CommandOption>,
        text: String,
    ) = ArgumentParser.parse(options, text.split(" ").filter { it.isNotEmpty() })

    @Test
    fun textTakesAllRemainingWords() {
        assertEquals("never gonna give", parse(listOf(query), "never gonna give").requireText("query"))
        val mixed = parse(listOf(level, query), "5 two words")
        assertEquals(5, mixed.requireNumber("level"))
        assertEquals("two words", mixed.requireText("query"))
    }

    @Test
    fun missingOptionsFailOnlyWhenRequired() {
        assertFailsWith<InvalidArgumentException> { parse(listOf(query), "") }
        assertNull(parse(listOf(query.copy(required = false)), "").text("query"))
    }

    @Test
    fun numbersMustBeInRange() {
        assertEquals(200, parse(listOf(level), "200").requireNumber("level"))
        listOf("201", "-1", "abc").forEach { assertFailsWith<InvalidArgumentException> { parse(listOf(level), it) } }
    }

    @Test
    fun choicesMatchByIdOrLabel() {
        listOf("bass_boost", "BASS_BOOST", "bass boost").forEach {
            assertEquals("bass_boost", parse(listOf(preset), it).requireText("preset"))
        }
        val error = assertFailsWith<InvalidArgumentException> { parse(listOf(preset), "nope") }
        assertContains(error.message, "bass_boost")
    }
}
