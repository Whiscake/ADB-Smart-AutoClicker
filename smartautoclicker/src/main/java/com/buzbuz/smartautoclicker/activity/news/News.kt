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

import android.content.Context

import com.buzbuz.smartautoclicker.R

import org.xmlpull.v1.XmlPullParser

/** The changes of one version of the clicker, as written in res/xml/news.xml. */
data class NewsVersion(
    val name: String,
    val features: List<String>,
    val fixes: List<String>,
    val balance: List<String>,
    val debug: List<String>,
)

/** @return the versions of the news, the newest first. */
fun Context.readNews(): List<NewsVersion> {
    val versions = mutableListOf<NewsVersion>()
    var name: String? = null
    val entries = mutableMapOf<String, MutableList<String>>()

    resources.getXml(R.xml.news).use { parser ->
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when {
                parser.eventType == XmlPullParser.START_TAG && parser.name == TAG_VERSION -> {
                    name = parser.getAttributeValue(null, ATTR_NAME)
                    entries.clear()
                }
                parser.eventType == XmlPullParser.START_TAG && name != null && parser.name in ENTRY_TAGS -> {
                    val tag = parser.name
                    parser.nextText().trim().takeIf { it.isNotEmpty() }?.let { entries.getOrPut(tag, ::mutableListOf).add(it) }
                }
                parser.eventType == XmlPullParser.END_TAG && parser.name == TAG_VERSION -> {
                    name?.let { versionName ->
                        versions.add(NewsVersion(
                            name = versionName,
                            features = entries[TAG_FEATURE].orEmpty(),
                            fixes = entries[TAG_FIX].orEmpty(),
                            balance = entries[TAG_BALANCE].orEmpty(),
                            debug = entries[TAG_DEBUG].orEmpty(),
                        ))
                    }
                    name = null
                }
            }
        }
    }
    return versions
}

private const val TAG_VERSION = "version"
private const val ATTR_NAME = "name"
private const val TAG_FEATURE = "feature"
private const val TAG_FIX = "fix"
private const val TAG_BALANCE = "balance"
private const val TAG_DEBUG = "debug"
private val ENTRY_TAGS = setOf(TAG_FEATURE, TAG_FIX, TAG_BALANCE, TAG_DEBUG)
