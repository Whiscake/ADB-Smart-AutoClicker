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
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.baseui.menu.OverlayMenuController

/**
 * Shows an [RngOverlayContent] over the whole screen, with the confirm and cancel menu.
 *
 * @param context the Android Context for the overlay menu shown by this controller.
 * @param content what to show.
 * @param onAreaDrawn called with the drawn area when the user confirms a [RngOverlayContent.Draw].
 */
class RngOverlayMenu(
    context: Context,
    private val content: RngOverlayContent,
    private val onAreaDrawn: (List<Int>) -> Unit = {},
) : OverlayMenuController(context) {

    private val overlayView = RngOverlayView(context, content) { isDrawn ->
        setMenuItemViewEnabled(R.id.btn_confirm, isDrawn, true)
    }

    override fun onCreateMenu(layoutInflater: LayoutInflater): ViewGroup =
        layoutInflater.inflate(R.layout.overlay_validation_menu, null) as ViewGroup

    override fun onCreateOverlayView(): RngOverlayView = overlayView

    override fun onStart() {
        super.onStart()
        val isDraw = content is RngOverlayContent.Draw
        setMenuItemViewEnabled(R.id.btn_confirm, !isDraw, true)
        val toast = when (content) {
            is RngOverlayContent.Draw -> R.string.toast_rng_draw
            is RngOverlayContent.Preview -> R.string.toast_rng_preview
            is RngOverlayContent.Positions -> R.string.toast_event_positions
        }
        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
    }

    override fun onMenuItemClicked(viewId: Int) {
        when (viewId) {
            R.id.btn_confirm -> {
                overlayView.drawnPolygon()?.let(onAreaDrawn)
                dismiss()
            }
            R.id.btn_cancel -> dismiss()
        }
    }
}
