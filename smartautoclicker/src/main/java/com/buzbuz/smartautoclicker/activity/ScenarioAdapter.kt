/*
 * Copyright (C) 2022 Nain57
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
package com.buzbuz.smartautoclicker.activity

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup

import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.domain.Scenario
import com.buzbuz.smartautoclicker.databinding.ItemScenarioBinding

/**
 * Adapter for the display of the click scenarios created by the user into a RecyclerView.
 *
 * @param startScenarioListener listener upon the click on a scenario, outside of the export and delete selection.
 * @param editClickListener listener upon the rename button of a scenario.
 * @param exportClickListener listener upon the export button of a scenario.
 * @param postClickListener listener upon the post button of a scenario, shown to creators only.
 */
class ScenarioAdapter(
    private val startScenarioListener: ((Scenario) -> Unit),
    private val editClickListener: ((Scenario) -> Unit),
    private val exportClickListener: ((Scenario) -> Unit),
    private val postClickListener: ((Scenario) -> Unit),
) : ListAdapter<ScenarioItem, ScenarioViewHolder>(ScenarioDiffUtilCallback) {

    /** True when a creator code is set in the settings: the configs can be posted to the library. */
    var canPost: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            notifyItemRangeChanged(0, itemCount)
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ScenarioViewHolder =
        ScenarioViewHolder(
            ItemScenarioBinding.inflate(LayoutInflater.from(parent.context), parent, false),
            startScenarioListener,
            editClickListener,
            exportClickListener,
            postClickListener,
        )

    override fun onBindViewHolder(holder: ScenarioViewHolder, position: Int) {
        holder.onBind(getItem(position), canPost)
    }
}

/** DiffUtil Callback comparing two ScenarioItem when updating the [ScenarioAdapter] list. */
object ScenarioDiffUtilCallback: DiffUtil.ItemCallback<ScenarioItem>() {
    override fun areItemsTheSame(oldItem: ScenarioItem, newItem: ScenarioItem): Boolean =
        oldItem.scenario.id == newItem.scenario.id

    override fun areContentsTheSame(oldItem: ScenarioItem, newItem: ScenarioItem): Boolean = oldItem == newItem
}

/** ViewHolder for the [ScenarioAdapter]. */
class ScenarioViewHolder(
    private val viewBinding: ItemScenarioBinding,
    private val startScenarioListener: ((Scenario) -> Unit),
    private val editClickListener: ((Scenario) -> Unit),
    private val exportClickListener: ((Scenario) -> Unit),
    private val postClickListener: ((Scenario) -> Unit),
) : RecyclerView.ViewHolder(viewBinding.root) {

    fun onBind(scenarioItem: ScenarioItem, canPost: Boolean) = viewBinding.apply {
        name.text = scenarioItem.scenario.name
        val context = itemView.context
        val scenario = scenarioItem.scenario
        val events = context.resources.getQuantityString(
            R.plurals.scenario_sub_text, scenario.eventCount, scenario.eventCount,
        )
        details.text = if (scenario.screenWidth > 0 && scenario.screenHeight > 0) {
            val width = minOf(scenario.screenWidth, scenario.screenHeight)
            val height = maxOf(scenario.screenWidth, scenario.screenHeight)
            context.getString(R.string.scenario_sub_text_screen, events, "${width}x$height")
        } else {
            events
        }

        btnPost.visibility = if (canPost && !scenarioItem.exportMode) View.VISIBLE else View.GONE
        if (scenarioItem.exportMode) {
            btnRename.visibility = View.GONE
            btnExport.apply {
                visibility = View.VISIBLE
                isChecked = scenarioItem.checkedForExport
            }
        } else {
            btnRename.visibility = View.VISIBLE
            btnExport.visibility = View.GONE
        }

        root.setOnClickListener {
            if (scenarioItem.exportMode) exportClickListener(scenarioItem.scenario)
            else startScenarioListener(scenarioItem.scenario)
        }
        btnRename.setOnClickListener { editClickListener(scenarioItem.scenario) }
        btnExport.setOnClickListener { exportClickListener(scenarioItem.scenario) }
        btnPost.setOnClickListener { postClickListener(scenarioItem.scenario) }
    }
}
