package app.wingpad.core

/** An instrument panel the player can place in the cockpit. */
enum class PanelId {
    FLIGHT, LAMPS, SHIP, QUANTUM, WEAPONS, POWER, PILOT, VITALS, LOCATION, CONTRACT, VERDICT, COMPUTER, CONNECTION, SERVER;

    /** Whether the panel has something to show. */
    fun hasData(telemetry: Telemetry): Boolean = when (this) {
        FLIGHT -> telemetry.ship?.flight != null
        LAMPS -> telemetry.ship?.lamps?.isNotEmpty() == true
        SHIP -> telemetry.ship != null
        QUANTUM -> telemetry.ship?.quantum != null
        WEAPONS -> telemetry.ship != null && telemetry.weapons != null
        POWER -> telemetry.ship?.power?.isNotEmpty() == true
        PILOT, LOCATION, CONTRACT -> telemetry.pilot != null
        VITALS -> telemetry.pilot?.vitals != null
        VERDICT, COMPUTER, CONNECTION, SERVER -> telemetry.tech != null
    }
}

/** A panel in its place. A [wide] one takes the whole width instead of one column. */
data class PlacedPanel(val id: PanelId, val wide: Boolean = false)

/** Which panels the cockpit shows, in order, and how large. [size] counts steps from the normal size. */
data class PanelLayout(val panels: List<PlacedPanel>, val size: Int = 0) {
    val scale: Float get() = 1f + size * SIZE_STEP
    val missing: List<PanelId> get() = PanelId.entries - panels.map { it.id }.toSet()

    fun add(id: PanelId): PanelLayout = if (id in missing) copy(panels = panels + PlacedPanel(id)) else this

    fun remove(id: PanelId): PanelLayout = copy(panels = panels.filter { it.id != id })

    fun toggleWide(id: PanelId): PanelLayout = copy(panels = panels.map { if (it.id == id) it.copy(wide = !it.wide) else it })

    /** Puts a panel where [target] is now; the ones in between close the gap. */
    fun moveTo(id: PanelId, target: PanelId): PanelLayout = copy(panels = panels.movedTo({ it.id == id }, { it.id == target }))

    /** Moves a panel by [offset] places; a move past either end stops there. */
    fun move(id: PanelId, offset: Int): PanelLayout {
        val from = panels.indexOfFirst { it.id == id }
        val target = panels.getOrNull((from + offset).coerceIn(panels.indices.takeIf { !it.isEmpty() } ?: return this)) ?: return this
        return moveTo(id, target.id)
    }

    fun resize(steps: Int): PanelLayout = copy(size = (size + steps).coerceIn(SIZES))

    /** `size|ID,ID+,ID|version`; a plus marks a wide panel. */
    fun encode(): String = "$size|" + panels.joinToString(",") { it.id.name + if (it.wide) "+" else "" } + "|$VERSION"

    companion object {
        val SIZES: IntRange = -3..5
        private const val SIZE_STEP = 0.1f

        private const val VERSION = 2

        /** The default before the power panel, saved without a version. */
        private val FIRST_DEFAULT =
            listOf(PanelId.FLIGHT, PanelId.LAMPS, PanelId.SHIP, PanelId.QUANTUM, PanelId.WEAPONS).map { PlacedPanel(it) }

        val DEFAULT = PanelLayout(FIRST_DEFAULT + PlacedPanel(PanelId.POWER))

        /** Reads [encode]'s output. Unknown panels are dropped; unreadable text gives the default. */
        fun decode(text: String?): PanelLayout {
            val parts = text.orEmpty().split('|')
            val size = parts[0].toIntOrNull()?.takeIf { parts.size > 1 } ?: return DEFAULT
            val panels = parts[1].split(',').mapNotNull { part ->
                val id = PanelId.entries.find { it.name == part.removeSuffix("+") } ?: return@mapNotNull null
                PlacedPanel(id, wide = part.endsWith('+'))
            }
            // Whoever never touched the cockpit gets the new panel, too.
            if (parts.size == 2 && panels == FIRST_DEFAULT) return DEFAULT.resize(size)
            return PanelLayout(panels.distinctBy { it.id }, size.coerceIn(SIZES))
        }
    }
}

/** How a tablet shares its screen. [ratio] is the part of the first half. */
data class SplitLayout(val ratio: Float = 0.53f, val deckFirst: Boolean = false) {
    fun resized(ratio: Float): SplitLayout = copy(ratio = if (ratio.isFinite()) ratio.coerceIn(MIN, 1 - MIN) else this.ratio)

    /** The two halves keep their sizes when they change places. */
    fun swapped(): SplitLayout = SplitLayout(1 - ratio, !deckFirst)

    private companion object {
        const val MIN = 0.3f
    }
}

/** Moves the [moving] element to the place of the [target] element. */
internal fun <T> List<T>.movedTo(moving: (T) -> Boolean, target: (T) -> Boolean): List<T> {
    val from = indexOfFirst(moving)
    val to = indexOfFirst(target)
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}
