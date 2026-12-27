package pt.paulinoo.dbotkt.command

/** All commands, looked up by name or alias regardless of letter case. */
class CommandRegistry(val commands: List<Command>) {
    private val byName: Map<String, Command> =
        buildMap {
            for (command in commands) {
                for (name in listOf(command.spec.name) + command.spec.aliases) {
                    require(put(name.lowercase(), command) == null) { "Two commands are named '$name'" }
                }
            }
        }

    fun find(name: String): Command? = byName[name.lowercase()]
}
