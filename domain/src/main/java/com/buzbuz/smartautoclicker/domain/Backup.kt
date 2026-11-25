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
package com.buzbuz.smartautoclicker.domain

import android.graphics.Point

/** State of a backup import/export. */
sealed class Backup {

    /**
     * The backup is progressing.
     * @param progress the current scenario count, if available.
     * @param maxProgress the maximum progress value, if available.
     */
    data class Loading(val progress: Int? = null, val maxProgress: Int? = null) : Backup()

    /** The backup is verifying the imported data. */
    object Verification : Backup()

    /**
     * The backup is completed.
     * @param successCount the number of scenario successfully imported/exported.
     * @param failureCount the number of failed import/export.
     * @param compatWarning true if the screen size of an imported scenario is different than this device screen size.
     */
    data class Completed(val successCount: Int, val failureCount: Int, val compatWarning: Boolean) : Backup()

    /** The backup has encountered an error and has stopped. */
    object Error : Backup()
}

/**
 * A scenario read from a backup without importing it.
 *
 * @param id the identifier of the scenario in the backup. Its condition images are in a folder with this name.
 * @param name the name of the scenario.
 * @param screen the size of the screen the scenario was made on.
 * @param events the events of the scenario, with their conditions and actions.
 */
data class BackupPreview(
    val id: Long,
    val name: String,
    val screen: Point,
    val events: List<Event>,
)
