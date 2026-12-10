package com.jacopo.mygymtracker.data.repository

import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRepositoryTest {

    private val repository = SettingsRepository(InMemoryPreferencesDataStore())

    @Test
    fun emitsDefaults_whenNothingStored() = runTest {
        assertEquals(UserSettings(), repository.observeSettings().first())
    }

    @Test
    fun persistsUpdates() = runTest {
        repository.update {
            it.copy(
                weightUnit = WeightUnit.LB,
                restSeconds = 120,
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                autoStartRest = false,
                keepScreenOn = false,
                name = "  Jacopo ",
            )
        }

        val expected = UserSettings(
            weightUnit = WeightUnit.LB,
            restSeconds = 120,
            themeMode = ThemeMode.DARK,
            dynamicColor = false,
            autoStartRest = false,
            keepScreenOn = false,
            name = "Jacopo",
        )
        assertEquals(expected, repository.observeSettings().first())
    }

    @Test
    fun update_buildsOnTheStoredSettings() = runTest {
        repository.update { it.copy(restSeconds = it.restSeconds + 15) }
        repository.update { it.copy(restSeconds = it.restSeconds + 15) }

        assertEquals(UserSettings.DEFAULT_REST_SECONDS + 30, repository.observeSettings().first().restSeconds)
    }

    @Test
    fun restSeconds_neverBelowOneStep() = runTest {
        repository.update { it.copy(restSeconds = 0) }

        assertEquals(UserSettings.REST_STEP_SECONDS, repository.observeSettings().first().restSeconds)
    }

    @Test
    fun seedColor_isStoredOpaque() = runTest {
        repository.update { it.copy(seedColor = 0x00336699) }

        assertEquals(0xFF336699.toInt(), repository.observeSettings().first().seedColor)
    }

    @Test
    fun plates_keepHeaviestFirstAndOnlyTheUnitsOptions() = runTest {
        repository.update { it.copy(plates = it.plates + (WeightUnit.KG to listOf(0.5, 20.0, 3.0))) }

        val plates = repository.observeSettings().first().plates
        assertEquals(listOf(20.0, 0.5), plates[WeightUnit.KG])
        assertEquals(WeightUnit.LB.defaultPlates, plates[WeightUnit.LB])
    }

    @Test
    fun plates_canBeEmpty() = runTest {
        repository.update { it.copy(plates = it.plates + (WeightUnit.LB to emptyList())) }

        val settings = repository.observeSettings().first().copy(weightUnit = WeightUnit.LB)
        assertEquals(emptyList<Double>(), settings.currentPlates)
    }

    @Test
    fun barWeights_persistPerUnit_andFallBackToTheDefaultOutsideTheOptions() = runTest {
        repository.update { it.copy(barWeights = mapOf(WeightUnit.KG to 15.0, WeightUnit.LB to 20.0)) }

        val barWeights = repository.observeSettings().first().barWeights
        assertEquals(15.0, barWeights.getValue(WeightUnit.KG), 0.0)
        assertEquals(WeightUnit.LB.defaultBar, barWeights.getValue(WeightUnit.LB), 0.0)
    }
}
