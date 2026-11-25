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

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.widget.Toast

import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.activity.ScenarioViewModel
import com.buzbuz.smartautoclicker.databinding.DialogCreatorBinding
import com.buzbuz.smartautoclicker.databinding.ItemCreatorPostBinding
import com.buzbuz.smartautoclicker.databinding.ViewLibraryTitleBinding

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.json.JSONObject

import java.net.URL

/**
 * The page of a creator: a shortcut to post one of the configs of this device, and the configs the creator has in the
 * library, each with a button to remove it.
 */
class CreatorDialogFragment : DialogFragment() {

    private val scenarioViewModel: ScenarioViewModel by activityViewModels()
    private lateinit var binding: DialogCreatorBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val creator = context.activeCreator() ?: return AlertDialog.Builder(context)
            .setMessage(R.string.dialog_post_no_code)
            .setPositiveButton(android.R.string.ok, null)
            .create()

        binding = DialogCreatorBinding.inflate(layoutInflater)
        val title = ViewLibraryTitleBinding.inflate(layoutInflater).apply {
            this.title.text = getString(R.string.dialog_creator_title, creator.name)
            btnFilter.visibility = View.GONE
        }
        binding.btnPost.setOnClickListener { choosePost() }
        load(creator)

        return AlertDialog.Builder(context)
            .setCustomTitle(title.root)
            .setView(binding.root)
            .setNegativeButton(R.string.dialog_library_close, null)
            .create()
    }

    /** Let the creator choose the config of this device to post. */
    private fun choosePost() {
        val scenarios = scenarioViewModel.scenarioList.value.map { it.scenario }
        if (scenarios.isEmpty()) {
            Toast.makeText(requireContext(), R.string.no_scenarios, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.dialog_creator_choose)
            .setItems(scenarios.map { it.name }.toTypedArray()) { _, index ->
                PostDialogFragment.newInstance(scenarios[index])
                    .show(parentFragmentManager, PostDialogFragment.FRAGMENT_TAG_POST_DIALOG)
                dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Read the library and list the configs of the [creator], marking the ones whose removal was already sent. */
    private fun load(creator: Creator) {
        lifecycleScope.launch {
            val posts = runCatching {
                withContext(Dispatchers.IO) {
                    val configs = JSONObject(URL(freshLibraryUrl()).fetchText()).getJSONArray("configs")
                    (0 until configs.length()).map { configs.getJSONObject(it) }
                        .filter { it.optString("author").equals(creator.name, ignoreCase = true) }
                        .sortedByDescending { it.optString("updated") }
                }
            }
            binding.loading.visibility = View.GONE
            posts.onFailure {
                binding.message.visibility = View.VISIBLE
                binding.message.text = getString(R.string.dialog_creator_error, it.message ?: it.javaClass.simpleName)
            }
            posts.onSuccess { list ->
                val context = requireContext()
                val listed = list.map { configStem(it.optString("file")) }.toSet()
                context.pendingRemovals().filterNot { it in listed }.forEach { context.setPendingRemoval(it, false) }
                binding.message.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                binding.message.setText(R.string.dialog_creator_no_posts)
                list.forEach { show(creator, it) }
            }
        }
    }

    private fun show(creator: Creator, config: JSONObject) {
        val stem = configStem(config.optString("file"))
        val name = config.optString("name").ifEmpty { stem }
        val item = ItemCreatorPostBinding.inflate(layoutInflater, binding.posts, true)
        item.name.text = name
        item.details.text = listOfNotNull(
            config.optString("screen").ifEmpty { null },
            config.optString("updated").ifEmpty { null }?.let(::displayDate),
        ).joinToString(" · ")
        item.btnRemove.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_creator_remove)
                .setMessage(getString(R.string.dialog_creator_remove_message, name))
                .setPositiveButton(R.string.dialog_creator_remove) { _, _ -> remove(creator, stem, item) }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        if (stem in requireContext().pendingRemovals()) setRemoving(item)
    }

    /**
     * Send the removal of a config. It is remembered at once, so it can't be sent twice while the library still lists
     * the config, and it goes on when this page is closed.
     */
    private fun remove(creator: Creator, stem: String, item: ItemCreatorPostBinding) {
        val context = requireContext().applicationContext
        context.setPendingRemoval(stem, true)
        setRemoving(item)
        requestScope.launch {
            try {
                creator.remove(stem)
            } catch (ex: Exception) {
                context.setPendingRemoval(stem, false)
                Toast.makeText(
                    context,
                    context.getString(R.string.dialog_post_error, ex.message ?: ex.javaClass.simpleName),
                    Toast.LENGTH_LONG,
                ).show()
                if (isAdded) {
                    item.btnRemove.isEnabled = true
                    item.btnRemove.alpha = 1f
                    item.details.setText(R.string.dialog_creator_remove_failed)
                }
            }
        }
    }

    private fun setRemoving(item: ItemCreatorPostBinding) {
        item.btnRemove.isEnabled = false
        item.btnRemove.alpha = DISABLED_ALPHA
        item.details.setText(R.string.dialog_creator_removing)
    }

    companion object {
        const val FRAGMENT_TAG_CREATOR_DIALOG = "CreatorDialog"
    }
}

private const val DISABLED_ALPHA = 0.4f

/** Runs the requests to the library past the page that sent them. */
private val requestScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
