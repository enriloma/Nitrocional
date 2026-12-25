package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FoodVisionAnalyzer
import com.example.data.model.BarcodeProduct
import com.example.data.model.DaySummary
import com.example.data.model.DetectedFoodItem
import com.example.data.model.FoodPhotoAnalysis
import com.example.data.model.MealEntry
import com.example.data.model.MealSource
import com.example.data.model.MealType
import com.example.data.model.UserGoalProfile
import com.example.data.model.shiftDateKey
import com.example.data.model.shortDayNameEs
import com.example.data.model.todayDateKey
import com.example.data.remote.BarcodeLookupResult
import com.example.data.remote.OpenFoodFactsClient
import com.example.data.repository.NutritionRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface PhotoAnalysisState {
    data object Idle : PhotoAnalysisState
    data object Analyzing : PhotoAnalysisState
    data class Ready(val bitmap: Bitmap, val analysis: FoodPhotoAnalysis) : PhotoAnalysisState
    data class Error(val message: String) : PhotoAnalysisState
}

sealed interface BarcodeScanState {
    data object Idle : BarcodeScanState
    data class Searching(val barcode: String) : BarcodeScanState
    data class Found(val product: BarcodeProduct) : BarcodeScanState
    data class NotFound(val barcode: String) : BarcodeScanState
    data class Error(val message: String) : BarcodeScanState
}

data class DailyTotals(
    val calories: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fatG: Double = 0.0,
    val fiberG: Double = 0.0
)

