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
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope

import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.databinding.DialogLibraryPreviewBinding
import com.buzbuz.smartautoclicker.databinding.ItemPreviewConditionBinding
import com.buzbuz.smartautoclicker.databinding.ItemPreviewEventBinding
import com.buzbuz.smartautoclicker.databinding.ViewLibraryTitleBinding
import com.buzbuz.smartautoclicker.domain.AND
import com.buzbuz.smartautoclicker.domain.Action
import com.buzbuz.smartautoclicker.domain.BackupPreview
import com.buzbuz.smartautoclicker.domain.Condition
import com.buzbuz.smartautoclicker.domain.EVENT_LEVEL_MIN
import com.buzbuz.smartautoclicker.domain.EXACT
import com.buzbuz.smartautoclicker.domain.IN_AREA
import com.buzbuz.smartautoclicker.domain.Repository
import com.buzbuz.smartautoclicker.domain.inCheckOrder
import com.buzbuz.smartautoclicker.domain.levelArrows

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.io.File
import java.net.URL
import java.nio.ByteBuffer
import java.util.UUID

/**
 * Shows what a library config does before it is downloaded: its events with their condition images and actions, each
 * with a map of the screen opened by its arrow, showing where it searches, clicks and swipes. The numbers and colors of
 * the map are the ones of the conditions and actions written below it. ADB actions are shown in red. Nothing is
 * imported, and the files read for the preview are deleted when it closes.
 */
class LibraryPreviewDialogFragment : DialogFragment() {

    private lateinit var binding: DialogLibraryPreviewBinding
    /** The folder holding the files of this preview, deleted with it. */
    private lateinit var folder: File

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        folder = File(previewRoot(context), UUID.randomUUID().toString())
        binding = DialogLibraryPreviewBinding.inflate(layoutInflater)
        val title = ViewLibraryTitleBinding.inflate(layoutInflater).apply {
            this.title.text = getString(R.string.dialog_preview_title, requireArguments().getString(ARG_NAME))
            btnFilter.visibility = View.GONE
        }
        load(requireArguments().getString(ARG_URL)!!)

