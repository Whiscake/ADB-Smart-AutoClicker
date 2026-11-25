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
package com.buzbuz.smartautoclicker.overlays.eventconfig.condition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect

import com.buzbuz.smartautoclicker.baseui.OverlayViewModel
import com.buzbuz.smartautoclicker.baseui.ScreenMetrics
import com.buzbuz.smartautoclicker.domain.Repository
import com.buzbuz.smartautoclicker.domain.Condition
import com.buzbuz.smartautoclicker.domain.EXACT
import com.buzbuz.smartautoclicker.domain.IN_AREA
import com.buzbuz.smartautoclicker.domain.WHOLE_SCREEN

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * View model for the [ConditionConfigDialog].
 * @param context the Android context.
 */
class ConditionConfigModel(context: Context) : OverlayViewModel(context) {

    /** Repository providing access to the database. */
    private val repository = Repository.getRepository(context)

    /** The condition being configured by the user. Defined using [setConfigCondition]. */
    private val configuredCondition = MutableStateFlow<Condition?>(null)
    /** The type of detection currently selected by the user. */
    val name: Flow<String?> = configuredCondition.map { it?.name }.take(1)
    /** Tells if the condition should be present or not on the screen. */
    val shouldBeDetected: Flow<Boolean> = configuredCondition.mapNotNull { it?.shouldBeDetected }
    /** The type of detection currently selected by the user. */
    val detectionType: Flow<Int> = configuredCondition.mapNotNull { it?.detectionType }
    /** The area searched by an in area detection, null for the other detection types. */
    val detectionArea: Flow<Rect?> = configuredCondition.map { condition ->
        condition?.detectionArea?.takeIf { condition.detectionType == IN_AREA }
    }
    /** The condition threshold value currently edited by the user. */
    val threshold: Flow<Int> = configuredCondition.mapNotNull { it?.threshold }
    /** Tells if the configured condition is valid and can be saved. */
    val isValidCondition: Flow<Boolean> = configuredCondition.map { condition ->
        condition != null && condition.name.isNotEmpty()
    }

    /**
     * Set the configured condition.
     * This will update all values represented by this view model.
     *
     * @param condition the condition to configure.
     */
    fun setConfigCondition(condition: Condition) {
        viewModelScope.launch {
            configuredCondition.emit(condition.deepCopy())
        }
    }

    /** @return the condition containing all user changes. The detection area is kept for in area detections only. */
    fun getConfiguredCondition(): Condition =
        configuredCondition.value
            ?.let { condition -> if (condition.detectionType == IN_AREA) condition else condition.copy(detectionArea = null) }
            ?: throw IllegalStateException("Can't get the configured condition, none were defined.")

    /**
     * Set the configured condition name.
     * @param name the new condition name.
     */
    fun setName(name: String) {
        configuredCondition.value?.let { condition ->
            configuredCondition.value = condition.copy(name = name)
        } ?: throw IllegalStateException("Can't set condition name, condition is null!")
    }

    /** Toggle between true and false for the shouldBeDetected value of the condition. */
    fun toggleShouldBeDetected() {
        configuredCondition.value?.let { condition ->
            configuredCondition.value = condition.copy(shouldBeDetected = !condition.shouldBeDetected)
        } ?: throw IllegalStateException("Can't toggle condition should be detected, condition is null!")
    }

    /**
     * Go to the next detection type: exact, whole screen, in area. Entering in area without an area yet searches around
     * the condition, its own size on every side.
     */
    fun toggleDetectionType() {
        configuredCondition.value?.let { condition ->
            configuredCondition.value = when (condition.detectionType) {
                EXACT -> condition.copy(detectionType = WHOLE_SCREEN)
                WHOLE_SCREEN -> condition.copy(
                    detectionType = IN_AREA,
                    detectionArea = condition.detectionArea ?: fitted(condition, Rect(condition.area).apply {
                        inset(-condition.area.width(), -condition.area.height())
                    }),
                )
                else -> condition.copy(detectionType = EXACT)
            }
        } ?: throw IllegalStateException("Can't toggle condition detection type, condition is null!")
    }

    /**
     * Set the area searched by an in area detection.
     * @param area the area selected on the screen. It is grown around its center when smaller than the condition.
     */
    fun setDetectionArea(area: Rect) {
        configuredCondition.value?.let { condition ->
            configuredCondition.value = condition.copy(detectionArea = fitted(condition, area))
        }
    }

    /** @return the [area] kept on the screen, and at least as big as the [condition] image. */
    private fun fitted(condition: Condition, area: Rect): Rect {
        val screen = ScreenMetrics(context).screenSize
        val width = maxOf(area.width(), condition.area.width()).coerceAtMost(screen.x)
        val height = maxOf(area.height(), condition.area.height()).coerceAtMost(screen.y)
        val left = (area.centerX() - width / 2).coerceIn(0, screen.x - width)
        val top = (area.centerY() - height / 2).coerceIn(0, screen.y - height)
        return Rect(left, top, left + width, top + height)
    }

    /**
     * Set the threshold of the configured condition.
     * @param value the new threshold value.
     */
    fun setThreshold(value: Int) {
        configuredCondition.value?.let { condition ->
            configuredCondition.value = condition.copy(threshold = value)
        }
    }

    /**
     * Get the bitmap corresponding to a condition.
     * Loading is async and the result notified via the onBitmapLoaded argument.
     *
     * @param condition the condition to load the bitmap of.
     * @param onBitmapLoaded the callback notified upon completion.
     */
    fun getConditionBitmap(condition: Condition, onBitmapLoaded: (Bitmap?) -> Unit): Job? {
        if (condition.bitmap != null) {
            onBitmapLoaded.invoke(condition.bitmap)
            return null
        }

        if (condition.path != null) {
            return viewModelScope.launch(Dispatchers.IO) {
                val bitmap = repository.getBitmap(condition.path!!, condition.area.width(), condition.area.height())

                if (isActive) {
                    withContext(Dispatchers.Main) {
                        onBitmapLoaded.invoke(bitmap)
                    }
                }
            }
        }

        onBitmapLoaded.invoke(null)
        return null
    }
}

/** The maximum threshold value selectable by the user. */
const val MAX_THRESHOLD = 20