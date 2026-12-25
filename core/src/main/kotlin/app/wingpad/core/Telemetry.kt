package app.wingpad.core

enum class GameState { UNKNOWN, MENU, LOADING, IN_GAME }
enum class Movement { UNKNOWN, ON_FOOT, EVA, SEATED }
enum class CrewRole { NONE, PILOT, GUNNER, CREW }
enum class OperatorMode { NONE, INACTIVE, FLIGHT, COMBAT, TURRET, MISSILE, SCANNING, MINING, QUANTUM, REFUEL, SALVAGE }
enum class MasterMode { NAV, SCM, STEALTH }
enum class QuantumState { OFF, IDLE, ALIGNING, TRAVELING, COOLDOWN }
enum class WarningLevel { NOMINAL, OFF, MINOR, MAJOR }
enum class WarningLamp { PWR, WPN, THR, SHLD, COOL, QDRV, RADR, PROX, HIT, MISL }

/** The systems of a ship that can be switched on and off, as the game groups them. */
enum class PowerSystem { POWER_PLANTS, ENGINES, WEAPONS, SHIELD_GENERATORS, SHIELD_EMITTERS, COOLERS, SENSORS, LIFE_SUPPORT, GRAVITY }

data class Lamp(val lamp: WarningLamp, val level: WarningLevel, val flashing: Boolean)

/** A level with its maximum. [ratio] is null when the game reports no maximum. */
data class Level(val current: Float, val max: Float) {
    val ratio: Float? get() = if (max > 0f) (current / max).coerceIn(0f, 1f) else null
}

data class Flight(
    val speed: Float,
    val altitude: Float?,
    val radarAltitude: Float?,
    val verticalSpeed: Float?,
    val atmosphere: Float,
    val heading: Float,
    val gForce: Level?,
    val hydrogenFuel: Float,
    val quantumFuel: Float?,
    val boostEngaged: Boolean,
    val boostReserve: Float,
    val boostCritical: Boolean,
    val landed: Boolean,
)

data class Quantum(
    val state: QuantumState,
    val spool: Float,
    val calibration: Float,
    val destination: String?,
    val etaSeconds: Float?,
    val remainingMeters: Double?,
)

data class Ship(
    val name: String,
    val manufacturer: String,
    val flight: Flight?,
    val shield: Float?,
    /** Front, back, left, right; or front, back; or one bubble. */
    val shieldFaces: List<Float>,
    val hull: Float?,
    val masterMode: MasterMode?,
    val masterModeReady: Boolean,
    val quantum: Quantum?,
    val lamps: List<Lamp>,
    /** Which systems are on. Empty when the game does not tell. */
    val power: Map<PowerSystem, Boolean> = emptyMap(),
)

/** Weapons of one kind that are in the same condition. [inGroup] tells whether the active group fires them. */
data class Gun(val name: String, val count: Int, val powered: Boolean, val ready: Boolean, val inGroup: Boolean)

data class Weapons(
    val group: String,
    val ready: Int,
    val total: Int,
    val decoys: Int?,
    val noise: Int?,
    val guns: List<Gun> = emptyList(),
)

data class Vitals(
    val health: Level,
    val oxygen: Level,
    val hunger: Level,
    val thirst: Level,
    val bodyTemperature: Float,
    val heartRate: Float,
    val outsideTemperature: Float?,
    val radiation: Float?,
    val breathable: Boolean?,
    /** In multiples of standard gravity. */
    val gravity: Float?,
    /** In atmospheres. */
    val pressure: Float?,
    /** From 0 for sober to 3 for overdosed. */
    val intoxication: Int,
)

data class Pilot(
    val name: String,
    val movement: Movement,
    val role: CrewRole,
    val operatorMode: OperatorMode,
    val credits: Long,
    val crimeStat: Int,
    val location: List<String>,
    val jurisdiction: String?,
    val armistice: Boolean,
    val vitals: Vitals?,
    /** Null unless seated. */
    val seat: String? = null,
)

data class Contract(
    val title: String,
    val giver: String,
    val objective: String?,
    val completed: Int,
    val total: Int,
    val endsAtUnixMs: Long?,
)

/** Everything the app shows, taken from one telemetry frame plus what earlier frames announced. */
data class Telemetry(
    val sequence: Long,
    val gameTimeUnixMs: Long,
    val game: GameState,
    val ship: Ship?,
    val weapons: Weapons?,
    val pilot: Pilot?,
    val contract: Contract?,
    val dead: Boolean,
    /** How often the player has gone down since the connection began. The game does not tell when it ends. */
    val downs: Int = 0,
    /** On/off state of the system that an action switches, by action name. */
    val toggles: Map<String, Boolean>,
    /** Null while "Game Telemetry Debug Info" is off in the game. */
    val tech: Tech? = null,
)
