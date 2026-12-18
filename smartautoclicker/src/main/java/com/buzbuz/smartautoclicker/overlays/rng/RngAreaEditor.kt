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

import android.text.Editable
import android.view.View
import android.widget.EditText

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.databinding.IncludeRngAreaBinding
import com.buzbuz.smartautoclicker.domain.RngArea
import com.buzbuz.smartautoclicker.domain.RngDistribution
import com.buzbuz.smartautoclicker.domain.RngShape
import com.buzbuz.smartautoclicker.overlays.utils.OnAfterTextChangedListener

/**
 * Binds the fields of an [IncludeRngAreaBinding] to an [RngArea], in the settings and in the action dialogs.
 *
 * @param binding the views of the area.
 * @param isSwipe true to show the swipe fields.
 * @param shapes the shapes offered to the user.
 * @param chooseShape shows the shape choice, then calls back with the chosen one.
 * @param drawArea lets the user draw the area by hand, then calls back with the polygon. Null if drawing isn't offered.
 * @param onChanged called with the area after each change made by the user.
 */
class RngAreaEditor(
    private val binding: IncludeRngAreaBinding,
    private val isSwipe: Boolean,
    private val shapes: List<RngShape>,
    private val chooseShape: (RngShape, (RngShape) -> Unit) -> Unit,
    private val drawArea: (((List<Int>) -> Unit) -> Unit)? = null,
    private val onChanged: (RngArea) -> Unit = {},
) {

    /** The area as edited by the user. */
    var area: RngArea = RngArea()
        private set

    /** True while the fields are filled from [show], to ignore their change events. */
    private var isFilling = false

    init {
        binding.textRngShape.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron, 0)
        binding.textRngShape.setOnClickListener {
            chooseShape(area.shape) { shape -> update(area.copy(shape = shape)) }
        }
        binding.btnRngDraw.setOnClickListener {
            drawArea?.invoke { polygon -> update(area.copy(shape = RngShape.DRAWN, polygon = polygon)) }
        }
        binding.groupRngDistribution.setOnCheckedChangeListener { _, checkedId ->
            if (isFilling) return@setOnCheckedChangeListener
            val isUniform = checkedId == R.id.radio_rng_uniform
            update(area.copy(distribution = if (isUniform) RngDistribution.UNIFORM else RngDistribution.CENTER))
        }
        binding.groupRngSwipePoints.setOnCheckedChangeListener { _, checkedId ->
            if (isFilling) return@setOnCheckedChangeListener
            update(area.copy(swipeOnEdge = checkedId == R.id.radio_rng_swipe_edge))
        }
        binding.editRngWidth.onNumber { value -> area.copy(width = value.coerceAtLeast(0)) }
        binding.editRngHeight.onNumber { value -> area.copy(height = value.coerceAtLeast(0)) }
        binding.editRngSwipeMargin.onNumber { value -> area.copy(swipeMargin = value.coerceAtLeast(0)) }
        binding.editRngSwipeMinLength.onNumber { value -> area.copy(swipeMinLength = value.coerceIn(0, 100)) }
        binding.editRngSwipeMaxAngle.onNumber { value -> area.copy(swipeMaxAngle = value.coerceIn(0, 180)) }
        binding.layoutRngSwipe.visibility = if (isSwipe) View.VISIBLE else View.GONE
    }

    /** Fill the fields with [newArea]. */
    fun show(newArea: RngArea) {
        isFilling = true
        area = newArea
        binding.editRngWidth.setText(newArea.width.toString())
        binding.editRngHeight.setText(newArea.height.toString())
        binding.editRngSwipeMargin.setText(newArea.swipeMargin.toString())
        binding.editRngSwipeMinLength.setText(newArea.swipeMinLength.toString())
        binding.editRngSwipeMaxAngle.setText(newArea.swipeMaxAngle.toString())
        binding.groupRngDistribution.check(
            if (newArea.distribution == RngDistribution.UNIFORM) R.id.radio_rng_uniform else R.id.radio_rng_center
        )
        binding.groupRngSwipePoints.check(
            if (newArea.swipeOnEdge) R.id.radio_rng_swipe_edge else R.id.radio_rng_swipe_inside
        )
        isFilling = false
        refresh()
    }

    private fun update(newArea: RngArea) {
        area = newArea
        refresh()
        onChanged(area)
    }

    /** Show the fields matching the current shape. */
    private fun refresh() {
        val context = binding.root.context
        val shape = area.shape
        binding.textRngShape.text = context.getString(R.string.rng_shape, context.getString(shape.title()))
        binding.layoutRngSize.visibility = if (shape == RngShape.DRAWN) View.GONE else View.VISIBLE
        binding.layoutRngHeight.visibility = if (shape == RngShape.RECTANGLE) View.VISIBLE else View.GONE
        binding.textRngWidth.setText(
            when (shape) {
                RngShape.CIRCLE -> R.string.rng_size_diameter
                RngShape.RECTANGLE -> R.string.rng_size_width
                else -> R.string.rng_size_side
            }
        )
        binding.layoutRngDrawn.visibility =
            if (drawArea != null && RngShape.DRAWN in shapes) View.VISIBLE else View.GONE
        binding.textRngDrawn.text =
            if (area.polygon.size >= 6) context.getString(R.string.rng_draw_done, area.polygon.size / 2)
            else context.getString(R.string.rng_draw_none)
    }

    private fun EditText.onNumber(apply: (Int) -> RngArea) {
        addTextChangedListener(object : OnAfterTextChangedListener() {
            override fun afterTextChanged(s: Editable?) {
                if (isFilling) return
                s?.toString()?.toIntOrNull()?.let { update(apply(it)) }
            }
        })
    }
}

/** @return the name of this shape. */
fun RngShape.title(): Int = when (this) {
    RngShape.CIRCLE -> R.string.rng_shape_circle
    RngShape.SQUARE -> R.string.rng_shape_square
    RngShape.RECTANGLE -> R.string.rng_shape_rectangle
    RngShape.TRIANGLE -> R.string.rng_shape_triangle
    RngShape.DRAWN -> R.string.rng_shape_drawn
}

/** The shapes offered in the settings: a drawn area only makes sense around one click. */
val GLOBAL_RNG_SHAPES = listOf(RngShape.CIRCLE, RngShape.SQUARE, RngShape.RECTANGLE, RngShape.TRIANGLE)
