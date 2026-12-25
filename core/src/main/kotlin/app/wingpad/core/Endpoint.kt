package app.wingpad.core

/** Port the game listens on unless `grpc.client.server.port` says otherwise. */
const val DEFAULT_PORT: Int = 2942

/** Longest passphrase the game accepts, in bytes. */
const val PASSPHRASE_MAX: Int = 128

/** Why the text entered for a connection cannot be used. */
enum class InputError { HOST_EMPTY, HOST_INVALID, HOST_PUBLIC, PORT_INVALID, PASSPHRASE_TOO_LONG, PASSPHRASE_NOT_ASCII }

/** Address of the computer that runs the game. */
data class Endpoint(val host: String, val port: Int) {
    override fun toString(): String = if (':' in host) "[$host]:$port" else "$host:$port"
}

/** Outcome of checking user input: a usable value or the reason it was refused. */
sealed interface Parsed<out T> {
    data class Ok<T>(val value: T) : Parsed<T>
    data class Bad(val error: InputError) : Parsed<Nothing>
}

private val HOST_NAME = Regex("[A-Za-z0-9]([A-Za-z0-9._-]{0,251}[A-Za-z0-9])?")
private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

/**
 * Checks the address the player typed.
 *
 * The game does not encrypt the connection, so public addresses are refused: the passphrase must
 * never cross the internet in the clear. The shared range 100.64.0.0/10 is allowed because
 * WireGuard style overlay networks use it and encrypt on their own.
 */
fun parseEndpoint(host: String, port: String): Parsed<Endpoint> {
    val name = host.trim().removePrefix("http://").trimEnd('/').removeSurrounding("[", "]")
    if (name.isEmpty()) return Parsed.Bad(InputError.HOST_EMPTY)
    val number = port.trim().toIntOrNull()?.takeIf { it in 1024..65535 }
        ?: return Parsed.Bad(InputError.PORT_INVALID)
    return when {
        IPV4.matches(name) -> {
            val parts = name.split('.').map(String::toInt)
            when {
                parts.any { it > 255 } -> Parsed.Bad(InputError.HOST_INVALID)
                !isLocalIpv4(parts) -> Parsed.Bad(InputError.HOST_PUBLIC)
                else -> Parsed.Ok(Endpoint(name, number))
            }
        }
        ':' in name -> when {
            !name.all { it.isLetterOrDigit() || it in ":.%" } -> Parsed.Bad(InputError.HOST_INVALID)
            !isLocalIpv6(name) -> Parsed.Bad(InputError.HOST_PUBLIC)
            else -> Parsed.Ok(Endpoint(name, number))
        }
        !HOST_NAME.matches(name) -> Parsed.Bad(InputError.HOST_INVALID)
        !isLocalName(name) -> Parsed.Bad(InputError.HOST_PUBLIC)
        else -> Parsed.Ok(Endpoint(name, number))
    }
}

private fun isLocalIpv4(parts: List<Int>): Boolean {
    val (a, b) = parts
    return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) ||
        (a == 169 && b == 254) || (a == 100 && b in 64..127)
}

private fun isLocalIpv6(name: String): Boolean {
    val lower = name.lowercase()
    return lower == "::1" || Regex("fe[89ab][0-9a-f]:.*").matches(lower) || Regex("f[cd][0-9a-f]{2}:.*").matches(lower)
}

private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".internal", ".home.arpa", ".fritz.box", ".ts.net", ".localdomain")

private fun isLocalName(name: String): Boolean =
    '.' !in name || LOCAL_SUFFIXES.any { name.lowercase().endsWith(it) }

/** The secret the game shows under Options > Comms. `toString` never reveals it. */
class Passphrase private constructor(internal val secret: String) {
    override fun toString(): String = "Passphrase(..)"
    override fun equals(other: Any?): Boolean = other is Passphrase && other.secret == secret
    override fun hashCode(): Int = secret.hashCode()

    companion object {
        /** Trims pasted text. Blank text means that no passphrase is set. */
        fun parse(pasted: String): Parsed<Passphrase?> {
            val text = pasted.trim()
            return when {
                text.isEmpty() -> Parsed.Ok(null)
                text.any { it.code !in 0x20..0x7e } -> Parsed.Bad(InputError.PASSPHRASE_NOT_ASCII)
                text.length > PASSPHRASE_MAX -> Parsed.Bad(InputError.PASSPHRASE_TOO_LONG)
                else -> Parsed.Ok(Passphrase(text))
            }
        }
    }
}