class NutritionViewModel(
    private val repository: NutritionRepository,
    private val currentUserId: String,
    private val displayNameFallback: String,
    private val foodVisionAnalyzer: FoodVisionAnalyzer = FoodVisionAnalyzer(),
    private val openFoodFactsClient: OpenFoodFactsClient = OpenFoodFactsClient()
) : ViewModel() {

    private val _selectedDateKey = MutableStateFlow(todayDateKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _photoState = MutableStateFlow<PhotoAnalysisState>(PhotoAnalysisState.Idle)
    val photoState: StateFlow<PhotoAnalysisState> = _photoState.asStateFlow()

    private val _barcodeState = MutableStateFlow<BarcodeScanState>(BarcodeScanState.Idle)
    val barcodeState: StateFlow<BarcodeScanState> = _barcodeState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    val mealsState: StateFlow<DataUiState<List<MealEntry>>> = repository.observeMeals(currentUserId)
        .map<List<MealEntry>, DataUiState<List<MealEntry>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing meals", rootError)
            emit(DataUiState.Error(rootError.message ?: "No se pudieron cargar tus comidas."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DataUiState.Loading
        )

    val goalProfileState: StateFlow<UserGoalProfile> = repository.observeGoalProfile(currentUserId)
        .map { profile ->
            profile ?: UserGoalProfile(
                userId = currentUserId,
                displayName = displayNameFallback,
                dailyCalorieGoal = 2000L,
                proteinGoalG = 120L,
                carbsGoalG = 230L,
                fatGoalG = 65L
            )
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", firestoreError ?: error)
            emit(
                UserGoalProfile(
                    userId = currentUserId,
                    displayName = displayNameFallback
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserGoalProfile(
                userId = currentUserId,
                displayName = displayNameFallback
            )
        )

    private val _hasExistingProfile = MutableStateFlow(false)
    val hasExistingProfile: StateFlow<Boolean> = _hasExistingProfile.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeGoalProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { profile ->
                    _hasExistingProfile.value = profile != null
                }
        }
    }

    val selectedDayMeals: StateFlow<List<MealEntry>> = combine(
        mealsState,
        selectedDateKey
    ) { state, dateKey ->
        val list = (state as? DataUiState.Success)?.data.orEmpty()
        list.filter { it.dateKey == dateKey }
            .sortedWith(compareBy({ it.mealTypeEnum.sortOrder }, { it.createdAt?.seconds ?: 0L }))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    val selectedDayTotals: StateFlow<DailyTotals> = selectedDayMeals.map { meals ->
        DailyTotals(
            calories = meals.sumOf { it.calories },
            proteinG = meals.sumOf { it.proteinG },
            carbsG = meals.sumOf { it.carbsG },
            fatG = meals.sumOf { it.fatG },
            fiberG = meals.sumOf { it.fiberG ?: 0.0 }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DailyTotals()
    )

    val weeklySummaries: StateFlow<List<DaySummary>> = mealsState.map { state ->
        val allMeals = (state as? DataUiState.Success)?.data.orEmpty()
        val byDate = allMeals.groupBy { it.dateKey }
        val today = todayDateKey()
        (6 downTo 0).map { daysAgo ->
            val key = shiftDateKey(today, -daysAgo)
            val entries = byDate[key].orEmpty()
            DaySummary(
                dateKey = key,
                shortDayLabel = shortDayNameEs(key),
                calories = entries.sumOf { it.calories },
                proteinG = entries.sumOf { it.proteinG },
                carbsG = entries.sumOf { it.carbsG },
                fatG = entries.sumOf { it.fatG },
                mealsCount = entries.size
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList()
    )

    val currentStreakDays: StateFlow<Int> = mealsState.map { state ->
        val loggedDates = (state as? DataUiState.Success)?.data
            .orEmpty()
            .map { it.dateKey }
            .toSet()
        if (loggedDates.isEmpty()) return@map 0
        val today = todayDateKey()
        var cursor = if (loggedDates.contains(today)) today else shiftDateKey(today, -1)
        var streak = 0
        while (loggedDates.contains(cursor)) {
            streak++
            cursor = shiftDateKey(cursor, -1)
        }
        streak
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = 0
    )

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun shiftSelectedDate(offsetDays: Int) {
        _selectedDateKey.value = shiftDateKey(_selectedDateKey.value, offsetDays)
    }

    fun analyzeFoodPhoto(bitmap: Bitmap) {
        viewModelScope.launch {
            _photoState.value = PhotoAnalysisState.Analyzing
            try {
                val result = foodVisionAnalyzer.analyzeFoodPhoto(bitmap)
                if (result.items.isEmpty()) {
                    _photoState.value = PhotoAnalysisState.Error(
                        "No se detectó comida con claridad en la foto. Prueba acercarte más y con buena iluminación."
                    )
                } else {
                    _photoState.value = PhotoAnalysisState.Ready(bitmap, result)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Photo analysis timed out", e)
                _photoState.value = PhotoAnalysisState.Error(
                    "El análisis tardó demasiado. Comprueba tu conexión y vuelve a intentarlo."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Photo analysis failed", e)
                _photoState.value = PhotoAnalysisState.Error(
                    e.localizedMessage ?: "No se pudo analizar la imagen en este momento."
                )
            }
        }
    }

    fun updateDetectedItemGrams(itemId: String, newGrams: Double) {
        val current = _photoState.value
        if (current !is PhotoAnalysisState.Ready) return
        val updatedItems = current.analysis.items.map { item ->
            if (item.id == itemId) {
                item.copy(currentGrams = newGrams.coerceIn(5.0, 2000.0))
            } else {
                item
            }
        }
        _photoState.value = current.copy(analysis = current.analysis.copy(items = updatedItems))
    }

    fun removeDetectedItem(itemId: String) {
        val current = _photoState.value
        if (current !is PhotoAnalysisState.Ready) return
        val updatedItems = current.analysis.items.filterNot { it.id == itemId }
        if (updatedItems.isEmpty()) {
            _photoState.value = PhotoAnalysisState.Idle
        } else {
            _photoState.value = current.copy(analysis = current.analysis.copy(items = updatedItems))
        }
    }

    fun resetPhotoState() {
        _photoState.value = PhotoAnalysisState.Idle
    }

    fun savePhotoAnalysisAsMeal(
        analysis: FoodPhotoAnalysis,
        mealType: MealType,
        saveSeparately: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val dateKey = _selectedDateKey.value
            val result = if (saveSeparately && analysis.items.size > 1) {
                var lastResult: Result<Unit> = Result.success(Unit)
                analysis.items.forEach { item: DetectedFoodItem ->
                    val r = repository.addMeal(
                        name = item.name,
                        mealType = mealType,
                        dateKey = dateKey,
                        source = MealSource.FOTO_IA,
                        portionGrams = item.currentGrams,
                        calories = item.calories,
                        proteinG = item.proteinG,
                        carbsG = item.carbsG,
                        fatG = item.fatG,
                        fiberG = item.fiberG,
                        aiNotes = analysis.summaryNote.ifBlank { null }
                    )
                    if (r.isFailure) lastResult = r
                }
                lastResult
            } else {
                repository.addMeal(
                    name = analysis.dishTitle,
                    mealType = mealType,
                    dateKey = dateKey,
                    source = MealSource.FOTO_IA,
                    portionGrams = analysis.totalGrams,
                    calories = analysis.totalCalories,
                    proteinG = analysis.totalProteinG,
                    carbsG = analysis.totalCarbsG,
                    fatG = analysis.totalFatG,
                    fiberG = analysis.totalFiberG,
                    aiNotes = buildNotesFromAnalysis(analysis)
                )
            }

            if (result.isSuccess) {
                _photoState.value = PhotoAnalysisState.Idle
                _snackbarMessage.tryEmit("Añadido a ${mealType.labelEs}")
                onDone()
            } else {
                _snackbarMessage.tryEmit("No se pudo guardar la comida. Inténtalo de nuevo.")
            }
        }
    }

    private fun buildNotesFromAnalysis(analysis: FoodPhotoAnalysis): String {
        val parts = analysis.items.joinToString(", ") {
            "${it.name} (${it.currentGrams.toInt()} g)"
        }
        return listOf(parts, analysis.summaryNote)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .take(400)
    }

    fun lookupBarcode(rawBarcode: String) {
        val current = _barcodeState.value
        if (current is BarcodeScanState.Searching && current.barcode == rawBarcode.trim()) return

        viewModelScope.launch {
            val cleaned = rawBarcode.trim().filter { it.isDigit() }
            _barcodeState.value = BarcodeScanState.Searching(cleaned)
            when (val res = openFoodFactsClient.lookupBarcode(cleaned)) {
                is BarcodeLookupResult.Found -> {
                    _barcodeState.value = BarcodeScanState.Found(res.product)
                }
                is BarcodeLookupResult.NotFound -> {
                    _barcodeState.value = BarcodeScanState.NotFound(res.barcode)
                }
                is BarcodeLookupResult.Error -> {
                    _barcodeState.value = BarcodeScanState.Error(res.message)
                }
            }
        }
    }

    fun resetBarcodeState() {
        _barcodeState.value = BarcodeScanState.Idle
    }

    fun addMealManual(
        name: String,
        brand: String? = null,
        mealType: MealType,
        source: MealSource = MealSource.MANUAL,
        barcode: String? = null,
        portionGrams: Double,
        calories: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double? = null,
        nutriScore: String? = null,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.addMeal(
                name = name,
                brand = brand,
                mealType = mealType,
                dateKey = _selectedDateKey.value,
                source = source,
                barcode = barcode,
                portionGrams = portionGrams,
                calories = calories,
                proteinG = proteinG,
                carbsG = carbsG,
                fatG = fatG,
                fiberG = fiberG,
                nutriScore = nutriScore
            )
            if (res.isSuccess) {
                _snackbarMessage.tryEmit("Guardado en ${mealType.labelEs}")
                onSaved()
            } else {
                _snackbarMessage.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Error al guardar.")
            }
        }
    }

    fun updateMeal(
        mealId: String,
        name: String,
        brand: String?,
        mealType: MealType,
        dateKey: String,
        portionGrams: Double,
        calories: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double?,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.updateMeal(
                mealId = mealId,
                name = name,
                brand = brand,
                mealType = mealType,
                dateKey = dateKey,
                portionGrams = portionGrams,
                calories = calories,
                proteinG = proteinG,
                carbsG = carbsG,
                fatG = fatG,
                fiberG = fiberG
            )
            if (res.isSuccess) {
                _snackbarMessage.tryEmit("Registro actualizado")
                onSaved()
            } else {
                _snackbarMessage.tryEmit("No se pudo actualizar el registro.")
            }
        }
    }

    fun deleteMeal(mealId: String) {
        viewModelScope.launch {
            val res = repository.deleteMeal(mealId)
            if (res.isSuccess) {
                _snackbarMessage.tryEmit("Registro eliminado")
            } else {
                _snackbarMessage.tryEmit("No se pudo eliminar el registro.")
            }
        }
    }

    fun saveGoals(
        displayName: String,
        dailyCalorieGoal: Int,
        proteinGoalG: Int,
        carbsGoalG: Int,
        fatGoalG: Int
    ) {
        viewModelScope.launch {
            val res = repository.saveGoalProfile(
                displayName = displayName,
                dailyCalorieGoal = dailyCalorieGoal,
                proteinGoalG = proteinGoalG,
                carbsGoalG = carbsGoalG,
                fatGoalG = fatGoalG,
                existsAlready = _hasExistingProfile.value
            )
            if (res.isSuccess) {
                _snackbarMessage.tryEmit("Objetivos guardados correctamente")
            } else {
                _snackbarMessage.tryEmit("No se pudieron guardar los objetivos.")
            }
        }
    }

    private companion object {
        const val TAG = "NutritionVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
