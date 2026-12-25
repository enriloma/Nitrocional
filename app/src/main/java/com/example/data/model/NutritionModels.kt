package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale

enum class MealType(val labelEs: String, val sortOrder: Int) {
    DESAYUNO("Desayuno", 0),
    COMIDA("Comida", 1),
    CENA("Cena", 2),
    SNACK("Snack", 3);

    companion object {
        fun fromRaw(raw: String?): MealType =
            entries.firstOrNull { it.name == raw } ?: SNACK

        fun suggestForCurrentHour(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): MealType =
            when (hour) {
                in 5..11 -> DESAYUNO
                in 12..16 -> COMIDA
                in 19..23 -> CENA
                else -> SNACK
            }
    }
}

enum class MealSource(val labelEs: String) {
    FOTO_IA("Foto IA"),
    CODIGO_BARRAS("Código"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): MealSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class MealEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val brand: String? = null,
    val mealType: String = MealType.COMIDA.name,
    val dateKey: String = todayDateKey(),
    val source: String = MealSource.MANUAL.name,
    val barcode: String? = null,
    val portionGrams: Double = 100.0,
    val calories: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double? = null,
    val nutriScore: String? = null,
    val aiNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val mealTypeEnum: MealType get() = MealType.fromRaw(mealType)
    val sourceEnum: MealSource get() = MealSource.fromRaw(source)
}

@Keep
@IgnoreExtraProperties
data class UserGoalProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val dailyCalorieGoal: Long = 2000L,
    val proteinGoalG: Long = 120L,
    val carbsGoalG: Long = 230L,
    val fatGoalG: Long = 65L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val calorieGoalInt: Int get() = dailyCalorieGoal.toInt().coerceIn(800, 8000)
    val proteinGoalInt: Int get() = proteinGoalG.toInt().coerceIn(20, 500)
    val carbsGoalInt: Int get() = carbsGoalG.toInt().coerceIn(20, 800)
    val fatGoalInt: Int get() = fatGoalG.toInt().coerceIn(15, 300)
}

data class DetectedFoodItem(
    val id: String,
    val name: String,
    val baseGrams: Double,
    val currentGrams: Double,
    val baseCalories: Double,
    val baseProteinG: Double,
    val baseCarbsG: Double,
    val baseFatG: Double,
    val baseFiberG: Double
) {
    private val ratio: Double
        get() = if (baseGrams > 0.0) (currentGrams / baseGrams).coerceAtLeast(0.0) else 1.0

    val calories: Double get() = baseCalories * ratio
    val proteinG: Double get() = baseProteinG * ratio
    val carbsG: Double get() = baseCarbsG * ratio
    val fatG: Double get() = baseFatG * ratio
    val fiberG: Double get() = baseFiberG * ratio
}

data class FoodPhotoAnalysis(
    val dishTitle: String,
    val summaryNote: String,
    val confidence: String,
    val items: List<DetectedFoodItem>
) {
    val totalCalories: Double get() = items.sumOf { it.calories }
    val totalProteinG: Double get() = items.sumOf { it.proteinG }
    val totalCarbsG: Double get() = items.sumOf { it.carbsG }
    val totalFatG: Double get() = items.sumOf { it.fatG }
    val totalFiberG: Double get() = items.sumOf { it.fiberG }
    val totalGrams: Double get() = items.sumOf { it.currentGrams }
}

data class BarcodeProduct(
    val barcode: String,
    val name: String,
    val brand: String?,
    val servingGrams: Double,
    val servingLabel: String?,
    val imageUrl: String?,
    val nutriScore: String?,
    val caloriesPer100g: Double,
    val proteinPer100g: Double,
    val carbsPer100g: Double,
    val fatPer100g: Double,
    val fiberPer100g: Double?
)

data class DaySummary(
    val dateKey: String,
    val shortDayLabel: String,
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val mealsCount: Int
)

fun todayDateKey(): String {
    val cal = Calendar.getInstance()
    return formatDateKey(cal)
}

fun shiftDateKey(baseDateKey: String, offsetDays: Int): String {
    val cal = parseDateKey(baseDateKey)
    cal.add(Calendar.DAY_OF_YEAR, offsetDays)
    return formatDateKey(cal)
}

fun formatDateKey(cal: Calendar): String = String.format(
    Locale.US,
    "%04d-%02d-%02d",
    cal.get(Calendar.YEAR),
    cal.get(Calendar.MONTH) + 1,
    cal.get(Calendar.DAY_OF_MONTH)
)

fun parseDateKey(dateKey: String): Calendar {
    val cal = Calendar.getInstance()
    val parts = dateKey.split("-")
    if (parts.size == 3) {
        val y = parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR)
        val m = (parts[1].toIntOrNull() ?: 1) - 1
        val d = parts[2].toIntOrNull() ?: 1
        cal.set(y, m, d, 12, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }
    return cal
}

fun formatDisplayDateEs(dateKey: String): String {
    val today = todayDateKey()
    val yesterday = shiftDateKey(today, -1)
    val tomorrow = shiftDateKey(today, 1)
    return when (dateKey) {
        today -> "Hoy"
        yesterday -> "Ayer"
        tomorrow -> "Mañana"
        else -> {
            val cal = parseDateKey(dateKey)
            val days = arrayOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")
            val months = arrayOf(
                "ene", "feb", "mar", "abr", "may", "jun",
                "jul", "ago", "sep", "oct", "nov", "dic"
            )
            val dow = days[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val month = months[cal.get(Calendar.MONTH).coerceIn(0, 11)]
            "$dow, $day $month"
        }
    }
}

fun shortDayNameEs(dateKey: String): String {
    val cal = parseDateKey(dateKey)
    val days = arrayOf("D", "L", "M", "X", "J", "V", "S")
    return days[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
}
