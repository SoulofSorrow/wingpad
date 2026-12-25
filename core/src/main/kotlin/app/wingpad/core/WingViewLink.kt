package app.wingpad.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ProtocolException
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Port on which WingView, the display on the PC, tells which panels it shows. */
const val WINGVIEW_PORT: Int = 2943

/** Timing of the connection to WingView. The tests shorten it. */
data class WingViewTiming(
    /** Silence after which the connection counts as broken. */
    val silenceMs: Int = 12_000,
    /** How long the last list stays valid without a connection. */
    val keepMs: Long = 10_000,
    val retryMs: Long = 10_000,
    /** Wait after a connection that had worked. */
    val reconnectMs: Long = 1_000,
    val deniedMs: Long = 30_000,
)

/**
 * Learns from WingView which panels the PC shows, so that the tablet can leave them out. Both sides
 * prove that they know the passphrase of the game without sending it. Protocol: `docs/shared-layout.md`.
 */
class WingViewLink(
    private val host: String,
    private val passphrase: Passphrase,
    private val port: Int = WINGVIEW_PORT,
    private val timing: WingViewTiming = WingViewTiming(),
) {
    private val mutableOnPc = MutableStateFlow<Set<PanelId>?>(null)
    private var expiry: Job? = null

    /** The panels on the PC, or null without WingView. */
    val onPc: StateFlow<Set<PanelId>?> = mutableOnPc.asStateFlow()

    private enum class End { FAILED, DENIED, BROKEN }

    /** Connects and keeps the connection up until the calling coroutine is cancelled. */
    suspend fun run(): Unit = coroutineScope {
        // A list from before the app left the screen.
        if (mutableOnPc.value != null) expire()
        while (true) {
            when (session()) {
                End.FAILED -> delay(timing.retryMs)
                End.DENIED -> delay(timing.deniedMs)
                End.BROKEN -> {
                    expire()
                    delay(timing.reconnectMs)
                }
            }
        }
    }

    private fun CoroutineScope.expire() {
        if (expiry?.isActive == true) return
        expiry = launch {
            delay(timing.keepMs)
            mutableOnPc.value = null
        }
    }

    private suspend fun session(): End = coroutineScope {
        val socket = Socket()
        // Reading blocks its thread; closing the socket is what ends it on cancellation.
        val closer = launch { try { awaitCancellation() } finally { socket.close() } }
        var proven = false
        try {
            withContext(Dispatchers.IO) {
                socket.connect(InetSocketAddress(host, port), CONNECT_MS)
                socket.soTimeout = timing.silenceMs
                val input = socket.getInputStream().buffered()
                if (!greet(socket, input)) return@withContext End.DENIED
                proven = true
                follow(socket, input)
            }
        } catch (_: IOException) {
            ensureActive()
            if (proven) End.BROKEN else End.FAILED
        } finally {
            closer.cancel()
        }
    }

    private suspend fun follow(socket: Socket, input: InputStream): Nothing {
        while (true) {
            val names = input.line().after("PANELS ").split(',')
            expiry?.cancelAndJoin()
            mutableOnPc.value = names.mapNotNull { name -> PanelId.entries.find { it.name == name } }.toSet()
            socket.say("OK")
        }
    }

    /** Exchanges the proofs. Returns false when WingView refuses this tablet. */
    private fun greet(socket: Socket, input: InputStream): Boolean {
        val theirs = input.line().after("WINGVIEW 1 ")
        if (!NONCE.matches(theirs)) throw ProtocolException("Bad greeting")
        val ours = ByteArray(16).also(SecureRandom()::nextBytes).toHex()
        socket.say("WINGPAD 1 $ours ${wingViewProof(passphrase, "tablet", theirs, ours)}")
        val answer = input.line()
        if (answer == "DENIED") return false
        val expected = wingViewProof(passphrase, "pc", theirs, ours)
        if (!MessageDigest.isEqual(answer.after("WELCOME ").toByteArray(), expected.toByteArray())) throw ProtocolException("Wrong proof")
        return true
    }

    private companion object {
        const val CONNECT_MS = 5_000
        const val LINE_MAX = 512
        val NONCE = Regex("[0-9a-f]{32}")

        fun Socket.say(line: String) = getOutputStream().write("$line\n".toByteArray())

        fun String.after(start: String): String =
            if (startsWith(start)) removePrefix(start) else throw ProtocolException("Unexpected line")

        /** Reads one line but never more than the protocol allows. */
        fun InputStream.line(): String {
            val text = StringBuilder()
            while (true) {
                val next = read()
                if (next == '\n'.code) return text.toString()
                if (next < 0 || next > 0x7e || text.length >= LINE_MAX - 1) throw ProtocolException("Broken line")
                text.append(next.toChar())
            }
        }
    }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

/** What [side] ("tablet" or "pc") sends to show that it knows the passphrase. */
internal fun wingViewProof(passphrase: Passphrase, side: String, pcNonce: String, tabletNonce: String): String {
    val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(passphrase.secret.toByteArray(), "HmacSHA256")) }
    return mac.doFinal("WingView/1 $side $pcNonce $tabletNonce".toByteArray()).toHex()
}
