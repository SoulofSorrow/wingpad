package app.wingpad.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** What is shown in place of a value the game does not send. */
const val NO_VALUE: String = "--"

/** Text for the values on screen. */
class Format(private val locale: Locale) {
    fun whole(value: Number?): String = value?.let { NumberFormat.getIntegerInstance(locale).format(it.toDouble().roundToLong()) } ?: NO_VALUE

    fun decimal(value: Float?, digits: Int = 1): String {
        if (value == null) return NO_VALUE
        // Avoids a flickering "-0.0".
        val steady = if (abs(value) < 0.5f / Math.pow(10.0, digits.toDouble())) 0f else value
        return String.format(locale, "%.${digits}f", steady)
    }

    fun megabits(bitsPerSecond: Long): String = decimal(bitsPerSecond / 1_000_000f, if (bitsPerSecond < 10_000_000) 2 else 0)

    fun percent(ratio: Float?): String = ratio?.let { "${(it * 100).roundToInt()} %" } ?: NO_VALUE

    fun heading(degrees: Float?): String =
        degrees?.let { String.format(Locale.ROOT, "%03d\u00b0", Math.floorMod(it.roundToInt(), 360)) } ?: NO_VALUE

    fun distance(meters: Double?): String {
        if (meters == null) return NO_VALUE
        val size = abs(meters)
        return when {
            size < 10_000 -> "${whole(meters)} m"
            size < 10_000_000 -> "${whole(meters / 1_000)} km"
            size < 1_000_000_000 -> String.format(locale, "%.1f Mm", meters / 1_000_000)
            else -> String.format(locale, "%.1f Gm", meters / 1_000_000_000)
        }
    }

    /** `m:ss` below one hour, `h:mm:ss` above; never negative. */
    fun duration(seconds: Long?): String {
        if (seconds == null) return NO_VALUE
        val left = seconds.coerceAtLeast(0)
        return if (left < 3600) {
            String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60)
        } else {
            String.format(Locale.ROOT, "%d:%02d:%02d", left / 3600, left / 60 % 60, left % 60)
        }
    }
}
