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

import android.content.Context
import android.util.Base64

import org.json.JSONObject

/**
 * A creator of the library, allowed to post configs.
 *
 * @param name the author shown on the configs the creator posts.
 * @param key the personal key signing the posts, checked by the library against its list of creators.
 * @param token the GitHub token writing the posts to the library.
 */
data class Creator(val name: String, val key: String, val token: String)

/**
 * Read a creator code, as made by the creator_code.py tool of the library: the prefix followed by the creator name, key
 * and token as base64 json.
 *
 * @return the creator, or null when the code is not a creator code.
 */
fun parseCreatorCode(code: String): Creator? = runCatching {
    val text = code.trim()
    if (!text.startsWith(CODE_PREFIX)) return null
    val json = JSONObject(String(Base64.decode(text.removePrefix(CODE_PREFIX), BASE64_FLAGS), Charsets.UTF_8))
    Creator(
        name = json.getString(KEY_NAME).trim(),
        key = json.getString(KEY_KEY).trim(),
        token = json.getString(KEY_TOKEN).trim(),
    ).takeIf { it.name.isNotEmpty() && it.key.isNotEmpty() && it.token.isNotEmpty() }
}.getOrNull()

/** @return the creator code saved in the settings, "" when there is none. */
fun Context.creatorCode(): String = prefs().getString(PREF_CODE, null).orEmpty()

/** @return the creator of the code saved in the settings, or null when there is no valid one. */
fun Context.creator(): Creator? = parseCreatorCode(creatorCode())

/** @return the creator of the settings while the creator mode is on, null otherwise. */
fun Context.activeCreator(): Creator? = if (isCreatorModeOn()) creator() else null

/** @return true when the creator mode is on: the Post button and My posts are shown for a valid code. */
fun Context.isCreatorModeOn(): Boolean = prefs().getBoolean(PREF_MODE, true)

/** Turn the creator mode on or off, keeping the creator code. */
fun Context.setCreatorModeOn(on: Boolean) = prefs().edit().putBoolean(PREF_MODE, on).apply()

/** Save the creator code of the settings; an empty code removes it. */
fun Context.setCreatorCode(code: String) = prefs().edit().apply {
    val trimmed = code.trim()
    if (trimmed.isEmpty()) remove(PREF_CODE) else putString(PREF_CODE, trimmed)
}.apply()

/**
 * @return the configs, by file name without extension, whose removal was sent from this device less than a quarter of
 * an hour ago: the library may still list them for a few minutes.
 */
fun Context.pendingRemovals(): Set<String> {
    val now = System.currentTimeMillis()
    return prefs().getStringSet(PREF_REMOVING, emptySet()).orEmpty()
        .mapNotNull { entry -> entry.split(SEPARATOR, limit = 2).takeIf { it.size == 2 } }
        .filter { (time, _) -> (time.toLongOrNull() ?: 0L) > now - PENDING_REMOVAL_MS }
        .map { (_, stem) -> stem }
        .toSet()
}

/** Remember that the removal of a config was sent, or forget it when it failed or the library no longer lists it. */
fun Context.setPendingRemoval(stem: String, pending: Boolean) {
    val kept = prefs().getStringSet(PREF_REMOVING, emptySet()).orEmpty()
        .filterNot { it.substringAfter(SEPARATOR) == stem }
        .toMutableSet()
    if (pending) kept.add("${System.currentTimeMillis()}$SEPARATOR$stem")
    prefs().edit().putStringSet(PREF_REMOVING, kept).apply()
}

private fun Context.prefs() = getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

private const val CODE_PREFIX = "SACP1:"
private const val BASE64_FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
private const val KEY_NAME = "n"
private const val KEY_KEY = "k"
private const val KEY_TOKEN = "t"
private const val PREFERENCES_NAME = "Creator"
private const val PREF_CODE = "Code"
private const val PREF_MODE = "Mode"
private const val PREF_REMOVING = "Removing"
private const val SEPARATOR = "|"
private const val PENDING_REMOVAL_MS = 15 * 60 * 1000L
