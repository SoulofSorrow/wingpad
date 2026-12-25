package app.wingpad.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Api.TriggerGameActionStatus
import sc.game.telemetry.v1.Types
import sc.game.telemetry.v1.Types.VehicleAnnunciator.AnnunciatorState
import sc.game.telemetry.v1.Types.VehicleComponentDeploymentState
import kotlin.math.PI
import kotlin.math.sin

/**
 * A made-up game that reacts to actions, for the demo mode, the mock server and the tests.
 * Thread safe. Time is passed in, so the same time always gives the same instruments.
 */
class DemoGame {
    private val lock = Any()
    private val switches = mutableMapOf(
        "v_lights" to true,
        "v_toggle_landing_system" to false,
        "v_vtol_toggle" to false,
        "v_toggle_all_doors" to false,
        "v_toggle_all_doorlocks" to true,
        "v_power_toggle_thrusters" to true,
        "v_power_toggle_weapons" to true,
        "v_power_toggle_shields" to true,
        "v_ifcs_vector_decoupling_toggle" to false,
        "v_ifcs_toggle_esp" to true,
        "v_ifcs_toggle_gforce_safety" to true,
        "v_ifcs_throttle_swap_mode" to false,
        "v_ifcs_speed_limiter_toggle" to false,
        "v_ifcs_gravity_compensation_toggle" to true,
        "v_ifcs_proximity_assist_toggle" to true,
        "v_ifcs_stability_toggle" to true,
        "v_ifcs_wind_compensation_toggle" to true,
        "v_ifcs_command_toggle" to false,
        "v_ifcs_core_toggle" to true,
        "v_weapon_gimbals_state_toggle" to true,
        "v_weapon_staggered_fire_toggle" to false,
        "v_weapon_pip_prec_line_toggle" to true,
        "v_weapon_pip_toggle_lead_lag" to false,
        "v_light_amplification_toggle" to false,
    )
    private var scm = false
    private var seated = true
    private var mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_FLIGHT
    private var leftSeatAtMs = 0L
    private var downedReported = true
    private var sequence = 0L
    private val lastPress = mutableMapOf<String, Long>()

    val actions: List<GameAction> = ActionCatalog.all.map { GameAction(it.name, it.name in HOLDABLE) }

    fun trigger(action: String, holdMs: Int?, atMs: Long): TriggerGameActionStatus = synchronized(lock) {
        val known = actions.find { it.name == action }
            ?: return TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_UNKNOWN_ACTION
        if (holdMs != null && holdMs > 0 && !known.holdable) {
            return TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED
        }
        val previous = lastPress[action]
        if (previous != null && atMs - previous < REPEAT_GAP_MS) {
            return TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED
        }
        lastPress[action] = atMs
        if (action.startsWith("v_") && action != "v_starmap" && !seated) {
            return TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE
        }
        apply(action, atMs)
        TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK
    }

    private fun apply(action: String, atMs: Long) {
        switches[action]?.let { switches[action] = !it }
        when (action) {
            "v_power_toggle" -> {
                val systems = listOf("v_power_toggle_thrusters", "v_power_toggle_weapons", "v_power_toggle_shields")
                val on = systems.any { switches[it] == false }
                systems.forEach { switches[it] = on }
            }
            "v_master_mode_cycle" -> scm = !scm
            "v_master_mode_set_scm" -> scm = true
            "v_master_mode_set_nav" -> scm = false
            "v_set_flight_mode" -> mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_FLIGHT
            "v_set_guns_mode" -> mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_COMBAT
            "v_set_mining_mode" -> mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_MINING
            "v_set_salvage_mode" -> mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_SALVAGE
            "v_set_scan_mode" -> mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_SCANNING
            "v_eject", "v_emergency_exit" -> {
                seated = false
                leftSeatAtMs = atMs
                downedReported = false
            }
        }
    }

