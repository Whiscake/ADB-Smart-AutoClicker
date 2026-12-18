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
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place - Suite 330, Boston, MA  02111-1307, USA.
 */
package com.buzbuz.smartautoclicker.domain

import kotlin.random.Random

/**
 * The extra delay added before a click or a swipe, drawn between [min] and [max] milliseconds, both included.
 * A range given upside down is read the right way.
 */
data class LatencyRange(val min: Int = DEFAULT_LATENCY_MIN, val max: Int = DEFAULT_LATENCY_MAX) {

    /** @return a delay in milliseconds in this range. */
    fun draw(random: Random = Random.Default): Long {
        val low = minOf(min, max).coerceAtLeast(0)
        val high = maxOf(min, max).coerceAtLeast(0)
        return random.nextInt(low, high + 1).toLong()
    }

    /** @return the text stored in the database and in the backups for this range. */
    fun encode(): String = "$min-$max"

    companion object {
        /** @return the range stored in [text], or null if it can't be read. */
        fun decode(text: String): LatencyRange? {
            val parts = text.split("-")
            if (parts.size != 2) return null
            val min = parts[0].toIntOrNull() ?: return null
            val max = parts[1].toIntOrNull() ?: return null
            return LatencyRange(min, max)
        }
    }
}

/** Extra delay chosen for a single click or swipe. */
sealed class ActionLatency {
    /** Use the global settings. */
    object Global : ActionLatency()
    /** Never add a delay before this action. */
    object Off : ActionLatency()
    /** Use this range instead of the global one. */
    data class Custom(val range: LatencyRange) : ActionLatency()

    /** @return the text stored in the database, null for [Global]. */
    fun encode(): String? = when (this) {
        Global -> null
        Off -> OFF_VALUE
        is Custom -> range.encode()
    }

    companion object {
        /** @return the latency stored in [text]; an unreadable value falls back to [Global]. */
        fun decode(text: String?): ActionLatency = when (text) {
            null -> Global
            OFF_VALUE -> Off
            else -> LatencyRange.decode(text)?.let { Custom(it) } ?: Global
        }
    }
}

/**
 * The global latency settings.
 * @param enabled false to never add a delay, whatever the actions say.
 */
data class LatencySettings(
    val enabled: Boolean = false,
    val range: LatencyRange = LatencyRange(),
) {

    /** @return the range for an action, or null if no delay must be added. */
    fun rangeFor(latency: ActionLatency): LatencyRange? = when {
        !enabled || latency == ActionLatency.Off -> null
        latency is ActionLatency.Custom -> latency.range
        else -> range
    }
}

/** Default shortest extra delay, in milliseconds. */
const val DEFAULT_LATENCY_MIN = 5
/** Default longest extra delay, in milliseconds. */
const val DEFAULT_LATENCY_MAX = 10

private const val OFF_VALUE = "off"
