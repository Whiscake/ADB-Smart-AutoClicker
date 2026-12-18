/*
 * Copyright (C) 2020 Nain57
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
package com.buzbuz.smartautoclicker.baseui.menu.overlayviews

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View

import androidx.annotation.IntDef
import androidx.core.content.res.use

import com.buzbuz.smartautoclicker.ui.R

/**
 * Overlay view used as [com.buzbuz.smartautoclicker.baseui.dialog.OverlayMenuController.screenOverlayView] showing
 * the positions selected by the user.
 */
class ClickSelectorView(context: Context) : View(context) {

    /** Position of the first point selected. */
    var position1: PointF? = null
        private set
    /** Position of the second point selected. */
    var position2: PointF? = null
        private set
    /** Current selection step. */
    @SelectionIndex
    var selectionStep: Int = FIRST
        private set
    /** Listener upon touch events */
    var onTouchListener: (() -> Unit)? = null

    /** Paint drawing the outer circle of the [position1]. */
    private val outerFromPaint = Paint()
    /** Paint drawing the inner circle of the [position1]. */
    private val innerFromPaint = Paint()
    /** Paint drawing the outer circle of the [position2]. */
    private val outerToPaint = Paint()
    /** Paint drawing the inner circle of the [position2]. */
    private val innerToPaint = Paint()
    /** Paint for the background of the circles. */
    private val backgroundPaint = Paint()
    /** Paint drawing the outer circles of the [shadows]. */
    private val outerShadowPaint = Paint()
    /** Paint drawing the inner circles of the [shadows]. */
    private val innerShadowPaint = Paint()
    /** Paint drawing the line between the two points of a swipe, current and new. */
    private val shadowLinePaint = Paint()
    private val newLinePaint = Paint()

    /** Positions the action had before this selection, drawn under the new ones. Empty for a new action. */
    private var shadows: List<PointF> = emptyList()

    /** The circle radius. */
    private var outerRadius: Float = 0f
    /** The inner small circle radius. */
    private var innerCircleRadius: Float = 0F
    /** The radius of the transparent background between the inner and outer circle. */
    private var backgroundCircleRadius: Float = 0F

    init {
        context.obtainStyledAttributes(R.style.OverlaySelectorView_Click, R.styleable.ClickSelectorView).use { ta ->
            val thickness = ta.getDimensionPixelSize(R.styleable.ClickSelectorView_thickness, 4).toFloat()
            outerRadius = ta.getDimensionPixelSize(R.styleable.ClickSelectorView_radius, 30).toFloat()
            innerCircleRadius = ta.getDimensionPixelSize(R.styleable.ClickSelectorView_innerRadius, 4)
                .toFloat()
            val backgroundCircleStroke = outerRadius - (thickness / 2 + innerCircleRadius)
            backgroundCircleRadius = outerRadius - thickness / 2 - backgroundCircleStroke / 2

            outerFromPaint.apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                color = ta.getColor(R.styleable.ClickSelectorView_colorOutlinePrimary, Color.RED)
                strokeWidth = thickness
            }

            innerFromPaint.apply {
                isAntiAlias = true
                style = Paint.Style.FILL
                color = ta.getColor(R.styleable.ClickSelectorView_colorInner, Color.WHITE)
            }

            outerToPaint.apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                color = ta.getColor(R.styleable.ClickSelectorView_colorOutlineSecondary, Color.GREEN)
                strokeWidth = thickness
            }

            innerToPaint.apply {
                isAntiAlias = true
                style = Paint.Style.FILL
                color = innerFromPaint.color
            }

            outerShadowPaint.apply {
                set(outerFromPaint)
                alpha = SHADOW_ALPHA
            }

            innerShadowPaint.apply {
                set(innerFromPaint)
                alpha = SHADOW_ALPHA
            }

            shadowLinePaint.apply {
                set(outerShadowPaint)
                strokeWidth = thickness / 2
            }

            newLinePaint.apply {
                set(outerToPaint)
                strokeWidth = thickness / 2
            }

            backgroundPaint.apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                color = ta.getColor(R.styleable.ClickSelectorView_colorBackground, Color.TRANSPARENT)
                strokeWidth = backgroundCircleStroke
            }
        }
    }

    /**
     * Show the positions the action has before this selection: they stay on screen in the first color, half
     * transparent, while every new position is drawn in the second color.
     *
     * @param points the current positions, one for a click, two for a swipe.
     */
    fun setShadow(points: List<PointF>) {
        shadows = points
        invalidate()
    }

    /**
     * Change the selection step.
     * In [FIRST], only [position1] is displayed. In [SECOND], only [position2] can be moved, but both are displayed.
     *
     * @param step the user selection step. Must be one of [SelectionIndex]
     */
    fun toSelectionStep(@SelectionIndex step: Int) {
        selectionStep = step
        if (selectionStep == FIRST) {
            position2 = null
        }

        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)

        position1?.apply {
            x = x.coerceIn(outerRadius, w.toFloat() - outerRadius)
            y = y.coerceIn(outerRadius, h.toFloat() - outerRadius)
        }
        position2?.apply {
            x = x.coerceIn(outerRadius, w.toFloat() - outerRadius)
            y = y.coerceIn(outerRadius, h.toFloat() - outerRadius)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // You can't click on this view
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        event ?: return false

        if (event.action != MotionEvent.ACTION_DOWN || event.action != MotionEvent.ACTION_MOVE) {
            super.onTouchEvent(event)
        }

        onTouchListener?.invoke()
        when (selectionStep) {
            FIRST -> position1 = PointF(event.x, event.y)
            SECOND -> position2 = PointF(event.x, event.y)
        }

        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (shadows.size == 2) canvas.drawLine(shadows[0].x, shadows[0].y, shadows[1].x, shadows[1].y, shadowLinePaint)
        shadows.forEach { drawSelectorCircle(canvas, it, outerShadowPaint, innerShadowPaint) }

        val isMove = shadows.isNotEmpty()
        val p1 = position1
        val p2 = position2
        if (isMove && p1 != null && p2 != null) canvas.drawLine(p1.x, p1.y, p2.x, p2.y, newLinePaint)
        p1?.let { drawSelectorCircle(canvas, it, if (isMove) outerToPaint else outerFromPaint, innerFromPaint) }
        p2?.let { drawSelectorCircle(canvas, it, outerToPaint, innerToPaint) }
    }

    /**
     * Draw the selector circle at the specified position.
     *
     * @param canvas the canvas to draw the circles on.
     * @param position the position of the circle selector.
     * @param outerPaint the paint used to draw the big circle.
     * @param innerPaint the paint used to draw the small inner circle.
     */
    private fun drawSelectorCircle(canvas: Canvas, position: PointF, outerPaint: Paint, innerPaint: Paint) {
        canvas.drawCircle(position.x, position.y, outerRadius, outerPaint)
        canvas.drawCircle(position.x, position.y, innerCircleRadius, innerPaint)
        canvas.drawCircle(position.x, position.y, backgroundCircleRadius, backgroundPaint)
    }
}

/** Defines the different points captured by a [ClickSelectorView]. */
@IntDef(FIRST, SECOND)
@Retention(AnnotationRetention.SOURCE)
annotation class SelectionIndex
/** The user is selecting the first click. */
const val FIRST = 1
/** The user is selecting the second click. */
const val SECOND = 2
/** Opacity of the positions an action had before the selection. */
private const val SHADOW_ALPHA = 130