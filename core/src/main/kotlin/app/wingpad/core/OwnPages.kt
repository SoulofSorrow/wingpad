package app.wingpad.core

/** Longest name of an own page, in code points. */
const val PAGE_NAME_MAX: Int = 24

/** An own page of the player. [id] never changes. An empty [name] stands for the standard name on screen. */
data class OwnPage(val id: String, val name: String, val actions: List<String> = emptyList())

private val PAGE_ID = Regex("[a-z0-9]{1,16}")
private val ACTION = Regex("[!-+\\--9<-~]{1,64}")
private val NAME_HEX = Regex("([0-9a-f]{2})*")

/** What the player typed as a name, without anything the name of a page may not hold. May be empty. */
fun cleanPageName(typed: String): String {
    val plain = typed.filterNot(Char::isISOControl).trim()
    val length = plain.codePointCount(0, plain.length).coerceAtMost(PAGE_NAME_MAX)
    return plain.substring(0, plain.offsetByCodePoints(0, length)).trim()
}

/** The form for storage and for WingView, described in `docs/shared-layout.md`. */
fun encodeOwnPages(pages: List<OwnPage>): String = pages.joinToString(";") { page ->
    "${page.id}:${page.name.toByteArray().toHex()}:${page.actions.joinToString(",")}"
}.ifEmpty { "-" }

/** Reads [encodeOwnPages]'s output, or returns null when any part of it breaks the rules. */
fun decodeOwnPages(text: String): List<OwnPage>? {
    if (text == "-") return emptyList()
    val pages = text.split(';').map { page ->
        val parts = page.split(':')
        if (parts.size != 3) return null
        val (id, hex, list) = parts
        val actions = if (list.isEmpty()) emptyList() else list.split(',')
        if (!PAGE_ID.matches(id) || !NAME_HEX.matches(hex)) return null
        if (!actions.all(ACTION::matches) || actions.toSet().size != actions.size) return null
        val name = String(hex.chunked(2).filter(String::isNotEmpty).map { it.toInt(16).toByte() }.toByteArray())
        if (name.codePointCount(0, name.length) > PAGE_NAME_MAX || name != name.trim() || name.any(Char::isISOControl)) return null
        OwnPage(id, name, actions)
    }
    // Also refuses bytes that are not UTF-8, which do not survive the way back.
    return pages.takeIf { all -> all.distinctBy(OwnPage::id).size == all.size && encodeOwnPages(all) == text }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