        return AlertDialog.Builder(context)
            .setCustomTitle(title.root)
            .setView(binding.root)
            .setNegativeButton(R.string.dialog_library_close, null)
            .create()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::folder.isInitialized) folder.deleteRecursively()
    }

    private fun load(url: String) {
        lifecycleScope.launch {
            try {
                val zip = File(folder, PREVIEW_ZIP)
                withContext(Dispatchers.IO) {
                    folder.mkdirs()
                    URL(url).download(zip)
                }
                val contents = Repository.getRepository(requireContext())
                    .previewScenarioBackup(zip, File(folder, PREVIEW_IMAGES))
                if (contents.isEmpty()) throw IllegalStateException(getString(R.string.dialog_preview_empty))
                show(contents)
            } catch (ex: Exception) {
                binding.loading.visibility = View.GONE
                binding.message.visibility = View.VISIBLE
                binding.message.text = getString(R.string.dialog_preview_error, ex.message ?: ex.javaClass.simpleName)
            }
        }
    }

    private suspend fun show(contents: List<BackupPreview>) {
        val screen = contents.first().screen.let { Point(minOf(it.x, it.y), maxOf(it.x, it.y)) }
        var number = 0
        var hasAdb = false

        contents.forEach { content ->
            content.events.inCheckOrder().forEach { event ->
                number++
                val marks = mutableListOf<ScreenMapView.Mark>()
                val item = ItemPreviewEventBinding.inflate(layoutInflater, binding.events, true)
                item.name.text = getString(R.string.dialog_preview_event, number, event.name)
                item.level.visibility = if (event.level > EVENT_LEVEL_MIN) View.VISIBLE else View.GONE
                item.level.text = levelArrows(event.level)
                item.details.text = listOfNotNull(
                    getString(if (event.conditionOperator == AND) R.string.dialog_preview_operator_and
                        else R.string.dialog_preview_operator_or),
                    event.stopAfter?.let { getString(R.string.dialog_preview_stop_after, it) },
                ).joinToString(" · ")

                event.conditions.orEmpty().forEachIndexed { index, condition ->
                    marks.addCondition(index + 1, condition)
                    val row = ItemPreviewConditionBinding.inflate(layoutInflater, item.conditions, true)
                    row.text.text = numbered(index + 1, R.color.primary, describe(condition))
                    image(File(folder, "$PREVIEW_IMAGES/${content.id}/${condition.path}"), condition)
                        ?.let(row.image::setImageBitmap)
                        ?: row.image.setImageResource(R.drawable.ic_cancel)
                }

                event.actions.orEmpty().forEachIndexed { index, action ->
                    marks.addAction(index + 1, action)
                    if (action is Action.Adb) hasAdb = true
                    item.actions.addView(actionView(requireContext(), index + 1, action))
                }

                item.map.show(screen, marks)
                item.showMap.text = getString(R.string.dialog_preview_show_map, ARROW_CLOSED)
                item.showMap.setOnClickListener {
                    val open = item.map.visibility != View.VISIBLE
                    item.map.visibility = if (open) View.VISIBLE else View.GONE
                    item.showMap.text = getString(
                        if (open) R.string.dialog_preview_hide_map else R.string.dialog_preview_show_map,
                        if (open) ARROW_OPEN else ARROW_CLOSED,
                    )
                }
            }
        }

        binding.screen.text = getString(R.string.dialog_preview_screen, screen.x, screen.y, number)
        binding.adbWarning.visibility = if (hasAdb) View.VISIBLE else View.GONE
        binding.loading.visibility = View.GONE
        binding.content.visibility = View.VISIBLE
    }

    private fun describe(condition: Condition): String {
        val area = condition.detectionArea
        val where = when {
            condition.detectionType == EXACT -> getString(R.string.dialog_preview_where_exact)
            condition.detectionType == IN_AREA && area != null ->
                getString(R.string.dialog_preview_where_area, area.left, area.top, area.right, area.bottom)
            else -> getString(R.string.dialog_preview_where_screen)
        }
        return getString(
            if (condition.shouldBeDetected) R.string.dialog_preview_condition_present
            else R.string.dialog_preview_condition_absent,
            condition.name, where, condition.threshold,
        )
    }

    /** @return the [text] after its [number], written bold in the [color] it has on the map. */
    private fun numbered(number: Int, color: Int, text: String): CharSequence = SpannableStringBuilder().apply {
        append(number.toString())
        setSpan(ForegroundColorSpan(ContextCompat.getColor(requireContext(), color)), 0, length, SPAN)
        setSpan(StyleSpan(Typeface.BOLD), 0, length, SPAN)
        append("  ").append(text)
    }

    private fun actionView(context: Context, number: Int, action: Action): TextView =
        TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_size_preview_small))
            val description = when (action) {
                is Action.Click ->
                    if (action.clickOnCondition) getString(R.string.dialog_preview_click_condition, action.pressDuration ?: 0L)
                    else getString(R.string.dialog_preview_click, action.x ?: 0, action.y ?: 0, action.pressDuration ?: 0L)
                is Action.Swipe -> getString(
                    R.string.dialog_preview_swipe,
                    action.fromX ?: 0, action.fromY ?: 0, action.toX ?: 0, action.toY ?: 0, action.swipeDuration ?: 0L,
                )
                is Action.Pause -> getString(R.string.dialog_preview_pause, action.pauseDuration ?: 0L)
                is Action.Intent -> getString(R.string.dialog_preview_intent, action.intentAction.orEmpty())
                is Action.Adb -> getString(
                    R.string.dialog_preview_adb,
                    action.host?.takeIf { it.isNotBlank() }?.let { "$it:${action.port ?: ""}" }
                        ?: getString(R.string.dialog_preview_adb_bridge),
                    action.command.orEmpty(),
                )
            }
            val color = when (action) {
                is Action.Click -> R.color.level
                is Action.Swipe -> R.color.accent
                is Action.Adb -> R.color.previewAdb
                else -> R.color.textHintDark
            }
            text = numbered(number, color, description)
            if (action is Action.Adb) {
                setTextColor(ContextCompat.getColor(context, R.color.previewAdb))
                setTypeface(typeface, Typeface.BOLD)
            }
        }

    companion object {
        const val FRAGMENT_TAG_LIBRARY_PREVIEW = "LibraryPreview"

        fun newInstance(config: LibraryConfig) = LibraryPreviewDialogFragment().apply {
            arguments = bundleOf(ARG_URL to config.url, ARG_NAME to config.name)
        }

        /** Delete what previews left behind, for one closed with the app. */
        fun clearPreviews(context: Context) {
            previewRoot(context).deleteRecursively()
        }

        private fun previewRoot(context: Context) = File(context.cacheDir, PREVIEW_FOLDER)
    }
}

private fun MutableList<ScreenMapView.Mark>.addCondition(number: Int, condition: Condition) {
    add(ScreenMapView.Mark.Condition(number, Rect(condition.area)))
    val area = condition.detectionArea
    if (condition.detectionType == IN_AREA && area != null) add(ScreenMapView.Mark.SearchArea(number, Rect(area)))
}

private fun MutableList<ScreenMapView.Mark>.addAction(number: Int, action: Action) {
    when (action) {
        is Action.Click -> {
            val x = action.x
            val y = action.y
            if (!action.clickOnCondition && x != null && y != null) add(ScreenMapView.Mark.Click(number, Point(x, y)))
        }
        is Action.Swipe -> {
            val fromX = action.fromX
            val fromY = action.fromY
            val toX = action.toX
            val toY = action.toY
            if (fromX != null && fromY != null && toX != null && toY != null) {
                add(ScreenMapView.Mark.Swipe(number, Point(fromX, fromY), Point(toX, toY)))
            }
        }
        else -> Unit
    }
}

/** @return the condition image stored raw in the backup, or null when it is missing or doesn't match its area. */
private suspend fun image(file: File, condition: Condition): Bitmap? = withContext(Dispatchers.IO) {
    val width = condition.area.width()
    val height = condition.area.height()
    if (!file.exists() || width <= 0 || height <= 0) return@withContext null
    val bytes = file.readBytes()
    if (bytes.size < width * height * 4) return@withContext null
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        copyPixelsFromBuffer(ByteBuffer.wrap(bytes, 0, width * height * 4))
    }
}

private const val SPAN = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
private const val ARROW_OPEN = "\u25BE"
private const val ARROW_CLOSED = "\u25B8"
private const val ARG_URL = "url"
private const val ARG_NAME = "name"
private const val PREVIEW_FOLDER = "library_preview"
private const val PREVIEW_ZIP = "config.zip"
private const val PREVIEW_IMAGES = "images"
