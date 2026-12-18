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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Shape of the area a click is randomized in. */
enum class RngShape { CIRCLE, SQUARE, RECTANGLE, TRIANGLE, DRAWN }

/** How the random points are spread in the area. */
enum class RngDistribution {
    /** Every point of the area has the same chance. */
    UNIFORM,
    /** Points are denser near the chosen position, like a real finger, and rare on the border. */
    CENTER,
}

/**
 * Area a click or a swipe is randomized in, centered on the chosen position (the middle of a swipe).
 *
 * Sizes are in screen pixels. The circle, the square and the triangle use [width] as their diameter or side; the
 * rectangle uses [width] and [height]. A swipe area is laid from its first point to its second: its length along the
 * swipe is never shorter than the swipe plus [swipeMargin].
 *
 * @param polygon the drawn area for [RngShape.DRAWN]: x and y offsets from the chosen position, one pair after the
 * other.
 * @param swipeOnEdge true to take the swipe points on the border of the area, false to take them anywhere inside.
 * @param swipeMinLength the shortest random swipe allowed, in percent of the configured swipe.
 * @param swipeMaxAngle the largest deviation allowed from the configured swipe direction, in degrees.
 */
data class RngArea(
    val shape: RngShape = RngShape.CIRCLE,
    val width: Int = DEFAULT_RNG_SIZE,
    val height: Int = DEFAULT_RNG_SIZE,
    val distribution: RngDistribution = RngDistribution.CENTER,
    val polygon: List<Int> = emptyList(),
    val swipeOnEdge: Boolean = false,
    val swipeMargin: Int = 0,
    val swipeMinLength: Int = DEFAULT_SWIPE_MIN_LENGTH,
    val swipeMaxAngle: Int = DEFAULT_SWIPE_MAX_ANGLE,
) {

    /** @return the text stored in the database and in the backups for this area. */
    fun encode(): String = listOf(
        ENCODING_VERSION, shape.name, width, height, distribution.name, if (swipeOnEdge) 1 else 0, swipeMargin,
        swipeMinLength, swipeMaxAngle, polygon.joinToString(","),
    ).joinToString(";")

    companion object {
        /** @return the area stored in [text], or null if it can't be read. */
        fun decode(text: String): RngArea? = try {
            val parts = text.split(";")
            if (parts.size < 10 || parts[0].toInt() != ENCODING_VERSION) null
            else RngArea(
                shape = RngShape.valueOf(parts[1]),
                width = parts[2].toInt(),
                height = parts[3].toInt(),
                distribution = RngDistribution.valueOf(parts[4]),
                swipeOnEdge = parts[5] == "1",
                swipeMargin = parts[6].toInt(),
                swipeMinLength = parts[7].toInt(),
                swipeMaxAngle = parts[8].toInt(),
                polygon = parts[9].split(",").filter { it.isNotBlank() }.map { it.toInt() },
            )
        } catch (ex: IllegalArgumentException) {
            null
        }
    }
}

/** Randomization chosen for a single click or swipe. */
sealed class ActionRng {
    /** Use the global settings. */
    object Global : ActionRng()
    /** Never randomize this action. */
    object Off : ActionRng()
    /** Use this area instead of the global one. */
    data class Custom(val area: RngArea) : ActionRng()

    /** @return the text stored in the database, null for [Global]. */
    fun encode(): String? = when (this) {
        Global -> null
        Off -> OFF_VALUE
        is Custom -> area.encode()
    }

    companion object {
        /** @return the randomization stored in [text]; an unreadable value falls back to [Global]. */
        fun decode(text: String?): ActionRng = when (text) {
            null -> Global
            OFF_VALUE -> Off
            else -> RngArea.decode(text)?.let { Custom(it) } ?: Global
        }
    }
}

/**
 * The global randomization settings.
 *
 * @param enabled false to never randomize anything, whatever the actions say.
 * @param onCondition false to keep the clicks made on a detected condition on its exact center.
 */