    fun frame(atMs: Long): TelemetryStreamResponse = synchronized(lock) {
        if (!seated && atMs - leftSeatAtMs > ON_FOOT_MS) {
            seated = true
            mode = Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_FLIGHT
        }
        val seconds = atMs / 1000.0
        val frame = TelemetryStreamResponse.newBuilder()
        frame.setHeader(Types.FrameHeader.newBuilder().setSequence(++sequence).setGameTimeUnixMs(EPOCH_MS + atMs))
        frame.setGame(
            Types.GameFrame.newBuilder().setState(Types.GameState.GAME_STATE_IN_GAME).setGameMode("SC_Default")
                .setDebug(debug(seconds)),
        )
        frame.actor = actor(seconds)
        if (seated) {
            frame.setVehicle(Types.VehicleFrame.newBuilder().setState(vehicle(seconds)))
            frame.weapons = weapons()
        }
        if (!seated && !downedReported && atMs - leftSeatAtMs > DOWNED_AFTER_MS) {
            downedReported = true
            val downed = Types.GameEvent.newBuilder().setType(Types.GameEvent.GameEventType.GAME_EVENT_TYPE_ACTOR_DOWNED)
            frame.setEvents(Types.EventsFrame.newBuilder().addEvents(downed))
        }
        return frame.build()
    }

    /** From 30 to 45 seconds of each minute the server is slow. */
    private fun debug(seconds: Double): Types.GameDebugInfo {
        val slow = seconds % 60 in 30.0..45.0
        val fps = wave(seconds, 11.0, 58.0, 84.0)
        return Types.GameDebugInfo.newBuilder()
            .setFps(fps).setFrameTimeMs(1_000 / fps).setMainThreadMs(700 / fps).setRenderThreadMs(520 / fps).setGpuMs(930 / fps)
            .setVram(Types.VideoMemory.newBuilder().setUsedMb(7_340).setBudgetMb(11_200))
            .setNetwork(
                Types.NetworkStats.newBuilder().setPingMs(wave(seconds, 13.0, 28.0, 46.0))
                    .setPacketLossPercent(if (slow) 0.6f else 0f).setBitsPerSecondIn(1_900_000).setBitsPerSecondOut(140_000),
            )
            .setServer(
                Types.ServerPerformance.newBuilder().setFps(if (slow) 9f else wave(seconds, 17.0, 24.0, 30.0))
                    .setMinFrameTimeMs(33f).setMaxFrameTimeMs(if (slow) 260f else 48f).setHitchCount(if (slow) 7 else 0),
            )
            .setShardId("demo-shard-1").setShardName("Demo EU 010")
            .build()
    }

    private fun on(action: String): Boolean = switches.getValue(action)

    private fun available(active: Boolean): Types.Availability =
        Types.Availability.newBuilder().setEnabled(true).setActive(active).build()

