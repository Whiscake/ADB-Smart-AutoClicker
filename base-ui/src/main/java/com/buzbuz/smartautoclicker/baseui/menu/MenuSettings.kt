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
package com.buzbuz.smartautoclicker.baseui.menu

import android.content.Context

/** @return the size of the floating menu buttons, in percent of their normal size. */
fun Context.menuScale(): Int =
    menuPreferences().getInt(KEY_SCALE, MENU_SCALE_DEFAULT).coerceIn(MENU_SCALE_MIN, MENU_SCALE_MAX)

/** Set the size of the floating menu buttons, in percent of their normal size. */
fun Context.setMenuScale(percent: Int) =
    menuPreferences().edit().putInt(KEY_SCALE, percent.coerceIn(MENU_SCALE_MIN, MENU_SCALE_MAX)).apply()

/** @return true when the floating menu shows only the pause button while a config runs. */
fun Context.isMenuCompact(): Boolean = menuPreferences().getBoolean(KEY_COMPACT, false)

/** Choose between the compact floating menu and the base one, with all its buttons. */
fun Context.setMenuCompact(compact: Boolean) = menuPreferences().edit().putBoolean(KEY_COMPACT, compact).apply()

private fun Context.menuPreferences() =
    getSharedPreferences(OverlayMenuController.PREFERENCE_NAME, Context.MODE_PRIVATE)

/** The smallest size of the floating menu buttons, in percent. */
const val MENU_SCALE_MIN = 70
/** The biggest size of the floating menu buttons, in percent. */
const val MENU_SCALE_MAX = 150
/** The normal size of the floating menu buttons, in percent. */
const val MENU_SCALE_DEFAULT = 100
/** The step of the menu size setting, in percent. */
const val MENU_SCALE_STEP = 10

private const val KEY_SCALE = "Menu_Scale"
private const val KEY_COMPACT = "Menu_Compact"
