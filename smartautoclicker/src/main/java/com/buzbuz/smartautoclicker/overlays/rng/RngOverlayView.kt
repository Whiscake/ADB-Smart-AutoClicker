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
 * along with this program; If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.overlays.rng

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View

import androidx.core.content.ContextCompat

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.domain.ClickRandomizer
import com.buzbuz.smartautoclicker.domain.RngArea
import com.buzbuz.smartautoclicker.domain.RngPoint
import com.buzbuz.smartautoclicker.domain.clickFrame
import com.buzbuz.smartautoclicker.domain.swipeFrame

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the [RngOverlayView] shows. */
sealed class RngOverlayContent {

    /**
     * The user draws the random area around a click, or around the middle of a swipe.
     * @param from the click, or the first point of the swipe.
     * @param to the second point of the swipe, null for a click.
     */
    class Draw(val from: PointF, val to: PointF? = null) : RngOverlayContent()

    /**
     * The random area of a click or a swipe, with points drawn the way the scenario draws them.
     * @param from the click, or the first point of the swipe.
     * @param to the second point of the swipe, null for a click.
     */
    class Preview(val from: PointF, val to: PointF?, val area: RngArea) : RngOverlayContent()

    /** The positions of the clicks and swipes of an event, numbered in their execution order. */
    class Positions(val markers: List<PositionMarker>) : RngOverlayContent()
}

/**
 * A click or a swipe shown by [RngOverlayContent.Positions].
 * @param number the number written on the marker.
 * @param from the click, or the first point of the swipe.
 * @param to the second point of the swipe, null for a click.
 */
data class PositionMarker(val number: Int, val from: PointF, val to: PointF? = null)

