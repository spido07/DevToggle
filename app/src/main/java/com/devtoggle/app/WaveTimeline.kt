package com.devtoggle.app

/** Timing of one colour wave, in milliseconds. No Android types, so it can be unit tested. */
class WaveTimeline(private val on: Boolean) {
    val closeAt = if (on) 1250f else 700f
    val total = closeAt + CLOSE

    /** How much of the screen the colour covers, 0..1. */
    fun cover(ms: Float): Float = when {
        ms <= closeAt -> 1f - cube(1f - span(ms, 0f, OPEN))
        else -> 1f - cube(span(ms, closeAt, CLOSE))
    }

    /** Progress of one part of the drawing, 0..1. Turning off plays it backwards. */
    fun part(ms: Float, delay: Float, duration: Float): Float =
        if (on) span(ms, delay + LEAD, duration)
        else 1f - span(ms, LEAD, duration * 0.8f).let { it * it }

    private fun span(ms: Float, from: Float, length: Float) = ((ms - from) / length).coerceIn(0f, 1f)
    private fun cube(x: Float) = x * x * x

    private companion object {
        const val OPEN = 420f
        const val CLOSE = 340f
        const val LEAD = 130f
    }
}
