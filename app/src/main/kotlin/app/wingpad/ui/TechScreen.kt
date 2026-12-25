package app.wingpad.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wingpad.R
import app.wingpad.core.Format
import app.wingpad.core.GameServer
import app.wingpad.core.Network
import app.wingpad.core.Tech
import app.wingpad.core.Trouble
import app.wingpad.core.troubles

@Composable
fun TechScreen(tech: Tech?) {
    val format = rememberFormat()
    if (tech == null) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.tech_off), textAlign = TextAlign.Center, color = Palette.dim)
        }
        return
    }
    val troubles = tech.troubles()
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(300.dp),
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalItemSpacing = 12.dp,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "computer") { ComputerPanel(tech, troubles, format) }
        item(key = "connection") { NetworkPanel(tech.network, troubles, format) }
        item(key = "verdict") { VerdictPanel(troubles) }
        item(key = "server") { ServerPanel(tech.server, tech.shard, troubles, format) }
        item(key = "end") { Box(Modifier.height(4.dp)) }
    }
}

@Composable
internal fun VerdictPanel(troubles: List<Trouble>) = Panel(title = stringResource(R.string.tech_verdict)) {
    if (troubles.isEmpty()) Text(stringResource(R.string.tech_smooth))
    troubles.forEach { Text(stringResource(it.label()), color = Palette.caution) }
}

@Composable
internal fun ComputerPanel(tech: Tech, troubles: List<Trouble>, format: Format) = Panel(title = stringResource(R.string.tech_computer)) {
    val slow = Trouble.CPU in troubles || Trouble.GPU in troubles
    Reading(stringResource(R.string.tech_fps), format.whole(tech.fps), unit = "FPS", size = 56.sp, color = mark(slow))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.tech_main_thread), format.decimal(tech.mainThreadMs), Modifier.weight(1f), "ms", 20.sp, mark(Trouble.CPU in troubles))
        Reading(stringResource(R.string.tech_render_thread), format.decimal(tech.renderThreadMs), Modifier.weight(1f), "ms", 20.sp)
        Reading(stringResource(R.string.tech_gpu), format.decimal(tech.gpuMs), Modifier.weight(1f), "ms", 20.sp, mark(Trouble.GPU in troubles))
    }
    val used = tech.vramUsedMb
    val budget = tech.vramBudgetMb
    if (used != null && budget != null && budget > 0) {
        LevelBar(
            stringResource(R.string.tech_vram), used.toFloat() / budget,
            "${format.decimal(used / 1_024f)} / ${format.decimal(budget / 1_024f)} GB",
            color = if (Trouble.VRAM in troubles) Palette.caution else Palette.data,
        )
    }
}

@Composable
internal fun NetworkPanel(network: Network?, troubles: List<Trouble>, format: Format) = Panel(title = stringResource(R.string.tech_connection)) {
    if (network == null) {
        Text(stringResource(R.string.tech_no_server), color = Palette.dim)
        return@Panel
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.tech_ping), format.whole(network.pingMs), Modifier.weight(1f), "ms", color = mark(Trouble.PING in troubles))
        Reading(stringResource(R.string.tech_loss), format.decimal(network.lossPercent), Modifier.weight(1f), "%", color = mark(Trouble.PACKET_LOSS in troubles))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Reading(stringResource(R.string.tech_in), format.megabits(network.bitsIn), Modifier.weight(1f), "Mbit/s", 20.sp)
        Reading(stringResource(R.string.tech_out), format.megabits(network.bitsOut), Modifier.weight(1f), "Mbit/s", 20.sp)
    }
}

@Composable
internal fun ServerPanel(server: GameServer?, shard: String?, troubles: List<Trouble>, format: Format) = Panel(title = stringResource(R.string.tech_server)) {
    if (server == null) {
        Text(stringResource(R.string.tech_no_server), color = Palette.dim)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Reading(stringResource(R.string.tech_server_fps), format.whole(server.fps), Modifier.weight(1f), "FPS", color = mark(Trouble.SERVER in troubles))
            Reading(stringResource(R.string.tech_longest_frame), format.whole(server.longestFrameMs), Modifier.weight(1f), "ms")
        }
        Reading(stringResource(R.string.tech_hitches), format.whole(server.hitches), size = 20.sp)
    }
    if (shard != null) Reading(stringResource(R.string.tech_shard), shard, size = 16.sp)
}

private fun mark(trouble: Boolean) = if (trouble) Palette.caution else Palette.text

@StringRes
private fun Trouble.label(): Int = when (this) {
    Trouble.SERVER -> R.string.trouble_server
    Trouble.PACKET_LOSS -> R.string.trouble_loss
    Trouble.PING -> R.string.trouble_ping
    Trouble.GPU -> R.string.trouble_gpu
    Trouble.CPU -> R.string.trouble_cpu
    Trouble.VRAM -> R.string.trouble_vram
}
