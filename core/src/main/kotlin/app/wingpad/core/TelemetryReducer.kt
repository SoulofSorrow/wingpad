package app.wingpad.core

import sc.game.telemetry.v1.Api.TelemetryStreamResponse
import sc.game.telemetry.v1.Types
import sc.game.telemetry.v1.Types.Availability
import sc.game.telemetry.v1.Types.GameEvent.GameEventType
import sc.game.telemetry.v1.Types.VehicleAnnunciator.AnnunciatorState
import sc.game.telemetry.v1.Types.VehicleComponentDeploymentState
import sc.game.telemetry.v1.Types.VehicleDoorState
import kotlin.math.abs

/**
 * Turns raw frames into [Telemetry].
 *
 * Every frame has to pass through [absorb], in order: the game sends contract details and life
 * events only once, so a skipped frame would lose them. Not thread safe.
 */
class TelemetryReducer {
    private var contract: Contract? = null
    private var dead = false
    private var downs = 0

    fun absorb(frame: TelemetryStreamResponse): Telemetry {
        absorbEvents(frame)
        absorbContract(frame)
        val vehicle = if (frame.hasVehicle() && frame.vehicle.hasState()) frame.vehicle.state else null
        return Telemetry(
            sequence = frame.header.sequence,
            gameTimeUnixMs = frame.header.gameTimeUnixMs,
            game = when (frame.game.state) {
                Types.GameState.GAME_STATE_FRONT_END -> GameState.MENU
                Types.GameState.GAME_STATE_LOADING -> GameState.LOADING
                Types.GameState.GAME_STATE_IN_GAME -> GameState.IN_GAME
                else -> GameState.UNKNOWN
            },
            ship = vehicle?.let(::ship),
            weapons = if (frame.hasWeapons()) weapons(frame.weapons) else null,
            pilot = if (frame.hasActor()) pilot(frame.actor) else null,
            contract = contract,
            dead = dead,
            downs = downs,
            toggles = toggles(frame, vehicle),
            tech = if (frame.game.hasDebug()) tech(frame.game.debug) else null,
        )
    }

    private fun absorbEvents(frame: TelemetryStreamResponse) {
        for (event in frame.events.eventsList) {
            when (event.type) {
                GameEventType.GAME_EVENT_TYPE_ACTOR_DEAD -> dead = true
                GameEventType.GAME_EVENT_TYPE_ACTOR_DOWNED -> downs++
                GameEventType.GAME_EVENT_TYPE_ACTOR_SPAWN, GameEventType.GAME_EVENT_TYPE_ACTOR_RESPAWN -> dead = false
                else -> Unit
            }
        }
    }

    private fun absorbContract(frame: TelemetryStreamResponse) {
        val state = frame.actor.state
        if (!state.hasTrackedContract() || state.trackedContract.revision == 0) {
            contract = null
            return
        }
        val tracked = state.trackedContract
        if (!tracked.hasDetails()) return
        val details = tracked.details
        contract = Contract(
            title = details.title,
            giver = details.giverName,
            objective = if (details.hasCurrentObjective()) details.currentObjective.text else null,
            completed = details.objectivesCompleted,
            total = details.objectivesTotal,
            endsAtUnixMs = if (details.hasEndsAtUnixMs()) details.endsAtUnixMs else null,
        )
    }
}

private fun tech(debug: Types.GameDebugInfo) = Tech(
    fps = debug.fps.finite() ?: 0f,
    mainThreadMs = debug.mainThreadMs.finite() ?: 0f,
    renderThreadMs = debug.renderThreadMs.finite() ?: 0f,
    gpuMs = if (debug.hasGpuMs()) debug.gpuMs.finite() else null,
    vramUsedMb = if (debug.hasVram()) debug.vram.usedMb else null,
    vramBudgetMb = if (debug.hasVram()) debug.vram.budgetMb else null,
    network = if (debug.hasNetwork()) {
        val net = debug.network
        // The protocol counts without a sign, Java reads the same bits with one.
        Network(net.pingMs.finite() ?: 0f, net.packetLossPercent.finite() ?: 0f, net.bitsPerSecondIn.toUInt().toLong(), net.bitsPerSecondOut.toUInt().toLong())
    } else {
        null
    },
    server = if (debug.hasServer()) {
        GameServer(debug.server.fps.finite() ?: 0f, debug.server.maxFrameTimeMs.finite() ?: 0f, debug.server.hitchCount)
    } else {
        null
    },
    shard = debug.shardName.ifBlank { debug.shardId }.ifBlank { null },
)