data class RngSettings(
    val enabled: Boolean = false,
    val onCondition: Boolean = true,
    val area: RngArea = RngArea(),
) {

    /** @return the area for an action, or null if it must not be randomized. */
    fun areaFor(rng: ActionRng, onCondition: Boolean = false): RngArea? = when {
        !enabled || rng == ActionRng.Off -> null
        rng is ActionRng.Custom -> rng.area
        onCondition && !this.onCondition -> null
        else -> area
    }
}

/** A position in pixels, kept free of Android types so the randomization can be tested on the JVM. */
data class RngPoint(val x: Float, val y: Float)

/**
 * Draws random positions in an [RngArea].
 *
 * @param random the source of randomness, fixed in tests.
 */
class ClickRandomizer(private val random: Random = Random.Default) {

    /**
     * @param x the chosen position of the click.
     * @param y the chosen position of the click.
     * @param area the area around the position.
     * @return a random position in the area.
     */
    fun click(x: Float, y: Float, area: RngArea): RngPoint {
        val frame = clickFrame(x, y, area)
        return inside(area, frame).let { RngPoint(frame.centerX + it.x, frame.centerY + it.y) }
    }

    /**
     * @return the two random points of a swipe from ([fromX], [fromY]) to ([toX], [toY]), or the configured ones when
     * no pair respecting the length and direction limits is found.
     */
    fun swipe(fromX: Float, fromY: Float, toX: Float, toY: Float, area: RngArea): Pair<RngPoint, RngPoint> {
        val frame = swipeFrame(fromX, fromY, toX, toY, area)
        val length = hypot(toX - fromX, toY - fromY)
        val angle = atan2((toY - fromY).toDouble(), (toX - fromX).toDouble())
        val minLength = length * area.swipeMinLength / 100f
        val maxAngle = area.swipeMaxAngle * PI / 180

        repeat(SWIPE_TRIES) {
            val a = if (area.swipeOnEdge) edge(area, frame) else inside(area, frame)
            val b = if (area.swipeOnEdge) edge(area, frame) else inside(area, frame)
            val newLength = hypot(b.x - a.x, b.y - a.y)
            val deviation = abs(angleDifference(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble()), angle))
            if (newLength >= minLength && deviation <= maxAngle) {
                return RngPoint(frame.centerX + a.x, frame.centerY + a.y) to
                        RngPoint(frame.centerX + b.x, frame.centerY + b.y)
            }
        }
        return RngPoint(fromX, fromY) to RngPoint(toX, toY)
    }

    /** @return the border of the area as a closed polygon, as offsets from the frame center. */
    fun outline(area: RngArea, frame: RngFrame): List<RngPoint> = when (area.shape) {
        RngShape.CIRCLE -> (0 until OUTLINE_STEPS).map { i ->
            val t = 2 * PI * i / OUTLINE_STEPS
            val p = RngPoint((cos(t) * frame.halfAlong).toFloat(), (sin(t) * frame.halfAcross).toFloat())
            rotate(p, frame.rotation)
        }
        else -> corners(area, frame)?.map { rotate(it, frame.rotation) } ?: emptyList()
    }

    /** @return a point inside the area, as an offset from its center. */
    fun inside(area: RngArea, frame: RngFrame): RngPoint {
        val halfAlong = frame.halfAlong
        val halfAcross = frame.halfAcross
        val polygon = area.polygon.takeIf { area.shape == RngShape.DRAWN && it.size >= 6 }
        if (area.shape == RngShape.DRAWN && polygon == null) return RngPoint(0f, 0f)
        val box = polygon?.let { polygonBox(it) } ?: Box(-halfAlong, -halfAcross, halfAlong, halfAcross)
        if (box.width <= 0f && box.height <= 0f) return RngPoint(0f, 0f)

        repeat(INSIDE_TRIES) {
            val local = when (area.distribution) {
                RngDistribution.UNIFORM ->
                    RngPoint(box.left + random.nextFloat() * box.width, box.top + random.nextFloat() * box.height)
                RngDistribution.CENTER -> RngPoint(
                    box.centerX + gaussian() * box.width / CENTER_SPREAD,
                    box.centerY + gaussian() * box.height / CENTER_SPREAD,
                )
            }
            val isInside = polygon?.let { isInPolygon(local, it) }
                ?: isInShape(area.shape, local, halfAlong, halfAcross)
            if (isInside) return rotate(local, frame.rotation)
        }
        return RngPoint(0f, 0f)
    }

    /** @return a point on the border of the area, as an offset from its center. */
    fun edge(area: RngArea, frame: RngFrame): RngPoint {
        if (area.shape == RngShape.CIRCLE) {
            val t = random.nextDouble() * 2 * PI
            val p = RngPoint((cos(t) * frame.halfAlong).toFloat(), (sin(t) * frame.halfAcross).toFloat())
            return rotate(p, frame.rotation)
        }
        val corners = corners(area, frame) ?: return RngPoint(0f, 0f)
        val sides = corners.indices.map { corners[it] to corners[(it + 1) % corners.size] }
        val lengths = sides.map { (a, b) -> hypot(b.x - a.x, b.y - a.y) }
        var position = random.nextFloat() * lengths.sum()
        sides.forEachIndexed { index, (a, b) ->
            if (position <= lengths[index] || index == sides.lastIndex) {
                val t = if (lengths[index] > 0f) min(position / lengths[index], 1f) else 0f
                return rotate(RngPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t), frame.rotation)
            }
            position -= lengths[index]
        }
        return RngPoint(0f, 0f)
    }

    /** @return the corners of a polygonal area before rotation, null for a circle or an area not drawn yet. */
    private fun corners(area: RngArea, frame: RngFrame): List<RngPoint>? = when (area.shape) {
        RngShape.CIRCLE -> null
        RngShape.TRIANGLE -> triangle(frame.halfAlong)
        RngShape.DRAWN -> area.polygon.takeIf { it.size >= 6 }
            ?.chunked(2)?.map { RngPoint(it[0].toFloat(), it[1].toFloat()) }
        else -> listOf(
            RngPoint(-frame.halfAlong, -frame.halfAcross), RngPoint(frame.halfAlong, -frame.halfAcross),
            RngPoint(frame.halfAlong, frame.halfAcross), RngPoint(-frame.halfAlong, frame.halfAcross),
        )
    }

    private fun isInShape(shape: RngShape, p: RngPoint, halfAlong: Float, halfAcross: Float): Boolean = when (shape) {
        RngShape.CIRCLE -> {
            val nx = if (halfAlong > 0f) p.x / halfAlong else 0f
            val ny = if (halfAcross > 0f) p.y / halfAcross else 0f
            nx * nx + ny * ny <= 1f
        }
        RngShape.SQUARE, RngShape.RECTANGLE -> abs(p.x) <= halfAlong && abs(p.y) <= halfAcross
        RngShape.TRIANGLE ->
            isInPolygon(p, triangle(halfAlong).flatMap { listOf(it.x.roundToInt(), it.y.roundToInt()) })
        RngShape.DRAWN -> false
    }

    /** Equilateral triangle of side 2 * [half] centered on its centroid, pointing along the x axis. */
    private fun triangle(half: Float): List<RngPoint> {
        val r = 2 * half / sqrt(3f)
        return (0 until 3).map { i ->
            val t = 2 * PI * i / 3
            RngPoint((cos(t) * r).toFloat(), (sin(t) * r).toFloat())
        }
    }

    private fun gaussian(): Float {
        val u = 1.0 - random.nextDouble()
        val v = random.nextDouble()
        return (sqrt(-2.0 * kotlin.math.ln(u)) * cos(2 * PI * v)).toFloat()
    }

    private fun rotate(p: RngPoint, rotation: Double): RngPoint {
        if (rotation == 0.0) return p
        val c = cos(rotation).toFloat()
        val s = sin(rotation).toFloat()
        return RngPoint(p.x * c - p.y * s, p.x * s + p.y * c)
    }

    private fun angleDifference(a: Double, b: Double): Double {
        var d = a - b
        while (d > PI) d -= 2 * PI
        while (d < -PI) d += 2 * PI
        return d
    }

    private data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
        val centerX get() = (left + right) / 2
        val centerY get() = (top + bottom) / 2
    }

    private fun polygonBox(polygon: List<Int>): Box {
        val xs = polygon.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = polygon.filterIndexed { i, _ -> i % 2 == 1 }
        return Box(
            xs.minOrNull()!!.toFloat(), ys.minOrNull()!!.toFloat(),
            xs.maxOrNull()!!.toFloat(), ys.maxOrNull()!!.toFloat(),
        )
    }
}