/** Full screen view drawing an [RngOverlayContent], and recording the area drawn by the user in draw mode. */
@SuppressLint("ViewConstructor")
class RngOverlayView(
    context: Context,
    private val content: RngOverlayContent,
    private val onAreaDrawn: (Boolean) -> Unit = {},
) : View(context) {

    private val density = resources.displayMetrics.density
    private val green = ContextCompat.getColor(context, R.color.primary)
    private val blue = ContextCompat.getColor(context, R.color.accent)

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = ContextCompat.getColor(context, R.color.overlayViewPrimary)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = blue
        alpha = AREA_ALPHA
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.overlayViewPrimary)
        textSize = 14 * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        setShadowLayer(3 * density, 0f, 0f, 0xFF000000.toInt())
    }

    /** The drawn border, in screen coordinates. */
    private val drawnPoints = mutableListOf<PointF>()
    private var isDrawing = false

    /** Precomputed outline and sample points of the preview, in screen coordinates. */
    private val previewOutline = Path()
    private val previewStarts = mutableListOf<RngPoint>()
    private val previewEnds = mutableListOf<RngPoint>()

    init {
        if (content is RngOverlayContent.Preview) computePreview(content)
    }

    /** @return the drawn area as offsets from the click or the swipe middle, or null if nothing usable is drawn. */
    fun drawnPolygon(): List<Int>? {
        if (content !is RngOverlayContent.Draw || isDrawing) return null
        val points = simplify(drawnPoints)
        if (points.size < 3) return null
        val center = content.center()
        return points.flatMap { listOf((it.x - center.x).roundToInt(), (it.y - center.y).roundToInt()) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (content !is RngOverlayContent.Draw) return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                drawnPoints.clear()
                drawnPoints.add(PointF(event.x, event.y))
                isDrawing = true
                onAreaDrawn(false)
            }
            MotionEvent.ACTION_MOVE -> {
                val last = drawnPoints.last()
                if (hypot(event.x - last.x, event.y - last.y) >= MIN_STEP * density) {
                    drawnPoints.add(PointF(event.x, event.y))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDrawing = false
                onAreaDrawn(drawnPolygon() != null)
            }
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        when (content) {
            is RngOverlayContent.Draw -> drawDraw(canvas, content)
            is RngOverlayContent.Preview -> drawPreview(canvas, content)
            is RngOverlayContent.Positions -> content.markers.forEach { drawMarker(canvas, it) }
        }
    }

    private fun drawDraw(canvas: Canvas, draw: RngOverlayContent.Draw) {
        if (drawnPoints.size >= 2) {
            val path = Path().apply {
                moveTo(drawnPoints.first().x, drawnPoints.first().y)
                drawnPoints.drop(1).forEach { lineTo(it.x, it.y) }
                if (!isDrawing) close()
            }
            if (!isDrawing) canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, outlinePaint)
        }
        drawPoint(canvas, draw.from, green)
        draw.to?.let { to ->
            drawArrow(canvas, draw.from, to, green)
            drawPoint(canvas, to, blue)
        }
    }

    private fun drawPreview(canvas: Canvas, preview: RngOverlayContent.Preview) {
        canvas.drawPath(previewOutline, fillPaint)
        canvas.drawPath(previewOutline, outlinePaint)
        val radius = DOT_RADIUS * density
        dotPaint.color = green
        previewStarts.forEach { canvas.drawCircle(it.x, it.y, radius, dotPaint) }
        dotPaint.color = blue
        previewEnds.forEach { canvas.drawCircle(it.x, it.y, radius, dotPaint) }
        preview.to?.let { drawArrow(canvas, preview.from, it, outlinePaint.color) }
        drawPoint(canvas, preview.from, green)
        preview.to?.let { drawPoint(canvas, it, blue) }
    }

    private fun drawMarker(canvas: Canvas, marker: PositionMarker) {
        marker.to?.let { to ->
            drawArrow(canvas, marker.from, to, blue)
            drawPoint(canvas, to, blue)
        }
        drawPoint(canvas, marker.from, green)
        val textY = marker.from.y - MARKER_RADIUS * density - 4 * density
        canvas.drawText(marker.number.toString(), marker.from.x, textY, textPaint)
    }

    private fun drawPoint(canvas: Canvas, point: PointF, color: Int) {
        markerPaint.color = color
        canvas.drawCircle(point.x, point.y, MARKER_RADIUS * density, markerPaint)
        dotPaint.color = color
        canvas.drawCircle(point.x, point.y, 2 * density, dotPaint)
    }

    private fun drawArrow(canvas: Canvas, from: PointF, to: PointF, color: Int) {
        markerPaint.color = color
        canvas.drawLine(from.x, from.y, to.x, to.y, markerPaint)
        val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
        val head = ARROW_HEAD * density
        listOf(angle + ARROW_ANGLE, angle - ARROW_ANGLE).forEach { side ->
            canvas.drawLine(
                to.x, to.y,
                (to.x - cos(side) * head).toFloat(), (to.y - sin(side) * head).toFloat(),
                markerPaint,
            )
        }
    }

    private fun computePreview(preview: RngOverlayContent.Preview) {
        val randomizer = ClickRandomizer()
        val area = preview.area
        val to = preview.to
        val frame = if (to == null) clickFrame(preview.from.x, preview.from.y, area)
            else swipeFrame(preview.from.x, preview.from.y, to.x, to.y, area)

        randomizer.outline(area, frame).let { outline ->
            if (outline.isEmpty()) return@let
            previewOutline.moveTo(frame.centerX + outline.first().x, frame.centerY + outline.first().y)
            outline.drop(1).forEach { previewOutline.lineTo(frame.centerX + it.x, frame.centerY + it.y) }
            previewOutline.close()
        }

        if (to == null) {
            repeat(CLICK_SAMPLES) { previewStarts.add(randomizer.click(preview.from.x, preview.from.y, area)) }
        } else {
            repeat(SWIPE_SAMPLES) {
                val (start, end) = randomizer.swipe(preview.from.x, preview.from.y, to.x, to.y, area)
                previewStarts.add(start)
                previewEnds.add(end)
            }
        }
    }

    private fun RngOverlayContent.Draw.center(): PointF =
        to?.let { PointF((from.x + it.x) / 2, (from.y + it.y) / 2) } ?: from

    /** @return at most [MAX_POLYGON_POINTS] points evenly taken from [points]. */
    private fun simplify(points: List<PointF>): List<PointF> {
        if (points.size <= MAX_POLYGON_POINTS) return points
        val step = points.size.toFloat() / MAX_POLYGON_POINTS
        return (0 until MAX_POLYGON_POINTS).map { points[(it * step).toInt()] }
    }
}

private const val AREA_ALPHA = 60
private const val MIN_STEP = 6f
private const val DOT_RADIUS = 1.5f
private const val MARKER_RADIUS = 10f
private const val ARROW_HEAD = 14f
private const val ARROW_ANGLE = 0.5
private const val CLICK_SAMPLES = 300
private const val SWIPE_SAMPLES = 150
private const val MAX_POLYGON_POINTS = 64
