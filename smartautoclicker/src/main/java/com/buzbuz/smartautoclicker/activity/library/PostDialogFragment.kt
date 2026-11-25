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
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.GridLayout
import android.widget.RadioButton
import android.widget.Toast

import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.baseui.ScreenMetrics
import com.buzbuz.smartautoclicker.baseui.dialog.setCustomTitle
import com.buzbuz.smartautoclicker.databinding.DialogPostBinding
import com.buzbuz.smartautoclicker.domain.Backup
import com.buzbuz.smartautoclicker.domain.Repository
import com.buzbuz.smartautoclicker.domain.Scenario

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.json.JSONObject

import java.io.File
import java.net.URL
import java.net.URLDecoder

/**
 * Posts a config to the library, for a creator with a valid code in the settings. Posting again with the same name
 * updates the config, and the description and tags it already has in the library are filled in.
 */
class PostDialogFragment : DialogFragment() {

    private lateinit var binding: DialogPostBinding
    private lateinit var creator: Creator
    /** The configs of the library, by file name, to fill in an update. Empty until the index is read. */
    private var published: Map<String, JSONObject> = emptyMap()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        creator = context.activeCreator() ?: return AlertDialog.Builder(context)
            .setMessage(R.string.dialog_post_no_code)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        val arguments = requireArguments()
        binding = DialogPostBinding.inflate(layoutInflater)
        binding.author.text = getString(R.string.dialog_post_author, creator.name)
        binding.editAuthor.setText(creator.name)
        val preset = screen().takeIf { it in SCREENS } ?: SCREENS[DEFAULT_SCREEN]
        SCREENS.forEach { screen ->
            binding.groupScreen.addView(RadioButton(context).apply {
                id = View.generateViewId()
                text = screen.replace("x", " x ")
                tag = screen
                isChecked = screen == preset
            })
        }
        LibraryTags.names.forEach { tag ->
            binding.tags.addView(CheckBox(context).apply {
                text = LibraryTags.format(listOf(tag))
                this.tag = tag
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
            })
        }
        binding.editName.doAfterTextChanged { onNameChanged(fillIn = false) }
        binding.editName.setText(arguments.getString(ARG_NAME))
        readLibrary()