/**
 * Where an area is laid on the screen.
 *
 * @param halfAlong half the size of the area along the swipe, or half its width for a click.
 * @param halfAcross half the size of the area across the swipe, or half its height for a click.
 * @param rotation the angle of the swipe in radians, 0 for a click and for a drawn area.
 */
data class RngFrame(
    val centerX: Float,
    val centerY: Float,
    val halfAlong: Float,
    val halfAcross: Float,
    val rotation: Double,
)

/** @return where [area] is laid around a click at ([x], [y]). */
fun clickFrame(x: Float, y: Float, area: RngArea): RngFrame {
    val half = area.width / 2f
    return RngFrame(x, y, half, if (area.shape == RngShape.RECTANGLE) area.height / 2f else half, 0.0)
}

/** @return where [area] is laid around a swipe: on its middle, turned from its first point to its second. */
fun swipeFrame(fromX: Float, fromY: Float, toX: Float, toY: Float, area: RngArea): RngFrame {
    val length = hypot(toX - fromX, toY - fromY)
    val along = max(area.width.toFloat(), length + area.swipeMargin) / 2
    return RngFrame(
        centerX = (fromX + toX) / 2,
        centerY = (fromY + toY) / 2,
        halfAlong = along,
        halfAcross = if (area.shape == RngShape.RECTANGLE) area.height / 2f else along,
        rotation = if (area.shape == RngShape.DRAWN) 0.0 else atan2((toY - fromY).toDouble(), (toX - fromX).toDouble()),
    )
}