private fun ship(state: Types.VehicleState) = Ship(
    name = state.name.ifEmpty { state.className },
    manufacturer = state.manufacturer,
    flight = if (state.hasFlight()) flight(state.flight) else null,
    shield = if (state.hasShields()) state.shields.level.ratio() else null,
    shieldFaces = state.shields.facesList.map { it.ratio() },
    hull = if (state.hasHealth()) state.health.ratio() else null,
    masterMode = when (state.masterMode.mode) {
        Types.VehicleMasterMode.VEHICLE_MASTER_MODE_NAVIGATION -> MasterMode.NAV
        Types.VehicleMasterMode.VEHICLE_MASTER_MODE_SCM -> MasterMode.SCM
        Types.VehicleMasterMode.VEHICLE_MASTER_MODE_STEALTH -> MasterMode.STEALTH
        else -> null
    },
    masterModeReady = state.masterMode.spooled,
    quantum = if (state.hasQuantumTravel()) quantum(state.quantumTravel) else null,
    lamps = if (state.hasAnnunciators()) lamps(state.annunciators) else emptyList(),
    power = if (state.hasPower()) power(state.power) else emptyMap(),
)

private fun power(state: Types.VehiclePowerState): Map<PowerSystem, Boolean> = linkedMapOf(
    PowerSystem.POWER_PLANTS to state.powerplants,
    PowerSystem.ENGINES to state.engines,
    PowerSystem.WEAPONS to state.weapons,
    PowerSystem.SHIELD_GENERATORS to state.shieldGenerators,
    PowerSystem.SHIELD_EMITTERS to state.shieldEmitters,
    PowerSystem.COOLERS to state.coolers,
    PowerSystem.SENSORS to state.sensors,
    PowerSystem.LIFE_SUPPORT to state.lifeSupport,
    PowerSystem.GRAVITY to state.gravityGenerators,
)

private fun flight(flight: Types.VehicleFlight): Flight {
    val read = flight.instruments
    return Flight(
        speed = read.speed.finite() ?: 0f,
        altitude = if (read.hasAltitude()) read.altitude.altitude() else null,
        radarAltitude = read.radarAltitude.altitude(),
        verticalSpeed = read.verticalSpeedIndicator.finite(),
        atmosphere = read.atmosphericDensity.finite() ?: 0f,
        heading = read.heading.finite() ?: 0f,
        gForce = if (read.hasGMeter()) level(read.gMeter) else null,
        hydrogenFuel = read.hydrogenFuel.ratio(),
        quantumFuel = if (read.hasQuantumFuel()) read.quantumFuel.ratio() else null,
        boostEngaged = read.boost.engaged,
        boostReserve = read.boost.reserves.ratio(),
        boostCritical = read.boost.critical,
        landed = flight.state.isLanded,
    )
}

private fun quantum(travel: Types.VehicleQuantumTravel): Quantum? = Quantum(
    state = when (travel.state) {
        Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_OFF -> QuantumState.OFF
        Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_IDLE -> QuantumState.IDLE
        Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_ALIGNING -> QuantumState.ALIGNING
        Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_TRAVELING -> QuantumState.TRAVELING
        Types.QuantumTravelState.QUANTUM_TRAVEL_STATE_COOLDOWN -> QuantumState.COOLDOWN
        else -> return null
    },
    spool = travel.spoolRatio.ratio(),
    calibration = travel.calibrationRatio.ratio(),
    destination = if (travel.hasDestination()) travel.destination.displayName else null,
    etaSeconds = if (travel.hasEtaSeconds()) travel.etaSeconds.finite() else null,
    remainingMeters = if (travel.hasRemainingDistanceM()) travel.remainingDistanceM.takeIf(Double::isFinite) else null,
)

private fun lamps(panel: Types.VehicleAnnunciator): List<Lamp> = listOf(
    WarningLamp.HIT to panel.hit,
    WarningLamp.MISL to panel.misl,
    WarningLamp.PROX to panel.prox,
    WarningLamp.SHLD to panel.shld,
    WarningLamp.PWR to panel.pwr,
    WarningLamp.WPN to panel.wpn,
    WarningLamp.THR to panel.thr,
    WarningLamp.COOL to panel.cool,
    WarningLamp.QDRV to panel.qdrv,
    WarningLamp.RADR to panel.radr,
).map { (lamp, state) ->
    val level = when (state) {
        AnnunciatorState.ANNUNCIATOR_STATE_MINOR_FLASHING, AnnunciatorState.ANNUNCIATOR_STATE_MINOR_ON -> WarningLevel.MINOR
        AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_FLASHING, AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_ON -> WarningLevel.MAJOR
        AnnunciatorState.ANNUNCIATOR_STATE_NOMINAL -> WarningLevel.NOMINAL
        else -> WarningLevel.OFF
    }
    val flashing = state == AnnunciatorState.ANNUNCIATOR_STATE_MINOR_FLASHING ||
        state == AnnunciatorState.ANNUNCIATOR_STATE_MAJOR_FLASHING
    Lamp(lamp, level, flashing)
}

