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
import android.text.Editable
import android.view.View

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.databinding.IncludeActionLatencyBinding
import com.buzbuz.smartautoclicker.databinding.IncludeLatencyRangeBinding
import com.buzbuz.smartautoclicker.domain.ActionLatency
import com.buzbuz.smartautoclicker.domain.LatencyRange
import com.buzbuz.smartautoclicker.engine.latencySettings
import com.buzbuz.smartautoclicker.overlays.utils.OnAfterTextChangedListener

/**
 * Fill the fields of a latency range and listen to their changes.
 *
 * @param range the range shown in the fields.
 * @param onChanged called with the range after each change made by the user.
 */
fun IncludeLatencyRangeBinding.bindLatencyRange(range: LatencyRange, onChanged: (LatencyRange) -> Unit = {}) {
    var current = range
    editLatencyMin.setText(range.min.toString())
    editLatencyMax.setText(range.max.toString())
    editLatencyMin.addTextChangedListener(object : OnAfterTextChangedListener() {
        override fun afterTextChanged(s: Editable?) {
            val value = s?.toString()?.toIntOrNull() ?: return
            current = current.copy(min = value)
            onChanged(current)
        }
    })
    editLatencyMax.addTextChangedListener(object : OnAfterTextChangedListener() {
        override fun afterTextChanged(s: Editable?) {
            val value = s?.toString()?.toIntOrNull() ?: return
            current = current.copy(max = value)
            onChanged(current)
        }
    })
}

/** @return the range written in the fields, [fallback] values for the empty ones. */
fun IncludeLatencyRangeBinding.readLatencyRange(fallback: LatencyRange = LatencyRange()): LatencyRange = LatencyRange(
    min = editLatencyMin.text.toString().toIntOrNull() ?: fallback.min,
    max = editLatencyMax.text.toString().toIntOrNull() ?: fallback.max,
)

/**
 * Binds the latency card of a click or a swipe. The card stays hidden while the latency is off in the settings.
 *
 * @param context the Android Context.
 * @param initial the latency of the action when the dialog opens.
 * @param onLatencyChanged called with the new latency of the action.
 */
fun IncludeActionLatencyBinding.setupActionLatency(
    context: Context,
    initial: ActionLatency,
    onLatencyChanged: (ActionLatency) -> Unit,
) {
    val settings = context.latencySettings()
    if (!settings.enabled) {
        cardActionLatency.visibility = View.GONE
        return
    }
    cardActionLatency.visibility = View.VISIBLE

    var range = (initial as? ActionLatency.Custom)?.range ?: settings.range
    var isCustom = initial is ActionLatency.Custom
    actionLatencyRange.bindLatencyRange(range) { newRange ->
        range = newRange
        if (isCustom) onLatencyChanged(ActionLatency.Custom(range))
    }

    fun refresh() {
        actionLatencyRange.root.visibility = if (isCustom) View.VISIBLE else View.GONE
    }

    groupActionLatencyMode.check(
        when (initial) {
            ActionLatency.Global -> R.id.radio_action_latency_global
            ActionLatency.Off -> R.id.radio_action_latency_off
            is ActionLatency.Custom -> R.id.radio_action_latency_custom
        }
    )
    groupActionLatencyMode.setOnCheckedChangeListener { _, checkedId ->
        isCustom = checkedId == R.id.radio_action_latency_custom
        onLatencyChanged(
            when (checkedId) {
                R.id.radio_action_latency_off -> ActionLatency.Off
                R.id.radio_action_latency_custom -> ActionLatency.Custom(range)
                else -> ActionLatency.Global
            }
        )
        refresh()
    }
    refresh()
}
