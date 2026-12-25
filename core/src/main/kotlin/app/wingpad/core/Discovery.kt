package app.wingpad.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException

/** The other addresses of a home network: at most the 254 that share the first three numbers with [own]. */
fun neighbours(own: String): List<String> {
    val start = own.substringBeforeLast('.')
    return (1..254).map { "$start.$it" }.filter { it != own }
}

/** The neighbours in every home network this device is in. Tunnels and mobile data are left out. */
fun homeNetworkHosts(): List<String> = try {
    NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
        .flatMap { it.inetAddresses.asSequence() }
        .filter { it is Inet4Address && it.isSiteLocalAddress }
        .mapNotNull { it.hostAddress }
        .flatMap(::neighbours)
        .distinct()
        .toList()
} catch (error: SocketException) {
    // Without a readable network there is nothing to search.
    emptyList()
}

/**
 * Looks for running games on [hosts]. The passphrase is never sent: a computer counts as found when
 * it refuses a call without one in the way the game does.
 */
suspend fun findGames(hosts: List<String>, port: Int, connectTimeoutMs: Int = 600): List<Endpoint> = coroutineScope {
    val slots = Semaphore(PARALLEL)
    hosts.map { host ->
        async(Dispatchers.IO) {
            val endpoint = Endpoint(host, port)
            slots.withPermit { endpoint.takeIf { isOpen(it, connectTimeoutMs) && answersLikeTheGame(it) } }
        }
    }.awaitAll().filterNotNull()
}

private suspend fun isOpen(endpoint: Endpoint, timeoutMs: Int): Boolean = runInterruptible {
    try {
        Socket().use { it.connect(InetSocketAddress(endpoint.host, endpoint.port), timeoutMs) }
        true
    } catch (error: IOException) {
        // Nobody there, or nothing listens on this port.
        false
    }
}

private const val PARALLEL = 48
