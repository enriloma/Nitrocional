package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MealEntry
import com.example.data.model.MealType
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MealEditorSheet(
    title: String,
    initialMeal: MealEntry? = null,
    defaultMealType: MealType = MealType.suggestForCurrentHour(),
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        brand: String?,
        mealType: MealType,
        portionGrams: Double,
        calories: Double,
        proteinG: Double,
        carbsG: Double,
        fatG: Double,
        fiberG: Double?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initialMeal?.name.orEmpty()) }
    var brand by remember { mutableStateOf(initialMeal?.brand.orEmpty()) }
    var mealType by remember { mutableStateOf(initialMeal?.mealTypeEnum ?: defaultMealType) }
    var portionText by remember {
        mutableStateOf(
            (initialMeal?.portionGrams ?: 100.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
        )
    }
    var caloriesText by remember {
        mutableStateOf(initialMeal?.calories?.roundToInt()?.toString().orEmpty())
    }
    var proteinText by remember {
        mutableStateOf(initialMeal?.proteinG?.let { formatOneDecimal(it) }.orEmpty())
    }
    var carbsText by remember {
        mutableStateOf(initialMeal?.carbsG?.let { formatOneDecimal(it) }.orEmpty())
    }
    var fatText by remember {
        mutableStateOf(initialMeal?.fatG?.let { formatOneDecimal(it) }.orEmpty())
    }
    var fiberText by remember {
        mutableStateOf(initialMeal?.fiberG?.let { formatOneDecimal(it) }.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; validationError = null },
                label = { Text("Nombre del alimento o plato") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meal_name_input")
            )

            OutlinedTextField(
                value = brand,
                onValueChange = { brand = it },
                label = { Text("Marca (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Momento del día",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MealType.entries.forEach { type ->
                    FilterChip(
                        selected = mealType == type,
                        onClick = { mealType = type },
                        label = { Text(type.labelEs) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = portionText,
                    onValueChange = { portionText = it; validationError = null },
                    label = { Text("Cantidad (g/ml)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = caloriesText,
                    onValueChange = { caloriesText = it; validationError = null },
                    label = { Text("Calorías (kcal)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("meal_calories_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = proteinText,
                    onValueChange = { proteinText = it },
                    label = { Text("Prot. (g)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = carbsText,
                    onValueChange = { carbsText = it },
                    label = { Text("Carbs (g)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = fatText,
                    onValueChange = { fatText = it },
                    label = { Text("Grasas (g)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = fiberText,
                onValueChange = { fiberText = it },
                label = { Text("Fibra (g, opcional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val parsedPortion = portionText.replace(",", ".").toDoubleOrNull()
                        val parsedCalories = caloriesText.replace(",", ".").toDoubleOrNull()
                        when {
                            trimmedName.isBlank() ->
                                validationError = "Escribe el nombre del alimento."
                            parsedPortion == null || parsedPortion < 1.0 ->
                                validationError = "Indica una cantidad válida en gramos o ml."
                            parsedCalories == null || parsedCalories < 0.0 ->
                                validationError = "Indica las calorías totales."
                            else -> onConfirm(
                                trimmedName,
                                brand.trim().ifBlank { null },
                                mealType,
                                parsedPortion.coerceIn(1.0, 10000.0),
                                parsedCalories.coerceIn(0.0, 15000.0),
                                (proteinText.replace(",", ".").toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1500.0),
                                (carbsText.replace(",", ".").toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1500.0),
                                (fatText.replace(",", ".").toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1500.0),
                                fiberText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 500.0)
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("save_meal_button")
                ) {
                    Text("Guardar")
                }
            }
        }
    }
}

private fun formatOneDecimal(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}
