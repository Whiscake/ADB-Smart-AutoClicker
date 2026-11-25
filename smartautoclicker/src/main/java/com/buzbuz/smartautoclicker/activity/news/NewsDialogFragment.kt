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
package com.buzbuz.smartautoclicker.activity.news

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextView
import android.widget.Toast

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment

import com.buzbuz.smartautoclicker.BuildConfig
import com.buzbuz.smartautoclicker.R
import com.buzbuz.smartautoclicker.databinding.DialogNewsBinding
import com.buzbuz.smartautoclicker.databinding.ViewLibraryTitleBinding

/**
 * What changed in this version of the clicker, and the newer published version when there is one. The older versions
 * are listed below, closed until tapped.
 */
class NewsDialogFragment : DialogFragment() {

    /** True when the list of the older versions is open. */
    private var showPrevious = false
    /** The older versions opened to show their changes. */
    private val openVersions = mutableSetOf<String>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val binding = DialogNewsBinding.inflate(layoutInflater)
        val title = ViewLibraryTitleBinding.inflate(layoutInflater).apply {
            this.title.text = getString(R.string.dialog_news_title, BuildConfig.VERSION_NAME)
            btnFilter.visibility = View.GONE
        }

        val versions = requireContext().readNews()
        binding.changes.movementMethod = LinkMovementMethod.getInstance()
        binding.changes.showChanges(versions)
        RemoteStatus.release.value?.let { release ->
            binding.update.visibility = View.VISIBLE
            binding.updateTitle.text = getString(R.string.dialog_news_update_title, release.name)
            binding.updateNotes.text = release.notes
            binding.updateNotes.visibility = if (release.notes.isBlank()) View.GONE else View.VISIBLE
            binding.btnUpdate.visibility = if (release.url.isBlank()) View.GONE else View.VISIBLE
            binding.btnUpdate.setOnClickListener { open(release.url) }
        }

        return AlertDialog.Builder(requireContext())
            .setCustomTitle(title.root)
            .setView(binding.root)
            .setPositiveButton(R.string.dialog_library_close, null)
            .setNeutralButton(R.string.dialog_news_tutorial) { _, _ ->
                (activity as? AppCompatActivity)?.let(Tutorial::start)
            }
            .create()
    }

    /** The four sections of this version's changes, each item a bullet with its next lines aligned after the bullet. */
    /** Show the newest version opened, then the older ones, opened or closed as the user left them. */
    private fun TextView.showChanges(versions: List<NewsVersion>) {
        val indent = paint.measureText(BULLET).toInt()
        val items = mutableListOf<IntRange>()
        text = SpannableStringBuilder().apply {
            versions.firstOrNull()?.let { newest ->
                title(getString(R.string.dialog_news_whats_new, newest.name), 1.25f)
                changes(newest, items)
            }

            val older = versions.drop(1)
            if (older.isEmpty()) return@apply
            append("\n")
            toggle(getString(R.string.dialog_news_previous), showPrevious, 1.15f) {
                showPrevious = !showPrevious
                showChanges(versions)
            }
            if (!showPrevious) return@apply
            older.forEach { version ->
                val open = version.name in openVersions
                toggle(getString(R.string.dialog_news_version, version.name), open, 1.05f) {
                    if (!openVersions.remove(version.name)) openVersions.add(version.name)
                    showChanges(versions)
                }
                if (open) changes(version, items)
            }
        }.apply {
            items.forEach { setSpan(LeadingMarginSpan.Standard(0, indent), it.first, it.last, Spanned.SPAN_PARAGRAPH) }
        }
    }

    private fun SpannableStringBuilder.changes(version: NewsVersion, items: MutableList<IntRange>) {
        section(R.string.dialog_news_features, version.features, R.color.primary, items)
        section(R.string.dialog_news_fixes, version.fixes, R.color.badge, items)
        section(R.string.dialog_news_balance, version.balance, R.color.library, items)
        section(R.string.dialog_news_debug, version.debug, R.color.accent, items)
    }

    private fun SpannableStringBuilder.title(text: String, size: Float) {
        val start = length
        append(text).append("\n")
        setSpan(StyleSpan(Typeface.BOLD), start, length, SPAN)
        setSpan(RelativeSizeSpan(size), start, length, SPAN)
    }

    /** A title with an arrow, opened or closed, that runs [onClick] when tapped. */
    private fun SpannableStringBuilder.toggle(text: String, open: Boolean, size: Float, onClick: () -> Unit) {
        val start = length
        title((if (open) ARROW_OPEN else ARROW_CLOSED) + text, size)
        setSpan(object : ClickableSpan() {
            override fun onClick(widget: View) = onClick()
            override fun updateDrawState(paint: TextPaint) {
                paint.isUnderlineText = false
            }
        }, start, length - 1, SPAN)
    }

    private fun SpannableStringBuilder.section(
        @StringRes title: Int,
        entries: List<String>,
        @ColorRes color: Int,
        ranges: MutableList<IntRange>,
    ) {
        if (entries.isEmpty()) return
        append("\n")
        val start = length
        append(getString(title)).append("\n")
        setSpan(ForegroundColorSpan(ContextCompat.getColor(requireContext(), color)), start, length, SPAN)
        setSpan(StyleSpan(Typeface.BOLD), start, length, SPAN)
        setSpan(RelativeSizeSpan(1.1f), start, length, SPAN)
        entries.forEach { entry ->
            val itemStart = length
            append(BULLET).append(entry).append("\n")
            ranges.add(itemStart..length)
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (ex: ActivityNotFoundException) {
            Toast.makeText(requireContext(), url, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val FRAGMENT_TAG_NEWS_DIALOG = "NewsDialog"
    }
}

private const val SPAN = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
private const val BULLET = "\u2022  "
private const val ARROW_OPEN = "\u25BE  "
private const val ARROW_CLOSED = "\u25B8  "
