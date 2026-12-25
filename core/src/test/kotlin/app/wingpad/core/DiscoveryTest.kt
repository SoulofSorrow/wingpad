package app.wingpad.core

import app.wingpad.mock.MockGameServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class DiscoveryTest {
    @Test
    fun `neighbours stay in the home network`() {
        val hosts = neighbours("192.168.178.34")
        assertEquals(253, hosts.size)
        assertEquals("192.168.178.1", hosts.first())
        assertEquals("192.168.178.254", hosts.last())
        assertFalse("192.168.178.34" in hosts)
        assertTrue(homeNetworkHosts().all { parseEndpoint(it, "2942") is Parsed.Ok })
    }

    @Test
    fun `finds the game without a passphrase`() = runBlocking {
        MockGameServer(passphrase = "secret").use { game ->
            assertEquals(listOf(Endpoint("127.0.0.1", game.port)), findGames(listOf("127.0.0.1", "127.0.0.9"), game.port))
            assertEquals(1, game.refused)
        }
    }

    @Test
    fun `other programs and closed ports are not the game`() = runBlocking {
        val port = ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { other ->
            // Accepts the connection but never answers.
            assertEquals(emptyList<Endpoint>(), findGames(listOf("127.0.0.1"), other.localPort))
            other.localPort
        }
        assertEquals(emptyList<Endpoint>(), findGames(listOf("127.0.0.1"), port))
    }
}
