package com.jacopo.mygymtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.TrackingType

/**
 * A reusable exercise in the global catalog.
 * It is linked to routines and workouts only through [RoutineExerciseEntity] and
 * [WorkoutExerciseEntity], and must never hold a routine or workout id.
 * Names are unique, ignoring case; so is [libraryId], the exercise library entry it is (`null` for custom ones).
 */
@Entity(
    tableName = "exercises",
    indices = [Index(value = ["name"], unique = true), Index(value = ["libraryId"], unique = true)],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true)
    val exerciseId: Int = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    val name: String,
    val category: Category,
    @ColumnInfo(defaultValue = "WEIGHT_REPS")
    val trackingType: TrackingType = TrackingType.WEIGHT_REPS,
    val note: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isBarbell: Boolean = false,
    val libraryId: String? = null,
)
