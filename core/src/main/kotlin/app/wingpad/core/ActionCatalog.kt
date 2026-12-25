package app.wingpad.core

import java.util.Locale

enum class ActionGroup { SHIP, DOORS, MODES, FLIGHT, IFCS, POWER, WEAPONS, MINING, SALVAGE, SCAN, PLAYER, COMMS, EMOTES, OTHER }

/** How an action is presented. The game itself supplies only the technical name. */
data class ActionInfo(
    val name: String,
    val group: ActionGroup,
    val english: String,
    val german: String,
    /** The button must be held before it sends, because the action cannot be taken back. */
    val confirm: Boolean,
) {
    fun label(locale: Locale): String = if (locale.language == Locale.GERMAN.language) german else english
}

/** Labels and groups for the known actions. */
object ActionCatalog {
    val all: List<ActionInfo> by lazy(::load)
    private val byName: Map<String, ActionInfo> by lazy { all.associateBy(ActionInfo::name) }

    /** Never fails: a later game version may offer actions that this app does not know. */
    fun info(action: String): ActionInfo = byName[action] ?: run {
        val label = action.removePrefix("v_").replace('_', ' ').replaceFirstChar { it.titlecase(Locale.ROOT) }
        ActionInfo(action, ActionGroup.OTHER, label, label, confirm = false)
    }

    private fun load(): List<ActionInfo> {
        val stream = checkNotNull(ActionCatalog::class.java.getResourceAsStream("/app/wingpad/core/actions.tsv")) {
            "actions.tsv is missing from the build"
        }
        return stream.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                val cells = line.split('\t')
                require(cells.size == 5) { "malformed catalogue line: $line" }
                ActionInfo(cells[0], ActionGroup.valueOf(cells[1].uppercase(Locale.ROOT)), cells[2], cells[3], cells[4] == "c")
            }.toList()
        }
    }
}
