package com.example.data.repository

import com.example.data.local.GoalProfileEntity
import com.example.data.local.MealEntity
import com.example.data.local.NutritionDao
import com.example.data.model.MealEntry
import com.example.data.model.MealSource
import com.example.data.model.MealType
import com.example.data.model.UserGoalProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import kotlin.math.roundToInt

class NutritionRepository(
    private val dao: NutritionDao
) {
    fun observeMeals(): Flow<List<MealEntry>> =
        dao.observeAllMeals().map { rows -> rows.map { it.toModel() } }

    fun observeGoalProfile(): Flow<UserGoalProfile?> =
        dao.observeGoalProfile().map { it?.toModel() }

    suspend fun addMeal(
        name: String,
        brand: String? = null,
        mealType: MealType,
        dateKey: String,
        source: MealSource,
        barcode: String? = null,
        portionGrams: Double,
        calories: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double? = null,
        nutriScore: String? = null,
        aiNotes: String? = null
    ): Result<Unit> {
        val cleanName = name.trim().take(120)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Escribe el nombre del alimento."))
        }
        return try {
            val now = System.currentTimeMillis()
            dao.upsertMeal(
                MealEntity(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    brand = brand?.trim()?.take(80)?.ifBlank { null },
                    mealType = mealType.name,
                    dateKey = dateKey,
                    source = source.name,
                    barcode = barcode?.trim()?.take(40)?.ifBlank { null },
                    portionGrams = round1(portionGrams.coerceIn(1.0, 10000.0)),
                    calories = round1(calories.coerceIn(0.0, 15000.0)),
                    proteinG = round1(proteinG.coerceIn(0.0, 1500.0)),
                    carbsG = round1(carbsG.coerceIn(0.0, 1500.0)),
                    fatG = round1(fatG.coerceIn(0.0, 1500.0)),
                    fiberG = fiberG?.let { round1(it.coerceIn(0.0, 500.0)) },
                    nutriScore = nutriScore?.trim()?.lowercase()?.take(2)?.ifBlank { null },
                    aiNotes = aiNotes?.trim()?.take(400)?.ifBlank { null },
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateMeal(
        mealId: String,
        name: String,
        brand: String? = null,
        mealType: MealType,
        dateKey: String,
        portionGrams: Double,
        calories: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double? = null
    ): Result<Unit> {
        val cleanName = name.trim().take(120)
        if (mealId.isBlank() || cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Datos incompletos para actualizar el registro."))
        }
        return try {
            val existing = dao.getMealById(mealId)
                ?: return Result.failure(IllegalStateException("No se encontró el registro."))
            val now = System.currentTimeMillis()
            dao.upsertMeal(
                existing.copy(
                    name = cleanName,
                    brand = brand?.trim()?.take(80)?.ifBlank { null },
                    mealType = mealType.name,
                    dateKey = dateKey,
                    portionGrams = round1(portionGrams.coerceIn(1.0, 10000.0)),
                    calories = round1(calories.coerceIn(0.0, 15000.0)),
                    proteinG = round1(proteinG.coerceIn(0.0, 1500.0)),
                    carbsG = round1(carbsG.coerceIn(0.0, 1500.0)),
                    fatG = round1(fatG.coerceIn(0.0, 1500.0)),
                    fiberG = fiberG?.let { round1(it.coerceIn(0.0, 500.0)) },
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMeal(mealId: String): Result<Unit> {
        if (mealId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador no válido."))
        }
        return try {
            dao.deleteMealById(mealId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveGoalProfile(
        displayName: String,
        dailyCalorieGoal: Int,
        proteinGoalG: Int,
        carbsGoalG: Int,
        fatGoalG: Int
    ): Result<Unit> {
        return try {
            dao.upsertGoalProfile(
                GoalProfileEntity(
                    id = 1,
                    displayName = displayName.trim().take(80),
                    dailyCalorieGoal = dailyCalorieGoal.coerceIn(800, 8000).toLong(),
                    proteinGoalG = proteinGoalG.coerceIn(20, 500).toLong(),
                    carbsGoalG = carbsGoalG.coerceIn(20, 800).toLong(),
                    fatGoalG = fatGoalG.coerceIn(15, 300).toLong(),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