    private fun vehicle(seconds: Double): Types.VehicleState {
        val ship = Types.VehicleState.newBuilder()
            .setName("Demo Pathfinder")
            .setManufacturer("WingPad Demo Yard")
            .setType(Types.VehicleType.VEHICLE_TYPE_SPACESHIP)
            .setLightsEnabled(on("v_lights"))
            .setHealth(0.92f)
        ship.setDoors(
            Types.VehicleDoorState.newBuilder()
                .setOpenState(
                    if (on("v_toggle_all_doors")) Types.VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_OPENED
                    else Types.VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_CLOSED,
                )
                .setLockState(
                    if (on("v_toggle_all_doorlocks")) Types.VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_LOCKED
                    else Types.VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_UNLOCKED,
                ),
        )
        ship.setPower(
            Types.VehiclePowerState.newBuilder()
                .setPowerplants(true).setCoolers(true).setLifeSupport(true).setGravityGenerators(true).setSensors(true)
                .setEngines(on("v_power_toggle_thrusters"))
                .setWeapons(on("v_power_toggle_weapons"))
                .setShieldGenerators(on("v_power_toggle_shields"))
                .setShieldEmitters(on("v_power_toggle_shields")),
        )

        // Once a minute the demo plays through the emergencies.
        val minute = seconds % 60
        val missile = minute in 20.0..26.0
        val hurt = minute in 32.0..35.0
        val weak = minute in 44.0..50.0
        val powered = if (on("v_power_toggle_shields")) 1f else 0f
        val front = powered * when {
            weak -> 0.08f
            hurt -> 0.52f
            else -> wave(seconds, 14.0, 0.74, 1.0)
        }
        val rest = powered * if (weak) 0.2f else 1f
        ship.setShields(
            Types.VehicleShields.newBuilder().setLevel((front + 3 * rest) / 4)
                .addAllFaces(listOf(front, rest, rest * 0.86f, rest)),
        )
        ship.setMasterMode(
            Types.VehicleMasterModeState.newBuilder().setSpooled(true).setMode(
                if (scm) Types.VehicleMasterMode.VEHICLE_MASTER_MODE_SCM
                else Types.VehicleMasterMode.VEHICLE_MASTER_MODE_NAVIGATION,
            ),
        )
        ship.flight = flight(seconds)
        ship.quantumTravel = quantum(seconds)

        val nominal = AnnunciatorState.ANNUNCIATOR_STATE_NOMINAL
        val panel = Types.VehicleAnnunciator.newBuilder()
            .setPwr(nominal).setThr(if (on("v_power_toggle_thrusters")) nominal else AnnunciatorState.ANNUNCIATOR_STATE_OFF)
            .setWpn(if (on("v_power_toggle_weapons")) nominal else AnnunciatorState.ANNUNCIATOR_STATE_OFF)
            .setShld(
                when {
                    !on("v_power_toggle_shields") -> AnnunciatorState.ANNUNCIATOR_STATE_OFF
                    weak -> AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_ON
                    hurt -> AnnunciatorState.ANNUNCIATOR_STATE_MINOR_ON
                    else -> nominal
                },
            )
            .setCool(nominal).setQdrv(nominal).setRadr(nominal)
            .setProx(if (seconds % 40 > 34) AnnunciatorState.ANNUNCIATOR_STATE_MINOR_FLASHING else nominal)
            .setHit(if (hurt) AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_FLASHING else nominal)
            .setMisl(if (missile) AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_FLASHING else nominal)
        return ship.setAnnunciators(panel).build()
    }

    private fun flight(seconds: Double): Types.VehicleFlight {
        val flight = Types.VehicleFlight.newBuilder()
        flight.setState(
            Types.VehicleFlightState.newBuilder()
                .setGear(deployed(on("v_toggle_landing_system"))).setVtol(deployed(on("v_vtol_toggle"))),
        )
        val settings = Types.VehicleFlightSettings.newBuilder()
            .setIfcsCoupled(available(!on("v_ifcs_vector_decoupling_toggle")))
            .setIfcsEsp(available(on("v_ifcs_toggle_esp")))
            .setIfcsGSafe(available(on("v_ifcs_toggle_gforce_safety")))
            .setIfcsCruiseMode(available(on("v_ifcs_throttle_swap_mode")))
            .setIfcsSpeedLimiter(available(on("v_ifcs_speed_limiter_toggle")))
            .setIfcsGravityCompensation(available(on("v_ifcs_gravity_compensation_toggle")))
            .setIfcsProximityAssist(available(on("v_ifcs_proximity_assist_toggle")))
            .setIfcsStability(available(on("v_ifcs_stability_toggle")))
            .setIfcsWindCompensation(available(on("v_ifcs_wind_compensation_toggle")))
            .setIfcsCommandBehaviour(available(on("v_ifcs_command_toggle")))
            .setIfcsCore(available(on("v_ifcs_core_toggle")))
            .setFlightLightAmplification(on("v_light_amplification_toggle"))
        val altitude = wave(seconds, 60.0, 1_800.0, 9_400.0)
        val read = Types.VehicleFlightInstruments.newBuilder()
            .setSpeed(if (on("v_power_toggle_thrusters")) wave(seconds, 24.0, 140.0, 412.0) else 0f)
            .setHydrogenFuel((0.78 - seconds % 600 / 2_000).toFloat())
            .setQuantumFuel((0.64 - ((seconds % 90 - 45) / 35).coerceIn(0.0, 1.0) * 0.52).toFloat())
            .setAltitude(altitude)
            .setRadarAltitude(altitude - 640f)
            .setVerticalSpeedIndicator(wave(seconds + 15, 60.0, -190.0, 190.0))
            .setAtmosphericDensity(0.42f)
            .setHeading((seconds * 3 % 360).toFloat())
        read.setGMeter(gauge(wave(seconds, 9.0, 0.6, 4.2), 6.1f))
        val boost = wave(seconds, 18.0, 0.2, 1.0)
        read.setBoost(
            Types.VehicleThrusterBoost.newBuilder().setEngaged(boost < 0.5f).setOutput(if (boost < 0.5f) 1f else 0f)
                .setReserves(boost).setCritical(boost < 0.25f),
        )
        return flight.setSettings(settings).setInstruments(read).build()
    }

