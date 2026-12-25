package app.wingpad.mock

import java.io.IOException
import java.net.InetAddress
import kotlin.system.exitProcess

/** Starts the mock on all interfaces so that a phone in the same network can reach it. */
fun main(args: Array<String>) {
    val port = (args.getOrNull(0) ?: "2942").toIntOrNull()
    val passphrase = args.getOrNull(1) ?: "demo"
    if (port == null || port !in 1024..65535) {
        System.err.println("Usage: mockserver [port 1024-65535] [passphrase]")
        exitProcess(2)
    }
    val server = try {
        MockGameServer(InetAddress.getByName("0.0.0.0"), port, passphrase)
    } catch (error: IOException) {
        System.err.println("Cannot listen on port $port: ${error.message}")
        exitProcess(1)
    }
    println("Mock game listens on port ${server.port}, passphrase \"$passphrase\". Stop it with Ctrl+C.")
    server.awaitTermination()
}
