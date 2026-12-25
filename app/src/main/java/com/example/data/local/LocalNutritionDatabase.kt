package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.MealEntry
import com.example.data.model.UserGoalProfile
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "meals")
data class MealEntity(
    @PrimaryKey val id: String,
    val name: String,
    val brand: String?,
    val mealType: String,
    val dateKey: String,
    val source: String,
    val barcode: String?,
    val portionGrams: Double,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double?,
    val nutriScore: String?,
    val aiNotes: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): MealEntry = MealEntry(
        id = id,
        name = name,
        brand = brand,
        mealType = mealType,
        dateKey = dateKey,
        source = source,
        barcode = barcode,
        portionGrams = portionGrams,
        calories = calories,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        fiberG = fiberG,
        nutriScore = nutriScore,
        aiNotes = aiNotes,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(tableName = "goal_profile")
data class GoalProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String,
    val dailyCalorieGoal: Long,
    val proteinGoalG: Long,
    val carbsGoalG: Long,
    val fatGoalG: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): UserGoalProfile = UserGoalProfile(
        id = "local_profile",
        displayName = displayName,
        dailyCalorieGoal = dailyCalorieGoal,
        proteinGoalG = proteinGoalG,
        carbsGoalG = carbsGoalG,
        fatGoalG = fatGoalG,
        updatedAtMillis = updatedAtMillis
    )
}

@Dao
interface NutritionDao {
    @Query("SELECT * FROM meals ORDER BY createdAtMillis ASC")
    fun observeAllMeals(): Flow<List<MealEntity>>

    @Query("SELECT * FROM meals WHERE id = :mealId LIMIT 1")
    suspend fun getMealById(mealId: String): MealEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeal(meal: MealEntity)

    @Query("DELETE FROM meals WHERE id = :mealId")
    suspend fun deleteMealById(mealId: String)

    @Query("SELECT * FROM goal_profile WHERE id = 1 LIMIT 1")
    fun observeGoalProfile(): Flow<GoalProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoalProfile(profile: GoalProfileEntity)
}

@Database(
    entities = [MealEntity::class, GoalProfileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalNutritionDatabase : RoomDatabase() {
    abstract fun nutritionDao(): NutritionDao

    companion object {
        @Volatile
        private var instance: LocalNutritionDatabase? = null

        fun getInstance(context: Context): LocalNutritionDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalNutritionDatabase::class.java,
                    "nutriclara_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
