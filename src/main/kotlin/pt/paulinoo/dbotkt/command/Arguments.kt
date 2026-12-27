package pt.paulinoo.dbotkt.command

/** Validated option values of one command call. */
class Arguments(private val values: Map<String, Any>) {
    fun text(name: String): String? = values[name] as String?

    fun number(name: String): Int? = values[name] as Int?

    fun requireText(name: String): String = checkNotNull(text(name)) { "Option '$name' is missing" }

    fun requireNumber(name: String): Int = checkNotNull(number(name)) { "Option '$name' is missing" }

    companion object {
        val EMPTY = Arguments(emptyMap())
    }
}

/** The user typed something the command cannot accept; [message] explains it to them. */
class InvalidArgumentException(override val message: String) : Exception(message)

/** Turns the words after a prefix command into [Arguments], following the command's own options. */
object ArgumentParser {
    fun parse(
        options: List<CommandOption>,
        words: List<String>,
    ): Arguments {
        var remaining = words
        val values = mutableMapOf<String, Any>()
        for (option in options) {
            if (remaining.isEmpty()) {
                if (option.required) throw InvalidArgumentException("Missing `${option.name}`: ${option.description}.")
                break
            }
            when (option) {
                is CommandOption.Number -> {
                    values[option.name] = parseNumber(option, remaining.first())
                    remaining = remaining.drop(1)
                }
                is CommandOption.Text -> {
                    values[option.name] = parseText(option, remaining.joinToString(" "))
                    remaining = emptyList()
                }
            }
        }
        return Arguments(values)
    }

    private fun parseNumber(
        option: CommandOption.Number,
        word: String,
    ): Int {
        val number = word.toIntOrNull()
        if (number != null && number in option.range) return number
        val expected =
            if (option.range.last == Int.MAX_VALUE) {
                "a number from ${option.range.first}"
            } else {
                "a number between ${option.range.first} and ${option.range.last}"
            }
        throw InvalidArgumentException("`${option.name}` must be $expected.")
    }

    private fun parseText(
        option: CommandOption.Text,
        text: String,
    ): String {
        if (option.choices.isEmpty()) return text
        return option.choices.firstOrNull { it.id.equals(text, ignoreCase = true) || it.label.equals(text, ignoreCase = true) }?.id
            ?: throw InvalidArgumentException(
                "That is not a valid `${option.name}`. Choose one of: ${option.choices.joinToString { "`${it.id}`" }}.",
            )
    }
}