    private fun quantum(seconds: Double): Types.VehicleQuantumTravel {
        val travel = Types.VehicleQuantumTravel.newBuilder()
        val phase = seconds % 90
        fun target() = travel.setDestination(place("Demo Station"))
        when {
            phase < 30 -> travel.state = Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_IDLE
            phase < 45 -> {
                travel.setState(Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_ALIGNING)
                    .setSpoolRatio(((phase - 30) / 12).coerceAtMost(1.0).toFloat())
                    .calibrationRatio = ((phase - 30) / 15).toFloat()
                target()
            }
            phase < 80 -> {
                travel.setState(Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_TRAVELING).setSpoolRatio(1f)
                    .setCalibrationRatio(1f).setEtaSeconds((80 - phase).toFloat())
                    .remainingDistanceM = (80 - phase) * 1.2e8
                target()
            }
            else -> travel.state = Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_COOLDOWN
        }
        return travel.build()
    }

    private fun weapons(): Types.WeaponsFrame {
        val frame = Types.WeaponsFrame.newBuilder().setPresetName("All weapons")
        frame.setSettings(
            Types.WeaponsSettings.newBuilder()
                .setGimbalsLocked(!on("v_weapon_gimbals_state_toggle"))
                .setStaggeredFire(on("v_weapon_staggered_fire_toggle"))
                .setPrecisionLines(on("v_weapon_pip_prec_line_toggle"))
                .setUseLagPips(on("v_weapon_pip_toggle_lead_lag")),
        )
        repeat(4) { index ->
            frame.addWeapons(
                Types.WeaponState.newBuilder().setName(if (index < 2) "Demo cannon" else "Demo repeater")
                    .setContainedInPreset(true)
                    .setIsPowered(on("v_power_toggle_weapons")).setReadyToFire(on("v_power_toggle_weapons")),
            )
        }
        frame.addCountermeasures(
            Types.Countermeasures.newBuilder()
                .setType(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_DECOY).setAmount(24),
        )
        frame.addCountermeasures(
            Types.Countermeasures.newBuilder()
                .setType(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_NOISE).setAmount(6),
        )
        return frame.build()
    }

