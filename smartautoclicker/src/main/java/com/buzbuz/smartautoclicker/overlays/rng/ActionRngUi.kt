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

import android.content.Context
import android.graphics.PointF
import android.view.View

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.baseui.OverlayController
import com.buzbuz.smartautoclicker.databinding.IncludeActionRngBinding
import com.buzbuz.smartautoclicker.domain.ActionRng
import com.buzbuz.smartautoclicker.domain.RngShape
import com.buzbuz.smartautoclicker.engine.rngSettings
import com.buzbuz.smartautoclicker.overlays.utils.DialogChoice
import com.buzbuz.smartautoclicker.overlays.utils.MultiChoiceDialog

/**
 * Binds the position randomization card of a click or a swipe. The card stays hidden while the Clicker RNG is off.
 *
 * @param context the Android Context for the dialogs.
 * @param isSwipe true for a swipe, false for a click.
 * @param initial the randomization of the action when the dialog opens.
 * @param positions the click, or the two points of the swipe; null while the action has no position on the screen.
 * @param onRngChanged called with the new randomization of the action.
 * @param showSubOverlay shows a dialog or a menu over the action dialog.
 */
fun IncludeActionRngBinding.setupActionRng(
    context: Context,
    isSwipe: Boolean,
    initial: ActionRng,
    positions: () -> Pair<PointF, PointF?>?,
    onRngChanged: (ActionRng) -> Unit,
    showSubOverlay: (OverlayController, Boolean) -> Unit,
) {
    val settings = context.rngSettings()
    if (!settings.enabled) {
        cardActionRng.visibility = View.GONE
        return
    }
    cardActionRng.visibility = View.VISIBLE

    var rng = initial
    val editor = RngAreaEditor(
        binding = actionRngArea,
        isSwipe = isSwipe,
        shapes = RngShape.values().toList(),
        chooseShape = { _, onChosen ->
            showSubOverlay(
                MultiChoiceDialog(
                    context = context,
                    dialogTitle = R.string.rng_shape_title,
                    choices = RngShape.values().map { RngShapeChoice(it) },
                    onChoiceSelected = { onChosen(it.shape) },
                ),
                false,
            )
        },
        drawArea = { onDrawn ->
            positions()?.let { (from, to) ->
                showSubOverlay(RngOverlayMenu(context, RngOverlayContent.Draw(from, to), onDrawn), true)
            }
        },
        onChanged = { area ->
            rng = ActionRng.Custom(area)
            onRngChanged(rng)
        },
    )
    editor.show((initial as? ActionRng.Custom)?.area ?: settings.area)

    fun refresh() {
        actionRngArea.root.visibility = if (rng is ActionRng.Custom) View.VISIBLE else View.GONE
        btnActionRngShow.visibility = if (rng == ActionRng.Off) View.GONE else View.VISIBLE
    }

    groupActionRngMode.check(
        when (initial) {
            ActionRng.Global -> R.id.radio_action_rng_global
            ActionRng.Off -> R.id.radio_action_rng_off
            is ActionRng.Custom -> R.id.radio_action_rng_custom
        }
    )
    groupActionRngMode.setOnCheckedChangeListener { _, checkedId ->
        rng = when (checkedId) {
            R.id.radio_action_rng_off -> ActionRng.Off
            R.id.radio_action_rng_custom -> ActionRng.Custom(editor.area)
            else -> ActionRng.Global
        }
        onRngChanged(rng)
        refresh()
    }
    refresh()

    btnActionRngShow.setOnClickListener {
        val (from, to) = positions() ?: return@setOnClickListener
        val area = (rng as? ActionRng.Custom)?.area ?: settings.area
        showSubOverlay(RngOverlayMenu(context, RngOverlayContent.Preview(from, to, area)), true)
    }
}

/** A shape in the shape choice dialog. */
private class RngShapeChoice(val shape: RngShape) : DialogChoice(shape.title(), null)
