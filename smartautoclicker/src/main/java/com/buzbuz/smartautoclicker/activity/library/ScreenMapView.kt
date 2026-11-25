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
package com.buzbuz.smartautoclicker.activity.library

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

import androidx.core.content.ContextCompat

import com.buzbuz.smartautoclicker.R

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * An event drawn on the screen of its config: its condition images in green and their search areas in blue dashes,
 * numbered like its conditions, and its clicks in orange and swipes in blue, numbered like its actions.
 */
class ScreenMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Something an event does on the screen, with the number of its condition or action. */
    sealed class Mark(val number: Int) {
        class Condition(number: Int, val area: Rect) : Mark(number)
        class SearchArea(number: Int, val area: Rect) : Mark(number)
        class Click(number: Int, val at: Point) : Mark(number)
        class Swipe(number: Int, val from: Point, val to: Point) : Mark(number)
    }

    private var screen = Point(0, 0)
    private var marks: List<Mark> = emptyList()

    private val density = resources.displayMetrics.density
    private val screenPaint = stroke(R.color.previewScreen, 2f).apply { style = Paint.Style.FILL }
    private val conditionPaint = stroke(R.color.primary, 2f)
    private val conditionLabel = fill(R.color.primary)
    private val areaPaint = stroke(R.color.library, 2f).apply { pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f) }
    private val clickLabel = fill(R.color.level)
    private val swipePaint = stroke(R.color.accent, 2f)
    private val swipeLabel = fill(R.color.accent)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.textTitle)
        textSize = 7 * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val frame = RectF()

    /** Show the [marks] of an event on a [screen] of this size, always upright as the game is. */
    fun show(screen: Point, marks: List<Mark>) {
        this.screen = Point(minOf(screen.x, screen.y), maxOf(screen.x, screen.y))
        this.marks = marks
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (screen.x <= 0 || screen.y <= 0) return

        val scale = minOf((width - paddingLeft - paddingRight) / screen.x.toFloat(), (height - paddingTop - paddingBottom) / screen.y.toFloat())
        val left = paddingLeft + (width - paddingLeft - paddingRight - screen.x * scale) / 2
        val top = paddingTop + (height - paddingTop - paddingBottom - screen.y * scale) / 2
        frame.set(left, top, left + screen.x * scale, top + screen.y * scale)
        canvas.drawRect(frame, screenPaint)

        fun x(value: Int) = left + value * scale
        fun y(value: Int) = top + value * scale

        marks.forEach { mark ->
            when (mark) {
                is Mark.SearchArea -> canvas.drawRect(x(mark.area.left), y(mark.area.top), x(mark.area.right), y(mark.area.bottom), areaPaint)
                is Mark.Condition -> {
                    canvas.drawRect(x(mark.area.left), y(mark.area.top), x(mark.area.right), y(mark.area.bottom), conditionPaint)
                    label(canvas, mark.number, x(mark.area.left), y(mark.area.top), conditionLabel)
                }
                is Mark.Swipe -> {
                    val fromX = x(mark.from.x)
                    val fromY = y(mark.from.y)
                    val toX = x(mark.to.x)
                    val toY = y(mark.to.y)
                    canvas.drawLine(fromX, fromY, toX, toY, swipePaint)
                    val angle = atan2(toY - fromY, toX - fromX)
                    val head = 8 * density
                    for (side in listOf(ARROW_ANGLE, -ARROW_ANGLE)) {
                        canvas.drawLine(toX, toY, toX - head * cos(angle + side), toY - head * sin(angle + side), swipePaint)
                    }
                    label(canvas, mark.number, fromX, fromY, swipeLabel)
                }
                is Mark.Click -> label(canvas, mark.number, x(mark.at.x), y(mark.at.y), clickLabel)
            }
        }
    }

    /** A dot with a number in it. */
    private fun label(canvas: Canvas, number: Int, cx: Float, cy: Float, fill: Paint) {
        canvas.drawCircle(cx, cy, textPaint.textSize * 0.85f, fill)
        canvas.drawText(number.toString(), cx, cy - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = ContextCompat.getColor(context, color)
        style = Paint.Style.FILL
    }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = ContextCompat.getColor(context, color)
        style = Paint.Style.STROKE
        strokeWidth = width * density
    }
}

private const val ARROW_ANGLE = 0.5f
