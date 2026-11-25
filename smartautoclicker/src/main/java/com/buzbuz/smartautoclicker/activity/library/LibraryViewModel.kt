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

import android.app.Application
import android.content.Context
import android.graphics.Point
import android.net.Uri

import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope

import com.buzbuz.smartautoclicker.activity.news.librarySeen
import com.buzbuz.smartautoclicker.baseui.ScreenMetrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale

/** A config listed in the library index. */
data class LibraryConfig(
    val name: String,
    val description: String,
    val author: String,
    val screen: Point?,
    val events: Int,
    val tags: List<String>,
    val url: String,
    val updated: String,
)

/** How the library list is ordered. */
enum class LibrarySort { NEWEST, NAME }

/** What the library list is narrowed to: a text searched everywhere, then the advanced filters. */
data class LibraryFilter(
    val query: String = "",
    val screen: Point? = null,
    val author: String? = null,
    val tags: Set<String> = emptySet(),
    val sort: LibrarySort = LibrarySort.NEWEST,
) {
    val isAdvanced: Boolean get() = screen != null || author != null || tags.isNotEmpty()

    fun matches(config: LibraryConfig): Boolean =
        (screen == null || config.screen == screen) &&
            (author == null || config.author.equals(author, ignoreCase = true)) &&
            (tags.isEmpty() || config.tags.any { it in tags }) &&
            (query.isBlank() || query.trim().let { text ->
                listOf(config.name, config.description, config.author, *config.tags.toTypedArray())
                    .any { it.contains(text, ignoreCase = true) }
            })
}

sealed class LibraryState {
    object Loading : LibraryState()
    data class Loaded(val configs: List<LibraryConfig>, val downloading: LibraryConfig? = null) : LibraryState()
    data class Error(val reason: String) : LibraryState()
    data class Downloaded(val file: Uri, val screen: Point?) : LibraryState()
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = _state

    private val _filter = MutableStateFlow(LibraryFilter())
    val filter: StateFlow<LibraryFilter> = _filter

    private val screen: Point = ScreenMetrics(application.applicationContext).screenSize.let {
        Point(minOf(it.x, it.y), maxOf(it.x, it.y))
    }

    fun load() {
        _state.value = LibraryState.Loading
        viewModelScope.launch {
            _state.value = try {
                val index = freshLibraryUrl()
                val removed = application().pendingRemovals()
                val configs = withContext(Dispatchers.IO) {
                    URL(index).fetchText().let { text -> parseIndex(index, text).also { application().librarySeen(text) } }
                }.filterNot { configStem(it.url) in removed }
                LibraryState.Loaded(configs)
            } catch (ex: Exception) {
                LibraryState.Error(ex.message ?: ex.javaClass.simpleName)
            }
        }
    }

    fun setFilter(filter: LibraryFilter) {
        _filter.value = filter
    }

    /** The configs the filter lets through, newest first or by name; configs made for this screen come first on ties. */
    fun shown(configs: List<LibraryConfig>, filter: LibraryFilter): List<LibraryConfig> {
        val byName = compareBy<LibraryConfig>({ it.screen != screen }, { it.name.lowercase() })
        return configs.filter(filter::matches).sortedWith(
            if (filter.sort == LibrarySort.NEWEST) compareByDescending<LibraryConfig> { it.updated }.then(byName)
            else byName
        )
    }

    fun download(config: LibraryConfig) {
        val loaded = _state.value as? LibraryState.Loaded ?: return
        _state.value = loaded.copy(downloading = config)
        viewModelScope.launch {
            _state.value = try {
                val file = withContext(Dispatchers.IO) {
                    File(application().cacheDir, LIBRARY_FILE).also { URL(config.url).download(it) }
                }
                LibraryState.Downloaded(Uri.fromFile(file), config.screen)
            } catch (ex: Exception) {
                LibraryState.Error(ex.message ?: ex.javaClass.simpleName)
            }
        }
    }

    private fun application(): Context = getApplication()

    private fun parseIndex(indexUrl: String, json: String): List<LibraryConfig> {
        val configs = JSONObject(json).getJSONArray("configs")
        return (0 until configs.length()).mapNotNull { i ->
            runCatching {
                configs.getJSONObject(i).run {
                    LibraryConfig(
                        name = getString("name"),
                        description = optString("description"),
                        author = optString("author"),
                        screen = optString("screen").split("x").mapNotNull { it.trim().toIntOrNull() }
                            .takeIf { it.size == 2 }?.let { (w, h) -> Point(minOf(w, h), maxOf(w, h)) },
                        events = optInt("events"),
                        tags = optJSONArray("tags").strings().map(LibraryTags::canonical).distinct(),
                        url = URL(URL(indexUrl), getString("file")).toString(),
                        updated = optString("updated").trim().takeIf { DATE.matches(it) } ?: "",
                    )
                }
            }.getOrNull()
        }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).trim().ifEmpty { null } }

internal fun URL.connect(): HttpURLConnection = (openConnection() as HttpURLConnection).apply {
    connectTimeout = TIMEOUT_MS
    readTimeout = TIMEOUT_MS
    if (responseCode != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $responseCode")
}

internal fun URL.fetchText(): String = connect().inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }

internal fun URL.download(target: File) = connect().inputStream.use { input ->
    target.outputStream().use { input.copyTo(it) }
}

/** The index of the library. */
const val LIBRARY_URL = "https://raw.githubusercontent.com/barone138/ykwp-clicker-library/main/index.json"

/** @return the address of the index asking for its latest version, past the few minutes GitHub keeps a copy. */
fun freshLibraryUrl(): String = "$LIBRARY_URL?t=${System.currentTimeMillis()}"

/** @return the file name of a config without its extension, from its address in the library. */
fun configStem(url: String): String =
    URLDecoder.decode(url.substringAfterLast('/').substringBefore('?'), "UTF-8").removeSuffix(".zip")

private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

/** The date of the index, "2026-11-20", written the way the device shows dates. */
fun displayDate(date: String): String = runCatching {
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!)
}.getOrDefault(date)
private const val LIBRARY_FILE = "library_config.zip"
private const val TIMEOUT_MS = 15_000
