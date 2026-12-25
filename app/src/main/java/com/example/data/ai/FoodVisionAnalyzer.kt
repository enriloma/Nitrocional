package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.DetectedFoodItem
import com.example.data.model.FoodPhotoAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "FoodVisionAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_EDGE_PX = 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FoodVisionAnalyzer {

    private val nutritionSchema = Schema.obj(
        properties = mapOf(
            "dishTitle" to Schema.string(description = "Nombre breve y natural del plato o comida en castellano"),
            "summaryNote" to Schema.string(description = "Resumen nutricional conciso en castellano (1-2 frases, incluye si se estima aceite u otros extras)"),
            "confidence" to Schema.enumeration(
                values = listOf("ALTA", "MEDIA", "BAJA"),
                description = "Nivel de confianza visual de la estimación"
            ),
            "items" to Schema.array(
                description = "Lista de alimentos individuales visibles en la foto",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Nombre del alimento en castellano"),
                        "estimatedGrams" to Schema.double(description = "Peso estimado en gramos o mililitros"),
                        "calories" to Schema.double(description = "Kilocalorías estimadas para esa ración"),
                        "proteinG" to Schema.double(description = "Proteínas en gramos"),
                        "carbsG" to Schema.double(description = "Carbohidratos en gramos"),
                        "fatG" to Schema.double(description = "Grasas en gramos"),
                        "fiberG" to Schema.double(description = "Fibra en gramos")
                    )
                )
            )
        )
    )

    private val systemInstruction = content {
        text(
            "Eres un nutricionista experto de habla hispana. Analiza la foto de comida que envía el usuario " +
                "y devuelve exclusivamente el JSON solicitado en castellano. " +
                "Identifica cada alimento visible por separado, estima con realismo las raciones en gramos o ml " +
                "(teniendo en cuenta el tamaño del plato y los cubiertos si se ven), y calcula sus kilocalorías " +
                "y macronutrientes (proteínas, carbohidratos, grasas y fibra). " +
                "Si la imagen no contiene comida o no se distingue con claridad, devuelve un único elemento vacío " +
                "con dishTitle 'No se detectó comida', confidence 'BAJA' e items vacío []."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = nutritionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeFoodPhoto(sourceBitmap: Bitmap): FoodPhotoAnalysis {
        val scaledBitmap = scaleBitmapSafely(sourceBitmap)
        val prompt = content {
            image(scaledBitmap)
            text(
                "Identifica todos los alimentos visibles en esta fotografía, estima el peso en gramos de cada uno " +
                    "y calcula sus calorías, proteínas, carbohidratos, grasas y fibra. Responde completamente en castellano."
            )
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("El análisis devolvió una respuesta vacía. Intenta hacer otra foto con mejor luz.")
        }

        val root = JSONObject(jsonString)
        val dishTitle = root.optString("dishTitle", "Comida analizada").trim().ifBlank { "Comida analizada" }
        val summaryNote = root.optString("summaryNote", "").trim()
        val confidence = root.optString("confidence", "MEDIA").trim().uppercase()
        val itemsArray = root.optJSONArray("items")

        val detected = mutableListOf<DetectedFoodItem>()
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) continue
                val grams = obj.optDouble("estimatedGrams", 100.0).coerceIn(1.0, 5000.0)
                val calories = obj.optDouble("calories", 0.0).coerceIn(0.0, 10000.0)
                val protein = obj.optDouble("proteinG", 0.0).coerceIn(0.0, 1000.0)
                val carbs = obj.optDouble("carbsG", 0.0).coerceIn(0.0, 1000.0)
                val fat = obj.optDouble("fatG", 0.0).coerceIn(0.0, 1000.0)
                val fiber = obj.optDouble("fiberG", 0.0).coerceIn(0.0, 300.0)
                detected.add(
                    DetectedFoodItem(
                        id = UUID.randomUUID().toString(),
                        name = name.take(120),
                        baseGrams = grams,
                        currentGrams = grams,
                        baseCalories = calories,
                        baseProteinG = protein,
                        baseCarbsG = carbs,
                        baseFatG = fat,
                        baseFiberG = fiber
                    )
                )
            }
        }

        return FoodPhotoAnalysis(
            dishTitle = dishTitle.take(120),
            summaryNote = summaryNote.take(400),
            confidence = confidence,
            items = detected
        )
    }

    private fun scaleBitmapSafely(bitmap: Bitmap): Bitmap {
        val maxEdge = max(bitmap.width, bitmap.height)
        if (maxEdge <= MAX_IMAGE_EDGE_PX) return bitmap
        val ratio = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
        val newWidth = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
