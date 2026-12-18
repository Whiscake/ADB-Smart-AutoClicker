/*
 * Copyright (C) 2026 Whiscake
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place - Suite 330, Boston, MA  02111-1307, USA.
 */
package com.buzbuz.smartautoclicker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

/** Tests for the click and swipe randomization. */
class ClickRngTests {

    private val randomizer = ClickRandomizer(Random(SEED))

    @Test
    fun clickInCircle() {
        RngDistribution.values().forEach { distribution ->
            val area = RngArea(shape = RngShape.CIRCLE, width = 40, distribution = distribution)
            repeat(SAMPLES) {
                val p = randomizer.click(100f, 200f, area)
                assertTrue(hypot(p.x - 100f, p.y - 200f) <= 20.01f)
            }
        }
    }

    @Test
    fun clickInRectangle() {
        val area = RngArea(shape = RngShape.RECTANGLE, width = 60, height = 10, distribution = RngDistribution.UNIFORM)
        var widest = 0f
        repeat(SAMPLES) {
            val p = randomizer.click(0f, 0f, area)
            assertTrue(abs(p.x) <= 30.01f && abs(p.y) <= 5.01f)
            widest = maxOf(widest, abs(p.x))
        }
        assertTrue(widest > 20f)
    }

    @Test
    fun clickInTriangle() {
        val area = RngArea(shape = RngShape.TRIANGLE, width = 50, distribution = RngDistribution.UNIFORM)
        val corners = randomizer.outline(area, clickFrame(0f, 0f, area))
            .flatMap { listOf(it.x.toInt(), it.y.toInt()) }
        repeat(SAMPLES) {
            val p = randomizer.click(0f, 0f, area)
            assertTrue(isInPolygon(p, corners) || hypot(p.x, p.y) < 1f || nearBorder(p, corners))
        }
    }

    @Test
    fun clickInDrawnArea() {
        val square = listOf(0, 0, 30, 0, 30, 30, 0, 30)
        val area = RngArea(shape = RngShape.DRAWN, polygon = square, distribution = RngDistribution.UNIFORM)
        repeat(SAMPLES) {
            val p = randomizer.click(500f, 500f, area)
            assertTrue(p.x in 500f..530f && p.y in 500f..530f)
        }
    }

    @Test
    fun drawnAreaNotDrawnYetKeepsPosition() {
        val p = randomizer.click(10f, 20f, RngArea(shape = RngShape.DRAWN))
        assertEquals(RngPoint(10f, 20f), p)
    }

    @Test
    fun centerDistributionIsDenserInTheMiddle() {
        val area = RngArea(shape = RngShape.SQUARE, width = 100, distribution = RngDistribution.CENTER)
        val nearCenter = (0 until SAMPLES).count {
            val p = randomizer.click(0f, 0f, area)
            abs(p.x) < 25f && abs(p.y) < 25f
        }
        assertTrue(nearCenter > SAMPLES * 0.6)
    }

    @Test
    fun swipeKeepsLengthAndDirection() {
        val area = RngArea(shape = RngShape.CIRCLE, width = 80, swipeMinLength = 60, swipeMaxAngle = 30)
        repeat(SAMPLES) {
            val (a, b) = randomizer.swipe(100f, 500f, 500f, 500f, area)
            assertTrue(hypot(b.x - a.x, b.y - a.y) >= 240f - 0.01f)
            assertTrue(abs(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())) <= PI / 6 + 1e-6)
        }
    }

    @Test
    fun swipeOnEdgeStaysOnTheCircle() {
        val area = RngArea(shape = RngShape.CIRCLE, width = 0, swipeOnEdge = true, swipeMinLength = 0, swipeMaxAngle = 180)
        repeat(SAMPLES) {
            val (a, _) = randomizer.swipe(0f, 0f, 200f, 0f, area)
            assertEquals(100f, hypot(a.x - 100f, a.y), 0.5f)
        }
    }

    @Test
    fun swipeAreaFollowsTheDirection() {
        val area = RngArea(
            shape = RngShape.RECTANGLE, width = 0, height = 20, distribution = RngDistribution.UNIFORM,
            swipeMinLength = 0, swipeMaxAngle = 180,
        )
        repeat(SAMPLES) {
            val (a, b) = randomizer.swipe(0f, 0f, 0f, 300f, area)
            assertTrue(abs(a.x) <= 10.01f && abs(b.x) <= 10.01f)
        }
    }

    @Test
    fun encoding() {
        val area = RngArea(
            shape = RngShape.DRAWN, width = 12, height = 34, distribution = RngDistribution.UNIFORM,
            polygon = listOf(-1, 2, 3, -4, 5, 6), swipeOnEdge = true, swipeMargin = 7, swipeMinLength = 80,
            swipeMaxAngle = 15,
        )
        assertEquals(area, RngArea.decode(area.encode()))
        assertEquals(ActionRng.Global, ActionRng.decode(null))
        assertEquals(ActionRng.Off, ActionRng.decode(ActionRng.Off.encode()))
        assertEquals(ActionRng.Custom(area), ActionRng.decode(ActionRng.Custom(area).encode()))
        assertEquals(ActionRng.Global, ActionRng.decode("garbage"))
    }

    @Test
    fun settingsChooseTheArea() {
        val global = RngArea(width = 10)
        val custom = RngArea(width = 99)
        val on = RngSettings(enabled = true, onCondition = false, area = global)
        assertEquals(global, on.areaFor(ActionRng.Global))
        assertEquals(custom, on.areaFor(ActionRng.Custom(custom)))
        assertNull(on.areaFor(ActionRng.Off))
        assertNull(on.areaFor(ActionRng.Global, onCondition = true))
        assertEquals(custom, on.areaFor(ActionRng.Custom(custom), onCondition = true))
        assertNull(on.copy(enabled = false).areaFor(ActionRng.Custom(custom)))
    }

    @Test
    fun latencyStaysInRange() {
        val random = Random(SEED)
        val drawn = (0 until SAMPLES).map { LatencyRange(5, 10).draw(random) }.toSet()
        assertEquals((5L..10L).toSet(), drawn)
        assertTrue((0 until SAMPLES).all { LatencyRange(10, 5).draw(random) in 5L..10L })
        assertEquals(0L, LatencyRange(0, 0).draw(random))
    }

    @Test
    fun latencyEncodingAndSettings() {
        val custom = ActionLatency.Custom(LatencyRange(3, 40))
        assertEquals(custom, ActionLatency.decode(custom.encode()))
        assertEquals(ActionLatency.Off, ActionLatency.decode(ActionLatency.Off.encode()))
        assertEquals(ActionLatency.Global, ActionLatency.decode(null))
        assertEquals(ActionLatency.Global, ActionLatency.decode("x-y"))
        val settings = LatencySettings(enabled = true)
        assertEquals(LatencyRange(5, 10), settings.rangeFor(ActionLatency.Global))
        assertEquals(custom.range, settings.rangeFor(custom))
        assertNull(settings.rangeFor(ActionLatency.Off))
        assertNull(settings.copy(enabled = false).rangeFor(custom))
    }

    private fun nearBorder(p: RngPoint, polygon: List<Int>): Boolean =
        (-1..1).any { dx -> (-1..1).any { dy -> isInPolygon(RngPoint(p.x + dx, p.y + dy), polygon) } }
}

private const val SEED = 42
private const val SAMPLES = 500