        val dialog = AlertDialog.Builder(context)
            .setCustomTitle(R.layout.view_dialog_title, R.string.dialog_post_title)
            .setView(binding.root)
            .setPositiveButton(R.string.dialog_post_send, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { send(dialog) }
        }
        return dialog
    }

    /** Show the file the name gives, and whether it updates a config already in the library. */
    private fun onNameChanged(fillIn: Boolean) {
        val file = "${postStem(binding.editName.text.toString())}.zip"
        val existing = published[file]
        binding.file.text = getString(
            when {
                existing == null -> R.string.dialog_post_file_new
                existing.postedBy().equals(creator.name, ignoreCase = true) -> R.string.dialog_post_file_update
                else -> R.string.dialog_post_file_taken
            },
            file,
        )
        if (!fillIn || existing == null || !existing.postedBy().equals(creator.name, ignoreCase = true)) return
        if (binding.editAuthor.text.toString().trim() == creator.name) {
            binding.editAuthor.setText(existing.optString("author").ifEmpty { creator.name })
        }
        if (binding.editDescription.text.isNullOrBlank()) binding.editDescription.setText(existing.optString("description"))
        val tags = existing.optJSONArray("tags")?.let { array -> (0 until array.length()).map { array.optString(it) } }.orEmpty()
        val other = mutableListOf<String>()
        tags.map(LibraryTags::canonical).forEach { tag ->
            val box = (0 until binding.tags.childCount).map { binding.tags.getChildAt(it) as CheckBox }.firstOrNull { it.tag == tag }
            if (box != null) box.isChecked = true else other.add(tag)
        }
        if (binding.editOtherTags.text.isNullOrBlank()) binding.editOtherTags.setText(other.joinToString(", "))
    }

    /** Read the library index, to know which names are taken and to fill in an update. */
    private fun readLibrary() {
        lifecycleScope.launch {
            published = runCatching {
                withContext(Dispatchers.IO) {
                    val configs = JSONObject(URL(freshLibraryUrl()).fetchText()).getJSONArray("configs")
                    (0 until configs.length()).map { configs.getJSONObject(it) }
                        .associateBy { URLDecoder.decode(it.optString("file").removePrefix("configs/"), "UTF-8") }
                }
            }.getOrDefault(emptyMap())
            onNameChanged(fillIn = true)
        }
    }

    private fun send(dialog: AlertDialog) {
        val name = binding.editName.text.toString().trim()
        if (name.isEmpty()) {
            binding.editName.error = getString(R.string.dialog_post_name_missing)
            return
        }
        val stem = postStem(name)
        val existing = published["$stem.zip"]
        if (existing != null && !existing.postedBy().equals(creator.name, ignoreCase = true)) {
            binding.editName.error = getString(R.string.dialog_post_file_taken, "$stem.zip")
            return
        }
        val author = binding.editAuthor.text.toString().trim().ifEmpty { creator.name }
        val screen = binding.groupScreen.findViewById<RadioButton>(binding.groupScreen.checkedRadioButtonId)?.tag as String?
            ?: SCREENS[DEFAULT_SCREEN]
        val tags = ((0 until binding.tags.childCount).map { binding.tags.getChildAt(it) as CheckBox }
            .filter { it.isChecked }.map { it.tag as String } +
            binding.editOtherTags.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() })
            .map(LibraryTags::canonical).distinct()

        setSending(dialog, true)
        status(getString(R.string.dialog_post_sending), R.color.library)
        lifecycleScope.launch {
            val folder = File(requireContext().cacheDir, POST_FOLDER).apply { deleteRecursively(); mkdirs() }
            try {
                val zip = File(folder, "$stem.zip")
                val backup = Repository.getRepository(requireContext())
                    .createScenarioBackup(Uri.fromFile(zip), listOf(requireArguments().getLong(ARG_ID)), deviceScreen())
                    .first { it is Backup.Completed || it is Backup.Error }
                if (backup !is Backup.Completed || !zip.exists()) throw IllegalStateException(getString(R.string.dialog_post_zip_error))

                creator.send(LibraryPost(stem, zip, name, author, binding.editDescription.text.toString().trim(), tags, screen))
                Toast.makeText(requireContext(), getString(R.string.dialog_post_sent, name), Toast.LENGTH_LONG).show()
                dismiss()
            } catch (ex: Exception) {
                status(getString(R.string.dialog_post_error, ex.message ?: ex.javaClass.simpleName), R.color.badge)
                setSending(dialog, false)
            } finally {
                folder.deleteRecursively()
            }
        }
    }

    private fun setSending(dialog: AlertDialog, sending: Boolean) {
        isCancelable = !sending
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = !sending
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = !sending
    }

    private fun status(text: String, color: Int) {
        binding.status.visibility = View.VISIBLE
        binding.status.text = text
        binding.status.setTextColor(ContextCompat.getColor(requireContext(), color))
    }

    /** @return the resolution of the config, like 900x1600: the one set on it, or this device screen. */
    private fun screen(): String {
        val arguments = requireArguments()
        val width = arguments.getInt(ARG_WIDTH).takeIf { it > 0 } ?: deviceScreen().x
        val height = arguments.getInt(ARG_HEIGHT).takeIf { it > 0 } ?: deviceScreen().y
        return "${minOf(width, height)}x${maxOf(width, height)}"
    }

    private fun deviceScreen() = ScreenMetrics(requireContext()).screenSize

    companion object {
        const val FRAGMENT_TAG_POST_DIALOG = "PostDialog"

        fun newInstance(scenario: Scenario) = PostDialogFragment().apply {
            arguments = bundleOf(
                ARG_ID to scenario.id,
                ARG_NAME to scenario.name,
                ARG_WIDTH to scenario.screenWidth,
                ARG_HEIGHT to scenario.screenHeight,
            )
        }
    }
}

private const val ARG_ID = "id"
private const val ARG_NAME = "name"
private const val ARG_WIDTH = "width"
private const val ARG_HEIGHT = "height"
private const val POST_FOLDER = "post"
/** The resolutions a config can be posted for, the ones of the emulators. */
private val SCREENS = listOf("1080x1920", "900x1600", "720x1280", "540x960")
private const val DEFAULT_SCREEN = 1