private fun weapons(frame: Types.WeaponsFrame): Weapons {
    fun charges(type: Types.Countermeasures.CountermeasureType): Int? =
        frame.countermeasuresList.filter { it.type == type }.takeIf { it.isNotEmpty() }?.sumOf { it.amount }
    return Weapons(
        group = frame.presetName,
        ready = frame.weaponsList.count { it.readyToFire },
        total = frame.weaponsCount,
        decoys = charges(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_DECOY),
        noise = charges(Types.Countermeasures.CountermeasureType.COUNTERMEASURE_TYPE_NOISE),
        guns = frame.weaponsList
            .groupingBy { Gun(it.name, 1, it.isPowered, it.readyToFire, it.containedInPreset) }.eachCount()
            .map { (gun, count) -> gun.copy(count = count) },
    )
}

private fun pilot(frame: Types.ActorFrame): Pilot {
    val state = frame.state
    return Pilot(
        name = state.playerName,
        movement = when (state.locomotion) {
            Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_ON_FOOT -> Movement.ON_FOOT
            Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_EVA -> Movement.EVA
            Types.ActorLocomotionState.ACTOR_LOCOMOTION_STATE_SEATED -> Movement.SEATED
            else -> Movement.UNKNOWN
        },
        role = when (state.crewRole) {
            Types.ActorCrewRole.ACTOR_CREW_ROLE_PILOT -> CrewRole.PILOT
            Types.ActorCrewRole.ACTOR_CREW_ROLE_GUNNER -> CrewRole.GUNNER
            Types.ActorCrewRole.ACTOR_CREW_ROLE_CREW -> CrewRole.CREW
            else -> CrewRole.NONE
        },
        operatorMode = operatorMode(state.operatorMode),
        credits = state.uecBalance,
        crimeStat = state.crimeStat,
        location = state.location.hierarchyList.map { it.displayName }.filter(String::isNotBlank),
        jurisdiction = if (state.location.hasJurisdiction()) state.location.jurisdiction.displayName else null,
        armistice = state.location.armisticeZone,
        vitals = if (frame.hasVitals()) vitals(frame) else null,
        seat = state.seatName.takeIf(String::isNotBlank),
    )
}

private fun operatorMode(mode: Types.ActorOperatorMode): OperatorMode = when (mode) {
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_INACTIVE -> OperatorMode.INACTIVE
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_FLIGHT -> OperatorMode.FLIGHT
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_COMBAT -> OperatorMode.COMBAT
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_TURRET -> OperatorMode.TURRET
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_MISSILE -> OperatorMode.MISSILE
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_SCANNING -> OperatorMode.SCANNING
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_MINING -> OperatorMode.MINING
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_QUANTUM_NAVIGATION -> OperatorMode.QUANTUM
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_REFUEL -> OperatorMode.REFUEL
    Types.ActorOperatorMode.ACTOR_OPERATOR_MODE_SALVAGE -> OperatorMode.SALVAGE
    else -> OperatorMode.NONE
}

private fun vitals(frame: Types.ActorFrame): Vitals {
    val read = frame.vitals
    val around = if (frame.hasEnvironment()) frame.environment else null
    return Vitals(
        health = level(read.health),
        oxygen = level(read.oxygen),
        hunger = level(read.hunger),
        thirst = level(read.thirst),
        bodyTemperature = read.bodyTemperature.current,
        heartRate = read.heartRate,
        outsideTemperature = around?.externalTemperature?.finite(),
        radiation = around?.ambientRadiationRate?.finite(),
        breathable = around?.breathableAtmosphere,
        gravity = read.gravity.finite(),
        pressure = read.pressure.finite(),
        intoxication = read.intoxicationLevel,
    )
}

