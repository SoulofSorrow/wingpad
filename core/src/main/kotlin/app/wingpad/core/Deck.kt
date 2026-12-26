package app.wingpad.core

/** Names a page of the deck. */
sealed interface PageKey

/** The pages every player has. */
enum class DeckPage : PageKey { FLIGHT, ASSIST, COMBAT, SHIP, MINING, SALVAGE, SCAN, ON_FOOT, EMOTES }

/** A page the player has made. */
data class OwnKey(val id: String) : PageKey

/** Which buttons each page holds, in order. [own] are the pages of the player. */
data class DeckLayout(val pages: Map<DeckPage, List<String>>, val own: List<OwnPage> = listOf(FIRST_OWN)) {
    val keys: List<PageKey> get() = DeckPage.entries + own.map { OwnKey(it.id) }

    fun buttons(page: PageKey): List<String> = when (page) {
        is DeckPage -> pages[page].orEmpty()
        is OwnKey -> own.find { it.id == page.id }?.actions.orEmpty()
    }

    fun rename(page: OwnKey, name: String): DeckLayout = copy(own = own.map { if (it.id == page.id) it.copy(name = name) else it })

    fun delete(page: OwnKey): DeckLayout = copy(own = own.filter { it.id != page.id })

    fun add(page: PageKey, action: String): DeckLayout =
        if (action in buttons(page)) this else with(page, buttons(page) + action)

    fun remove(page: PageKey, action: String): DeckLayout = with(page, buttons(page) - action)

    /** Moves a button by [offset] places; a move past either end stops there. */
    fun move(page: PageKey, action: String, offset: Int): DeckLayout {
        val from = buttons(page).indexOf(action)
        if (from < 0) return this
        val rest = buttons(page).toMutableList().apply { removeAt(from) }
        rest.add((from + offset).coerceIn(0, rest.size), action)
        return with(page, rest)
    }

    /** Puts a button where [target] is now. */
    fun moveTo(page: PageKey, action: String, target: String): DeckLayout =
        with(page, buttons(page).movedTo({ it == action }, { it == target }))

    fun reset(page: PageKey): DeckLayout = with(page, DEFAULT.buttons(page))

    /** The pages without the own ones, one line per page: `PAGE:action,action`. */
    fun encode(): String = pages.entries.joinToString("\n") { (page, actions) -> "${page.name}:${actions.joinToString(",")}" }

    private fun with(page: PageKey, actions: List<String>) = when (page) {
        is DeckPage -> copy(pages = pages + (page to actions))
        is OwnKey -> copy(own = own.map { if (it.id == page.id) it.copy(actions = actions) else it })
    }

