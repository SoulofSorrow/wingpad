package app.wingpad.core

import kotlin.random.Random

/** Delay before reconnect attempt [attempt]: 1 s, doubled up to 30 s, with 20 percent jitter. */
fun backoffMillis(attempt: Int, random: Random = Random.Default): Long {
    val base = (1_000L shl attempt.coerceIn(0, 5)).coerceAtMost(30_000L)
    return (base * (0.8 + 0.4 * random.nextDouble())).toLong()
}
