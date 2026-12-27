package dev.djabari.growingexpensetracker.ui

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class ShakeTest {
    private val gravity = 9.81f

    /** How often a shake is noticed in [seconds] of moving back and forth, [strength] times as strong as gravity. */
    private fun shakes(strength: Float, perSecond: Double, seconds: Double = 2.0, noise: Float = 0f): Int {
        val detector = ShakeDetector()
        val random = Random(1)
        return (0 until (seconds * 50).toInt()).count { i ->
            val move = strength * gravity * sin(2 * PI * perSecond * i / 50).toFloat()
            detector.moved(move + random.nextFloat() * noise * gravity, 0f, gravity, i * 20L)
        }
    }

    @Test
    fun `a shake is noticed once`() {
        assertEquals(1, shakes(strength = 3f, perSecond = 4.0, seconds = 1.0))
        assertEquals(1, shakes(strength = 2.5f, perSecond = 3.0, seconds = 1.5))
        assertEquals(1, shakes(strength = 3f, perSecond = 4.0, seconds = 1.0, noise = 0.3f))
    }

    @Test
    fun `walking, running and putting the phone down aren't one`() {
        assertEquals(0, shakes(strength = 0.6f, perSecond = 2.0, seconds = 60.0, noise = 0.2f))
        assertEquals(0, shakes(strength = 1.5f, perSecond = 2.7, seconds = 60.0, noise = 0.2f))
        val detector = ShakeDetector()
        // Two hard hits, a second apart.
        val hits = listOf(1f, 1f, 5f, 1f, 1f, 1f, 4f, 1f)
        assertEquals(0, hits.withIndex().count { (i, force) -> detector.moved(0f, 0f, force * gravity, i * 250L) })
    }
}
