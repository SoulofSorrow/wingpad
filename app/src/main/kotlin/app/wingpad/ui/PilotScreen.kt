package app.wingpad.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wingpad.R
import app.wingpad.core.Contract
import app.wingpad.core.Format
import app.wingpad.core.Pilot
import app.wingpad.core.Telemetry
import app.wingpad.core.Vitals

@Composable
fun PilotScreen(telemetry: Telemetry) {
    val format = rememberFormat()
    val pilot = telemetry.pilot
    if (pilot == null) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.no_character), textAlign = TextAlign.Center, color = Palette.dim)
        }
        return
    }
    // The tallest panel goes first where there are columns beside it, and last where everything is below it.
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    fun LazyStaggeredGridScope.vitals() {
        pilot.vitals?.let { vitals -> item(key = "vitals") { VitalsPanel(vitals, format) } }
    }
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(300.dp),
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalItemSpacing = 12.dp,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (wide) vitals()
        item(key = "pilot") { PilotPanel(pilot, format) }
        item(key = "location") { LocationPanel(pilot) }
        item(key = "contract") { ContractPanel(telemetry.contract, telemetry.gameTimeUnixMs, format) }
        if (!wide) vitals()
        item(key = "end") { Box(Modifier.height(4.dp)) }
    }
}

@Composable
internal fun PilotPanel(pilot: Pilot, format: Format) = Panel {
    if (pilot.name.isNotEmpty()) {
        Text(pilot.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    pilot.seat?.let { Text(it, color = Palette.dim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.credits), format.whole(pilot.credits), Modifier.weight(1f), "aUEC")
        Reading(
            stringResource(R.string.crime_stat), "${pilot.crimeStat}",
            color = if (pilot.crimeStat > 0) Palette.danger else Palette.text,
        )
    }
}

@Composable
internal fun LocationPanel(pilot: Pilot) = Panel(title = stringResource(R.string.location)) {
    Text(
        pilot.location.lastOrNull() ?: stringResource(R.string.unknown_location),
        style = MaterialTheme.typography.titleLarge,
    )
    if (pilot.location.size > 1) Text(pilot.location.dropLast(1).asReversed().joinToString(), color = Palette.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pilot.jurisdiction?.takeIf(String::isNotBlank)?.let { Tag(it) }
        if (pilot.armistice) Tag(stringResource(R.string.armistice), Palette.data)
    }
}

@Composable
internal fun ContractPanel(contract: Contract?, gameTimeUnixMs: Long, format: Format) = Panel(title = stringResource(R.string.contract)) {
    if (contract == null) {
        Text(stringResource(R.string.no_contract), color = Palette.dim)
        return@Panel
    }
    Text(contract.title, style = MaterialTheme.typography.bodyLarge)
    if (contract.giver.isNotEmpty()) Text(contract.giver, color = Palette.dim)
    contract.objective?.let { Text(it) }
    val left = contract.endsAtUnixMs?.let { stringResource(R.string.time_left, format.duration((it - gameTimeUnixMs) / 1000)) }
    LevelBar(
        stringResource(R.string.objectives, contract.completed, contract.total),
        if (contract.total > 0) contract.completed.toFloat() / contract.total else null,
        left.orEmpty(),
        color = Palette.data,
    )
}

@Composable
internal fun VitalsPanel(vitals: Vitals, format: Format) = Panel {
    LevelBar(stringResource(R.string.health), vitals.health.ratio, format.percent(vitals.health.ratio))
    LevelBar(stringResource(R.string.oxygen), vitals.oxygen.ratio, format.percent(vitals.oxygen.ratio))
    LevelBar(stringResource(R.string.hunger), vitals.hunger.ratio, format.percent(vitals.hunger.ratio))
    LevelBar(stringResource(R.string.thirst), vitals.thirst.ratio, format.percent(vitals.thirst.ratio))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.heart_rate), format.whole(vitals.heartRate), Modifier.weight(1f), size = 20.sp)
        val cold = vitals.bodyTemperature
        Reading(
            stringResource(R.string.body_temperature), format.decimal(cold), Modifier.weight(1.2f), "\u00b0C", 20.sp,
            when {
                cold <= 35f || cold >= 39f -> Palette.danger
                cold <= 35.5f || cold >= 38f -> Palette.caution
                else -> Palette.text
            },
        )
        Reading(stringResource(R.string.outside), format.whole(vitals.outsideTemperature), Modifier.weight(1f), "\u00b0C", 20.sp)
    }
    if (vitals.gravity != null || vitals.pressure != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            vitals.gravity?.let { Reading(stringResource(R.string.gravity), format.decimal(it), Modifier.weight(1f), "G", 20.sp) }
            vitals.pressure?.let { Reading(stringResource(R.string.pressure), format.decimal(it), Modifier.weight(1f), "atm", 20.sp) }
        }
    }
    val intoxication = when {
        vitals.intoxication >= 3 -> R.string.intoxication_overdose
        vitals.intoxication == 2 -> R.string.intoxication_strong
        vitals.intoxication == 1 -> R.string.intoxication_mild
        else -> null
    }
    intoxication?.let {
        Text(
            stringResource(it), color = if (vitals.intoxication >= 3) Palette.danger else Palette.caution,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    vitals.radiation?.takeIf { it > 0f }?.let {
        Text(stringResource(R.string.radiation, format.decimal(it)), color = Palette.danger, style = MaterialTheme.typography.bodyMedium)
    }
    vitals.breathable?.let {
        Text(
            stringResource(if (it) R.string.air_ok else R.string.air_bad),
            color = if (it) Palette.dim else Palette.caution,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