/** Which action shows which state. An absent entry means the state is unknown or not fitted. */
private fun toggles(frame: TelemetryStreamResponse, vehicle: Types.VehicleState?): Map<String, Boolean> = buildMap {
    fun put(action: String, state: Availability, invert: Boolean = false) {
        if (state.enabled || state.active) put(action, state.active != invert)
    }

    fun put(action: String, present: Boolean, state: VehicleComponentDeploymentState) {
        if (!present) return
        when (state) {
            VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYED,
            VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_DEPLOYING -> put(action, true)
            VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTED,
            VehicleComponentDeploymentState.VEHICLE_COMPONENT_DEPLOYMENT_STATE_RETRACTING -> put(action, false)
            else -> Unit
        }
    }

    if (vehicle != null) {
        put("v_lights", vehicle.lightsEnabled)
        if (vehicle.hasDoors()) {
            when (vehicle.doors.openState) {
                VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_OPENED -> put("v_toggle_all_doors", true)
                VehicleDoorState.DoorOpenState.DOOR_OPEN_STATE_CLOSED -> put("v_toggle_all_doors", false)
                else -> Unit
            }
            when (vehicle.doors.lockState) {
                VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_LOCKED -> put("v_toggle_all_doorlocks", true)
                VehicleDoorState.DoorLockState.DOOR_LOCK_STATE_UNLOCKED -> put("v_toggle_all_doorlocks", false)
                else -> Unit
            }
        }
        if (vehicle.hasPower()) {
            put("v_power_toggle_thrusters", vehicle.power.engines)
            put("v_power_toggle_weapons", vehicle.power.weapons)
            put("v_power_toggle_shields", vehicle.power.shieldGenerators)
            put("v_power_toggle", power(vehicle.power).values.all { it })
        }
    }
    if (vehicle != null && vehicle.hasFlight()) {
        val state = vehicle.flight.state
        put("v_toggle_landing_system", state.hasGear(), state.gear)
        put("v_vtol_toggle", state.hasVtol(), state.vtol)
        put("v_transform_cycle", state.hasTransformation(), state.transformation)
        if (vehicle.flight.hasSettings()) {
            val settings = vehicle.flight.settings
            // The button is labelled "decoupled", the game reports "coupled".
            put("v_ifcs_vector_decoupling_toggle", settings.ifcsCoupled, invert = true)
            put("v_ifcs_toggle_esp", settings.ifcsEsp)
            put("v_ifcs_gravity_compensation_toggle", settings.ifcsGravityCompensation)
            put("v_ifcs_toggle_gforce_safety", settings.ifcsGSafe)
            put("v_ifcs_throttle_swap_mode", settings.ifcsCruiseMode)
            put("v_ifcs_speed_limiter_toggle", settings.ifcsSpeedLimiter)
            put("v_ifcs_proximity_assist_toggle", settings.ifcsProximityAssist)
            put("v_ifcs_stability_toggle", settings.ifcsStability)
            put("v_ifcs_core_toggle", settings.ifcsCore)
            put("v_ifcs_wind_compensation_toggle", settings.ifcsWindCompensation)
            put("v_ifcs_command_toggle", settings.ifcsCommandBehaviour)
            put("v_light_amplification_toggle", settings.flightLightAmplification)
        }
    }
    if (frame.hasTurret()) put("v_light_amplification_toggle", frame.turret.lightAmplification)
    if (frame.hasWeapons() && frame.weapons.hasSettings()) {
        val settings = frame.weapons.settings
        // The button is labelled "gimbals", the game reports "locked".
        put("v_weapon_gimbals_state_toggle", !settings.gimbalsLocked)
        put("v_weapon_staggered_fire_toggle", settings.staggeredFire)
        put("v_weapon_pip_prec_line_toggle", settings.precisionLines)
        put("v_weapon_pip_combination_type_toggle", settings.useSinglePips)
        put("v_weapon_pip_toggle_lead_lag", settings.useLagPips)
        put("v_weapon_pip_fade_toggle", settings.useFadingPips)
        put("v_weapon_ui_scale_toggle", settings.magnifiedUi)
    }
}

private fun level(gauge: Types.Gauge) = Level(gauge.current.finite() ?: 0f, gauge.max.finite() ?: 0f)

private fun Float.finite(): Float? = takeIf(Float::isFinite)

private fun Float.ratio(): Float = (finite() ?: 0f).coerceIn(0f, 1f)

/** The game sends huge numbers when there is nothing below the ship. */
private fun Float.altitude(): Float? = finite()?.takeIf { abs(it) < 1_000_000f }
