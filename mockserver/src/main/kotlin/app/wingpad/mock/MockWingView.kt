package app.wingpad.mock

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/** A stand-in for WingView, the display on the PC. The public fields let tests provoke failures. */
class MockWingView(private val passphrase: String, port: Int = 0) : AutoCloseable {
    private val server = ServerSocket(port, 5, InetAddress.getLoopbackAddress())
    private val open = CopyOnWriteArrayList<Socket>()

    val port: Int get() = server.localPort

    /** Lines received, in order. */
    val received = CopyOnWriteArrayList<String>()

    /** Everything after the word `PANELS` in the next greeting. */
    @Volatile
    var panels = "-"

    @Volatile
    private var tabletNonce = ""
    private var asked = 0

    /** While true, the PC proves itself with a wrong passphrase. */
    @Volatile
    var impostor = false

    init {
        thread(isDaemon = true, name = "mock-wingview") {
            try {
                while (true) server.accept().let { socket -> thread(isDaemon = true) { serve(socket) } }
            } catch (_: IOException) {
                // Closed.
            }
        }
    }

    private fun serve(socket: Socket) = try {
        open += socket
        val lines = socket.getInputStream().bufferedReader()
        send(socket, "WINGVIEW 1 $SERVER_NONCE")
        val greeting = lines.readLine().orEmpty()
        received += greeting
        val (nonce, proof) = greeting.removePrefix("WINGPAD 1 ").split(' ')
        tabletNonce = nonce
        asked = 0
        if (proof != proof(passphrase, "tablet", nonce)) {
            send(socket, "DENIED")
            socket.close()
        } else {
            send(socket, "WELCOME ${proof(if (impostor) "guessed" else passphrase, "pc", nonce)}")
            send(socket, "PANELS $panels")
            while (true) received += lines.readLine() ?: break
        }
    } catch (_: IOException) {
        // The other side went away.
    }

    private fun send(socket: Socket, line: String) = socket.getOutputStream().write("$line\n".toByteArray())

    /** Sends a line to everyone who is connected. */
    fun say(line: String) = open.filter { !it.isClosed }.forEach { send(it, line) }

    /** Sends a signed line about own pages and returns the answer without its signature. */
    fun ask(line: String): String {
        val before = received.size
        asked++
        say("$line ${sign("pc", line)}")
        val end = System.nanoTime() + 3_000_000_000
        while (received.size == before) {
            check(System.nanoTime() < end) { "no answer" }
            Thread.sleep(5)
        }
        val answer = received.last().substringBeforeLast(' ')
        check(received.last() == "$answer ${sign("tablet", answer)}") { "wrong signature" }
        return answer
    }

    private fun sign(side: String, line: String) = hmac(passphrase, "WingView/1 pages $side $SERVER_NONCE $tabletNonce $asked $line")

    fun dropAll() {
        open.forEach(Socket::close)
        open.clear()
    }

    override fun close() {
        server.close()
        dropAll()
    }

    private fun proof(key: String, side: String, nonce: String): String = hmac(key, "WingView/1 $side $SERVER_NONCE $nonce")

    private fun hmac(key: String, text: String): String =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key.toByteArray(), "HmacSHA256")) }
            .doFinal(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SERVER_NONCE = "000102030405060708090a0b0c0d0e0f"
    }
}
