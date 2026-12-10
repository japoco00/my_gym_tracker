package com.jacopo.mygymtracker.domain.model

import com.jacopo.mygymtracker.domain.plates.BarbellSetup

/**
 * User preferences that affect how workouts are logged and how the app looks.
 *
 * @property plates the plates owned, per unit, heaviest first; each unit keeps its own set.
 * @property barWeights the bar's weight, per unit, expressed in that unit.
 * @property dynamicColor colours from the wallpaper, on Android 12+.
 * @property seedColor the ARGB colour the palette is built from when [dynamicColor] is off or unavailable.
 * @property autoStartRest ticking a set starts the rest; otherwise it is started by hand.
 * @property keepScreenOn the screen stays on during a workout.
 * @property name what the home screen calls the user; blank means no name.
 */
data class UserSettings(
    val weightUnit: WeightUnit = WeightUnit.KG,
    val restSeconds: Int = DEFAULT_REST_SECONDS,
    val plates: Map<WeightUnit, List<Double>> = WeightUnit.entries.associateWith { it.defaultPlates },
    val barWeights: Map<WeightUnit, Double> = WeightUnit.entries.associateWith { it.defaultBar },
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val seedColor: Int = DEFAULT_SEED_COLOR,
    val autoStartRest: Boolean = true,
    val keepScreenOn: Boolean = true,
    val name: String = "",
) {
    /** The plates owned in the current [weightUnit]. */
    val currentPlates: List<Double> get() = plates[weightUnit].orEmpty()

    /** The bar's weight in the current [weightUnit]. */
    val currentBar: Double get() = barWeights[weightUnit] ?: weightUnit.defaultBar

    /** The bar and plates in the current [weightUnit], for the plates hint. */
    val currentBarbell: BarbellSetup get() = BarbellSetup(currentBar, currentPlates)

    companion object {
        const val DEFAULT_REST_SECONDS = 90
        const val REST_STEP_SECONDS = 15

        /** The app's own purple. */
        const val DEFAULT_SEED_COLOR = 0xFF69548D.toInt()
    }
}