    companion object {
        /** The page "Own" that every player starts with. */
        private val FIRST_OWN = OwnPage("own", "")

        /**
         * Reads [encode]'s output. Unknown pages are dropped and missing ones get their defaults.
         * [own] is the output of [encodeOwnPages]. Up to version 0.8 there was a single own page,
         * stored as `OWN` in [text]; it is taken over while [own] is missing.
         */
        fun decode(text: String?, own: String? = null): DeckLayout {
            val stored = text.orEmpty().lines().associate { line ->
                line.substringBefore(':') to line.substringAfter(':', "").split(',').filter(String::isNotBlank).distinct()
            }
            return DeckLayout(
                pages = DeckPage.entries.mapNotNull { page -> (stored[page.name] ?: DEFAULT.pages[page])?.let { page to it } }.toMap(),
                own = own?.let(::decodeOwnPages) ?: listOf(FIRST_OWN.copy(actions = stored["OWN"].orEmpty())),
            )
        }

        val DEFAULT: DeckLayout = DeckLayout(
            linkedMapOf(
                DeckPage.FLIGHT to listOf(
                    "v_toggle_landing_system", "v_atc_request", "v_lights", "v_vtol_toggle",
                    "v_master_mode_cycle", "v_toggle_qdrive_engagement", "v_ifcs_vector_decoupling_toggle",
                    "v_ifcs_throttle_swap_mode", "v_ifcs_speed_limiter_toggle", "v_ifcs_toggle_gforce_safety",
                    "v_flightready", "v_toggle_docking_request", "v_set_mining_mode", "v_set_salvage_mode",
                    "v_set_scan_mode", "v_eject",
                ),
                DeckPage.ASSIST to listOf(
                    "v_ifcs_vector_decoupling_toggle", "v_ifcs_toggle_gforce_safety", "v_ifcs_toggle_esp",
                    "v_ifcs_stability_toggle", "v_ifcs_command_toggle", "v_ifcs_proximity_assist_toggle",
                    "v_ifcs_gravity_compensation_toggle", "v_ifcs_wind_compensation_toggle",
                    "v_ifcs_throttle_swap_mode", "v_ifcs_speed_limiter_toggle", "v_ifcs_speed_limiter_down",
                    "v_ifcs_speed_limiter_up", "v_transform_cycle", "v_flight_advanced_hud_toggle",
                    "v_ifcs_reset_gmeter_max", "v_ifcs_core_toggle",
                ),
                DeckPage.COMBAT to listOf(
                    "v_set_guns_mode", "v_weapon_gimbals_state_toggle", "v_weapon_staggered_fire_toggle",
                    "v_ifcs_toggle_esp", "v_power_toggle_shields", "v_power_toggle_weapons",
                    "v_power_toggle_thrusters", "v_weapon_pip_toggle_lead_lag",
                    "v_weapon_pip_prec_line_toggle", "v_ifcs_vector_decoupling_toggle", "v_set_flight_mode", "v_eject",
                ),
                DeckPage.SHIP to listOf(
                    "v_toggle_all_doors", "v_toggle_all_doorlocks", "v_toggle_all_portlocks", "v_lights",
                    "v_power_toggle", "v_power_toggle_shields", "v_power_toggle_weapons", "v_power_toggle_thrusters",
                    "v_light_amplification_toggle", "v_target_hail", "v_enter_remote_turret_1", "v_enter_remote_turret_2",
                    "v_emergency_exit", "v_self_destruct",
                ),
                DeckPage.MINING to listOf(
                    "v_mining_use_consumable1", "v_mining_use_consumable2", "v_mining_use_consumable3",
                    "v_mining_use_permanent_modifier", "v_toggle_mining_laser_type", "v_invoke_ping",
                    "v_jettison_volatile_cargo", "v_set_flight_mode",
                ),
                DeckPage.SALVAGE to listOf(
                    "v_salvage_toggle_gimbal_mode", "v_salvage_reset_gimbal", "v_salvage_focus_all_heads",
                    "v_salvage_focus_left", "v_salvage_focus_right", "v_salvage_focus_fracture",
                    "v_salvage_focus_disintegrate", "v_salvage_cycle_modifiers_focused",
                    "v_salvage_increase_beam_spacing", "v_salvage_decrease_beam_spacing",
                    "v_salvage_toggle_beam_spacing_axis", "v_set_flight_mode",
                ),
                DeckPage.SCAN to listOf(
                    "v_invoke_ping", "v_scanning_trigger_scan", "v_inc_scan_focus_level", "v_dec_scan_focus_level",
                    "v_set_flight_mode",
                ),
                DeckPage.ON_FOOT to listOf(
                    "mobiglas", "v_starmap", "pc_pit_inventory", "toggle_flashlight", "toggleEquipHelmet", "visor_wipe",
                    "foip_pushtotalk", "foip_pushtotalk_proximity", "foip_cyclechannel",
                ),
                DeckPage.EMOTES to listOf(
                    "emote_wave", "emote_salute", "emote_agree", "emote_disagree", "emote_point", "emote_come",
                    "emote_dance", "emote_laugh", "emote_clap", "emote_cheer", "emote_bow", "emote_sit",
                ),
            ),
        )
    }
}

/** The page that fits what the character is doing, or null when the frame does not tell. */
fun suggestedPage(telemetry: Telemetry?): DeckPage? {
    val pilot = telemetry?.pilot ?: return null
    if (pilot.movement == Movement.ON_FOOT || pilot.movement == Movement.EVA) return DeckPage.ON_FOOT
    if (telemetry.ship == null && pilot.role == CrewRole.NONE) return null
    when (pilot.operatorMode) {
        OperatorMode.MINING -> return DeckPage.MINING
        OperatorMode.SALVAGE -> return DeckPage.SALVAGE
        OperatorMode.SCANNING -> return DeckPage.SCAN
        OperatorMode.COMBAT, OperatorMode.MISSILE, OperatorMode.TURRET -> return DeckPage.COMBAT
        else -> Unit
    }
    return when (pilot.role) {
        CrewRole.PILOT -> DeckPage.FLIGHT
        CrewRole.GUNNER -> DeckPage.COMBAT
        CrewRole.CREW -> DeckPage.SHIP
        CrewRole.NONE -> null
    }
}

/**
 * Follows the situation, but keeps a page the player opened until the situation changes.
 * This changes only what is shown; it never sends an action.
 */
data class PageFollower(val page: PageKey = DeckPage.FLIGHT, private val lastSuggestion: DeckPage? = null) {
    fun opened(page: PageKey): PageFollower = copy(page = page)

    fun suggest(suggestion: DeckPage?): PageFollower =
        if (suggestion == null || suggestion == lastSuggestion) this else PageFollower(suggestion, suggestion)
}
