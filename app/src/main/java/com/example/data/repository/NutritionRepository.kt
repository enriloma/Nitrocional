package com.example.data.repository

import com.example.data.model.MealEntry
import com.example.data.model.MealSource
import com.example.data.model.MealType
import com.example.data.model.UserGoalProfile
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

class NutritionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para guardar tus datos.")

    private fun mealsCollection(uid: String) =
        db.collection("users").document(uid).collection("meals")

    private fun profileDocument(uid: String) =
        db.collection("users").document(uid).collection("profile").document("settings")

    fun observeMeals(userId: String): Flow<List<MealEntry>> = flow {
        val path = "users/$userId/meals"
        emitAll(
            mealsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MealEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeGoalProfile(userId: String): Flow<UserGoalProfile?> = flow {
        val path = "users/$userId/profile/settings"
        emitAll(
            profileDocument(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserGoalProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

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
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/meals"
        return try {
            val uid = requireUserId()
            val docRef = mealsCollection(uid).document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "brand" to brand?.trim()?.take(80)?.ifBlank { null },
                "mealType" to mealType.name,
                "dateKey" to dateKey,
                "source" to source.name,
                "barcode" to barcode?.trim()?.take(40)?.ifBlank { null },
                "portionGrams" to round1(portionGrams.coerceIn(1.0, 10000.0)),
                "calories" to round1(calories.coerceIn(0.0, 15000.0)),
                "proteinG" to round1(proteinG.coerceIn(0.0, 1500.0)),
                "carbsG" to round1(carbsG.coerceIn(0.0, 1500.0)),
                "fatG" to round1(fatG.coerceIn(0.0, 1500.0)),
                "fiberG" to fiberG?.let { round1(it.coerceIn(0.0, 500.0)) },
                "nutriScore" to nutriScore?.trim()?.lowercase()?.take(2)?.ifBlank { null },
                "aiNotes" to aiNotes?.trim()?.take(400)?.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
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
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/meals/$mealId"
        return try {
            val uid = requireUserId()
            val docRef = mealsCollection(uid).document(mealId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "brand" to brand?.trim()?.take(80)?.ifBlank { null },
                "mealType" to mealType.name,
                "dateKey" to dateKey,
                "portionGrams" to round1(portionGrams.coerceIn(1.0, 10000.0)),
                "calories" to round1(calories.coerceIn(0.0, 15000.0)),
                "proteinG" to round1(proteinG.coerceIn(0.0, 1500.0)),
                "carbsG" to round1(carbsG.coerceIn(0.0, 1500.0)),
                "fatG" to round1(fatG.coerceIn(0.0, 1500.0)),
                "fiberG" to fiberG?.let { round1(it.coerceIn(0.0, 500.0)) },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMeal(mealId: String): Result<Unit> {
        if (mealId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador no válido."))
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/meals/$mealId"
        return try {
            val uid = requireUserId()
            val docRef = mealsCollection(uid).document(mealId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveGoalProfile(
        displayName: String,
        dailyCalorieGoal: Int,
        proteinGoalG: Int,
        carbsGoalG: Int,
        fatGoalG: Int,
        existsAlready: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profile/settings"
        return try {
            val uid = requireUserId()
            val docRef = profileDocument(uid)
            docPath = docRef.path
            val safeName = displayName.trim().take(80)
            val safeCal = dailyCalorieGoal.coerceIn(800, 8000)
            val safeProt = proteinGoalG.coerceIn(20, 500)
            val safeCarbs = carbsGoalG.coerceIn(20, 800)
            val safeFat = fatGoalG.coerceIn(15, 300)

            if (existsAlready) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "dailyCalorieGoal" to safeCal,
                        "proteinGoalG" to safeProt,
                        "carbsGoalG" to safeCarbs,
                        "fatGoalG" to safeFat,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "dailyCalorieGoal" to safeCal,
                        "proteinGoalG" to safeProt,
                        "carbsGoalG" to safeCarbs,
                        "fatGoalG" to safeFat,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