    private fun actor(seconds: Double): Types.ActorFrame {
        val state = Types.ActorState.newBuilder().setPlayerName("Demo Pilot").setUecBalance(1_284_500).setCrimeStat(1)
        if (seated) {
            state.setLocomotion(Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_SEATED)
                .setCrewRole(Types.ActorCrewRole.ACTOR_CREW_ROLE_PILOT).setOperatorMode(mode).setSeatName("Demo pilot seat")
        } else {
            state.setLocomotion(Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_ON_FOOT)
        }
        state.setLocation(
            Types.ActorLocation.newBuilder()
                .addAllHierarchy(listOf("Demo System", "Demo Planet", "Demo Harbor").map(::place))
                .setJurisdiction(place("Demo Patrol")),
        )
        state.setTrackedContract(
            Types.ActorContract.newBuilder().setRevision(1).setDetails(
                Types.ContractDetails.newBuilder()
                    .setTitle("Demo cargo run").setGiverName("Demo Logistics")
                    .setObjectivesCompleted(2).setObjectivesTotal(5)
                    .setEndsAtUnixMs(EPOCH_MS + (seconds / 2_700).toLong() * 2_700_000 + 2_700_000)
                    .setCurrentObjective(Types.ContractObjective.newBuilder().setText("Deliver 3/5 boxes to Demo Harbor")),
            ),
        )
        val vitals = Types.ActorVitals.newBuilder()
            .setHeartRate(wave(seconds, 20.0, 68.0, 112.0)).setGravity(1f).setPressure(1f)
            .setHealth(gauge(94f, 100f))
            .setOxygen(gauge(wave(seconds, 50.0, 80.0, 100.0), 100f))
            .setHunger(gauge(63f, 100f))
            .setThirst(gauge(31f, 100f))
            .setBodyTemperature(gauge(36.8f, 45f))
        val environment = Types.ActorEnvironment.newBuilder()
            .setExternalTemperature(-12.5f).setAmbientRadiationRate(0f).setBreathableAtmosphere(true)
        return Types.ActorFrame.newBuilder().setState(state).setVitals(vitals).setEnvironment(environment).build()
    }

    private fun gauge(current: Float, max: Float): Types.Gauge =
        Types.Gauge.newBuilder().setCurrent(current).setMax(max).build()

    private fun place(name: String): Types.LocationName =
        Types.LocationName.newBuilder().setId(name).setDisplayName(name).build()

    private fun deployed(on: Boolean): VehicleComponentDeploymentState =
        if (on) VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYED
        else VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTED

    private fun wave(seconds: Double, period: Double, low: Double, high: Double): Float =
        (low + (high - low) * (0.5 + 0.5 * sin(2 * PI * seconds / period))).toFloat()

    private companion object {
        const val REPEAT_GAP_MS = 200L
        const val DOWNED_AFTER_MS = 5_000L
        const val ON_FOOT_MS = 15_000L
        const val EPOCH_MS = 1_800_000_000_000L
        val HOLDABLE = setOf(
            "foip_pushtotalk", "foip_pushtotalk_proximity", "foip_viewownplayer", "v_ifcs_speed_limiter_down",
            "v_ifcs_speed_limiter_up", "v_invoke_ping", "v_scanning_trigger_scan",
        )
    }
}

/** [DemoGame] without a network, for trying the app without the real game. */
class DemoLink(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) : GameLink {
    private val game = DemoGame()
    private val startedAt = clock()
    private val mutableState = MutableStateFlow<LinkState>(LinkState.Offline())
    private val mutableTelemetry = MutableStateFlow<Telemetry?>(null)

    override val state: StateFlow<LinkState> = mutableState.asStateFlow()
    override val telemetry: StateFlow<Telemetry?> = mutableTelemetry.asStateFlow()
    override val actions: StateFlow<List<GameAction>?> = MutableStateFlow(game.actions)

    override suspend fun run() {
        val reducer = TelemetryReducer()
        mutableState.value = LinkState.Online()
        while (true) {
            mutableTelemetry.value = reducer.absorb(game.frame(clock() - startedAt))
            delay(100)
        }
    }

    override fun retryNow() = Unit

    override suspend fun trigger(action: String, holdMs: Int?): TriggerResult =
        when (game.trigger(action, holdMs, clock() - startedAt)) {
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_OK -> TriggerResult.OK
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_MAP_INACTIVE -> TriggerResult.MAP_INACTIVE
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_RATE_LIMITED -> TriggerResult.RATE_LIMITED
            TriggerGameActionStatus.TRIGGER_GAME_ACTION_STATUS_HOLD_NOT_ALLOWED -> TriggerResult.HOLD_NOT_ALLOWED
            else -> TriggerResult.UNKNOWN_ACTION
        }
}