/** @return true if [p] is inside the polygon given as x and y pairs (even-odd rule). */
fun isInPolygon(p: RngPoint, polygon: List<Int>): Boolean {
    var inside = false
    val n = polygon.size / 2
    var j = n - 1
    for (i in 0 until n) {
        val xi = polygon[2 * i].toFloat()
        val yi = polygon[2 * i + 1].toFloat()
        val xj = polygon[2 * j].toFloat()
        val yj = polygon[2 * j + 1].toFloat()
        if ((yi > p.y) != (yj > p.y) && p.x < (xj - xi) * (p.y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

/** Default diameter or side of a random area, in pixels. */
const val DEFAULT_RNG_SIZE = 40
/** Default shortest random swipe, in percent of the configured one. */
const val DEFAULT_SWIPE_MIN_LENGTH = 60
/** Default largest deviation of a random swipe, in degrees. */
const val DEFAULT_SWIPE_MAX_ANGLE = 30

private const val ENCODING_VERSION = 1
private const val OFF_VALUE = "off"
private const val SWIPE_TRIES = 50
private const val INSIDE_TRIES = 40
private const val OUTLINE_STEPS = 48
/** The box size divided by this is the standard deviation of [RngDistribution.CENTER]. */
private const val CENTER_SPREAD = 5f
