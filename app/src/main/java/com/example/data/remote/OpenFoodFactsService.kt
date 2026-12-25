package com.example.data.remote

import com.example.data.model.BarcodeProduct
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@JsonClass(generateAdapter = true)
data class OpenFoodFactsResponse(
    val status: Int? = 0,
    val code: String? = null,
    val product: OpenFoodFactsProduct? = null
)

@JsonClass(generateAdapter = true)
data class OpenFoodFactsProduct(
    @Json(name = "product_name_es") val productNameEs: String? = null,
    @Json(name = "product_name") val productName: String? = null,
    val brands: String? = null,
    val quantity: String? = null,
    @Json(name = "serving_size") val servingSize: String? = null,
    @Json(name = "serving_quantity") val servingQuantity: Double? = null,
    @Json(name = "image_front_small_url") val imageFrontSmallUrl: String? = null,
    @Json(name = "nutriscore_grade") val nutriScoreGrade: String? = null
)

sealed interface BarcodeLookupResult {
    data class Found(val product: BarcodeProduct) : BarcodeLookupResult
    data class NotFound(val barcode: String) : BarcodeLookupResult
    data class Error(val message: String) : BarcodeLookupResult
}

class OpenFoodFactsClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    suspend fun lookupBarcode(rawBarcode: String): BarcodeLookupResult = withContext(Dispatchers.IO) {
        val barcode = rawBarcode.trim().filter { it.isDigit() }
        if (barcode.length < 6 || barcode.length > 18) {
            return@withContext BarcodeLookupResult.Error(
                "Introduce un código de barras válido (entre 6 y 18 dígitos)."
            )
        }

        val url = "https://world.openfoodfacts.org/api/v2/product/$barcode.json" +
            "?fields=product_name,product_name_es,brands,quantity,serving_size," +
            "serving_quantity,image_front_small_url,nutriscore_grade,nutriments"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NutriClara/1.0 (Android; contacto@nutriclara.app)")
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext if (response.code == 404) {
                        BarcodeLookupResult.NotFound(barcode)
                    } else {
                        BarcodeLookupResult.Error(
                            "No pudimos consultar el catálogo (${response.code}). Inténtalo de nuevo."
                        )
                    }
                }

                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext BarcodeLookupResult.NotFound(barcode)
                }

                val json = JSONObject(body)
                if (json.optInt("status", 0) != 1 || !json.has("product")) {
                    return@withContext BarcodeLookupResult.NotFound(barcode)
                }

                val productJson = json.getJSONObject("product")
                val parsed = moshi.adapter(OpenFoodFactsProduct::class.java)
                    .fromJson(productJson.toString())

                val displayName = parsed?.productNameEs?.takeIf { it.isNotBlank() }
                    ?: parsed?.productName?.takeIf { it.isNotBlank() }
                    ?: "Producto $barcode"

                val nutriments = productJson.optJSONObject("nutriments")
                val energyKcal100 = readNutrient(nutriments, "energy-kcal_100g")
                    ?: readNutrient(nutriments, "energy-kcal")
                    ?: readNutrient(nutriments, "energy-kj_100g")?.div(4.184)
                    ?: readNutrient(nutriments, "energy_100g")?.div(4.184)
                    ?: 0.0

                val protein100 = readNutrient(nutriments, "proteins_100g")
                    ?: readNutrient(nutriments, "proteins")
                    ?: 0.0
                val carbs100 = readNutrient(nutriments, "carbohydrates_100g")
                    ?: readNutrient(nutriments, "carbohydrates")
                    ?: 0.0
                val fat100 = readNutrient(nutriments, "fat_100g")
                    ?: readNutrient(nutriments, "fat")
                    ?: 0.0
                val fiber100 = readNutrient(nutriments, "fiber_100g")
                    ?: readNutrient(nutriments, "fiber")

                val servingQty = parsed?.servingQuantity
                    ?.takeIf { it in 1.0..2000.0 }
                    ?: extractGramsFromText(parsed?.servingSize)
                    ?: 100.0

                val cleanScore = parsed?.nutriScoreGrade
                    ?.trim()
                    ?.lowercase()
                    ?.takeIf { it in setOf("a", "b", "c", "d", "e") }

                BarcodeLookupResult.Found(
                    BarcodeProduct(
                        barcode = barcode,
                        name = displayName.trim().take(120),
                        brand = parsed?.brands?.split(",")?.firstOrNull()?.trim()?.take(80)?.ifBlank { null },
                        servingGrams = servingQty,
                        servingLabel = parsed?.servingSize?.takeIf { it.isNotBlank() }
                            ?: parsed?.quantity?.takeIf { it.isNotBlank() },
                        imageUrl = parsed?.imageFrontSmallUrl?.takeIf { it.startsWith("https://") },
                        nutriScore = cleanScore,
                        caloriesPer100g = (energyKcal100.coerceIn(0.0, 1000.0) * 10).roundToInt() / 10.0,
                        proteinPer100g = (protein100.coerceIn(0.0, 100.0) * 10).roundToInt() / 10.0,
                        carbsPer100g = (carbs100.coerceIn(0.0, 100.0) * 10).roundToInt() / 10.0,
                        fatPer100g = (fat100.coerceIn(0.0, 100.0) * 10).roundToInt() / 10.0,
                        fiberPer100g = fiber100?.let { (it.coerceIn(0.0, 100.0) * 10).roundToInt() / 10.0 }
                    )
                )
            }
        } catch (e: Exception) {
            BarcodeLookupResult.Error(
                "Sin conexión o error al buscar el código de barras. Revisa tu red e inténtalo de nuevo."
            )
        }
    }

    private fun readNutrient(nutriments: JSONObject?, key: String): Double? {
        if (nutriments == null || !nutriments.has(key) || nutriments.isNull(key)) return null
        val value = nutriments.optDouble(key, Double.NaN)
        return if (value.isFinite() && value >= 0.0) value else null
    }

    private fun extractGramsFromText(text: String?): Double? {
        if (text.isNullOrBlank()) return null
        val match = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:g|ml)\\b", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()?.takeIf { it in 1.0..2000.0 }
    }
}
