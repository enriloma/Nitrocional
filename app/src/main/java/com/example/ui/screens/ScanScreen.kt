package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BarcodeProduct
import com.example.data.model.DetectedFoodItem
import com.example.data.model.FoodPhotoAnalysis
import com.example.data.model.MealSource
import com.example.data.model.MealType
import com.example.ui.components.NutriScoreBadge
import com.example.ui.theme.MedBlue
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.Terracotta
import com.example.ui.viewmodel.BarcodeScanState
import com.example.ui.viewmodel.PhotoAnalysisState
import kotlin.math.roundToInt

enum class ScanMode {
    PHOTO_AI,
    BARCODE
}

@Composable
fun ScanScreen(
    activeMode: ScanMode,
    onModeChange: (ScanMode) -> Unit,
    photoState: PhotoAnalysisState,
    barcodeState: BarcodeScanState,
    onAnalyzePhoto: (Bitmap) -> Unit,
    onUpdateDetectedItemGrams: (String, Double) -> Unit,
    onRemoveDetectedItem: (String) -> Unit,
    onResetPhoto: () -> Unit,
    onSavePhotoAnalysis: (FoodPhotoAnalysis, MealType, Boolean) -> Unit,
    onLookupBarcode: (String) -> Unit,
    onResetBarcode: () -> Unit,
    onSaveBarcodeProduct: (BarcodeProduct, Double, MealType) -> Unit,
    onOpenManualFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingTakePhoto by remember { mutableStateOf(false) }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            onAnalyzePhoto(bitmap)
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            decodeBitmapFromUri(context, uri)?.let(onAnalyzePhoto)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted && pendingTakePhoto) {
            pendingTakePhoto = false
            takePhotoLauncher.launch(null)
        } else {
            pendingTakePhoto = false
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "scan_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.scan_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Analiza un plato con tu cámara o escanea un envase",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "mode_selector") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = activeMode == ScanMode.PHOTO_AI,
                        onClick = { onModeChange(ScanMode.PHOTO_AI) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("tab_photo_ai")
                    ) {
                        Text(stringResource(R.string.scan_tab_photo))
                    }
                    SegmentedButton(
                        selected = activeMode == ScanMode.BARCODE,
                        onClick = { onModeChange(ScanMode.BARCODE) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("tab_barcode")
                    ) {
                        Text(stringResource(R.string.scan_tab_barcode))
                    }
                }
            }

            if (activeMode == ScanMode.PHOTO_AI) {
                item(key = "photo_ai_section") {
                    PhotoAiSection(
                        state = photoState,
                        onTakePhoto = {
                            if (hasCameraPermission) {
                                takePhotoLauncher.launch(null)
                            } else {
                                pendingTakePhoto = true
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onPickGallery = {
                            pickMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onUpdateItemGrams = onUpdateDetectedItemGrams,
                        onRemoveItem = onRemoveDetectedItem,
                        onReset = onResetPhoto,
                        onSave = onSavePhotoAnalysis
                    )
                }
            } else {
                item(key = "barcode_section") {
                    BarcodeSection(
                        state = barcodeState,
                        hasCameraPermission = hasCameraPermission,
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        onLookupBarcode = onLookupBarcode,
                        onReset = onResetBarcode,
                        onSaveProduct = onSaveBarcodeProduct,
                        onOpenManualFallback = onOpenManualFallback
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoAiSection(
    state: PhotoAnalysisState,
    onTakePhoto: () -> Unit,
    onPickGallery: () -> Unit,
    onUpdateItemGrams: (String, Double) -> Unit,
    onRemoveItem: (String) -> Unit,
    onReset: () -> Unit,
    onSave: (FoodPhotoAnalysis, MealType, Boolean) -> Unit
) {
    when (state) {
        is PhotoAnalysisState.Idle -> {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = "Haz una foto a tu plato",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Nuestra IA identifica los ingredientes visibles, estima las cantidades en gramos y calcula calorías, proteínas, carbohidratos y grasas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onTakePhoto,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("take_food_photo_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.scan_take_photo))
                    }

                    OutlinedButton(
                        onClick = onPickGallery,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pick_food_gallery_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.scan_pick_gallery))
                    }
                }
            }
        }

        is PhotoAnalysisState.Analyzing -> {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = stringResource(R.string.scan_analyzing),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Identificando alimentos y estimando raciones",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        is PhotoAnalysisState.Error -> {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "No pudimos analizar la foto",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onTakePhoto) {
                            Text("Reintentar foto")
                        }
                        TextButton(onClick = onReset) {
                            Text("Volver", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        is PhotoAnalysisState.Ready -> {
            var selectedMealType by remember { mutableStateOf(MealType.suggestForCurrentHour()) }
            var saveSeparately by remember { mutableStateOf(false) }
            val analysis = state.analysis

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Image(
                        bitmap = state.bitmap.asImageBitmap(),
                        contentDescription = "Foto de la comida analizada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = "Confianza ${analysis.confidence.lowercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Tarjeta de resumen total
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = analysis.dishTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (analysis.summaryNote.isNotBlank()) {
                            Text(
                                text = analysis.summaryNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            NutritionMiniStat("Calorías", "${analysis.totalCalories.roundToInt()} kcal", MaterialTheme.colorScheme.primary)
                            NutritionMiniStat("Proteínas", "${analysis.totalProteinG.roundToInt()} g", MedBlue)
                            NutritionMiniStat("Carbs", "${analysis.totalCarbsG.roundToInt()} g", Terracotta)
                            NutritionMiniStat("Grasas", "${analysis.totalFatG.roundToInt()} g", SaffronAmber)
                        }
                    }
                }

                Text(
                    text = "Ingredientes detectados (ajusta los gramos)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )

                analysis.items.forEach { item ->
                    DetectedItemCard(
                        item = item,
                        onDecrease = { onUpdateItemGrams(item.id, item.currentGrams - 20.0) },
                        onIncrease = { onUpdateItemGrams(item.id, item.currentGrams + 20.0) },
                        onRemove = { onRemoveItem(item.id) }
                    )
                }

                // Selector de comida y guardado
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Guardar en",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MealType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedMealType == type,
                                    onClick = { selectedMealType = type },
                                    label = { Text(type.labelEs) }
                                )
                            }
                        }

                        if (analysis.items.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Guardar cada ingrediente por separado",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = saveSeparately,
                                    onCheckedChange = { saveSeparately = it }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onSave(analysis, selectedMealType, saveSeparately) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_photo_analysis_button")
                ) {
                    Text("${stringResource(R.string.scan_save_to_diary)} (${analysis.totalCalories.roundToInt()} kcal)")
                }

                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.scan_retry))
                }
            }
        }
    }
}

@Composable
private fun DetectedItemCard(
    item: DetectedFoodItem,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${item.calories.roundToInt()} kcal · P ${item.proteinG.roundToInt()}g · C ${item.carbsG.roundToInt()}g · G ${item.fatG.roundToInt()}g",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Quitar ${item.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onDecrease) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Reducir cantidad",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${item.currentGrams.roundToInt()} g",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                IconButton(onClick = onIncrease) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Aumentar cantidad",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarcodeSection(
    state: BarcodeScanState,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onLookupBarcode: (String) -> Unit,
    onReset: () -> Unit,
    onSaveProduct: (BarcodeProduct, Double, MealType) -> Unit,
    onOpenManualFallback: () -> Unit
) {
    var manualCode by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Visor de cámara o solicitud de permiso
        if (state is BarcodeScanState.Idle || state is BarcodeScanState.Searching) {
            if (hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                ) {
                    BarcodeCameraView(
                        scanningActive = state is BarcodeScanState.Idle,
                        onBarcodeDetected = { code ->
                            manualCode = code
                            onLookupBarcode(code)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.scan_camera_permission_title),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.scan_camera_permission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequestPermission,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("grant_camera_permission_button")
                        ) {
                            Text(stringResource(R.string.scan_camera_permission_button))
                        }
                    }
                }
            }
        }

        // Búsqueda manual de código de barras
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = manualCode,
                onValueChange = { manualCode = it.filter { ch -> ch.isDigit() } },
                label = { Text(stringResource(R.string.scan_manual_barcode_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { if (manualCode.isNotBlank()) onLookupBarcode(manualCode) }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_barcode_input")
            )
            Button(
                onClick = { if (manualCode.isNotBlank()) onLookupBarcode(manualCode) },
                enabled = manualCode.length >= 6 && state !is BarcodeScanState.Searching,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(54.dp)
                    .testTag("search_barcode_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.scan_manual_barcode_search))
            }
        }

        when (state) {
            is BarcodeScanState.Idle -> {
                Text(
                    text = "Consulta en tiempo real en la base abierta de Open Food Facts. Funciona con productos de supermercado españoles y europeos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is BarcodeScanState.Searching -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = "${stringResource(R.string.scan_searching_barcode)} (${state.barcode})",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            is BarcodeScanState.NotFound -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Producto no encontrado (${state.barcode})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Puedes añadir sus valores nutricionales manualmente o volver a escanear.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onOpenManualFallback) {
                                Text("Añadir manual")
                            }
                            TextButton(onClick = onReset) {
                                Text("Escanear otro", color = MaterialTheme.colorScheme.onTertiaryContainer)
                            }
                        }
                    }
                }
            }
            is BarcodeScanState.Error -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = onReset) {
                            Text("Reintentar", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }
            is BarcodeScanState.Found -> {
                val product = state.product
                var grams by remember(product.barcode) { mutableStateOf(product.servingGrams) }
                var selectedMealType by remember(product.barcode) {
                    mutableStateOf(MealType.suggestForCurrentHour())
                }
                val factor = grams / 100.0
                val calcKcal = product.caloriesPer100g * factor
                val calcProt = product.proteinPer100g * factor
                val calcCarbs = product.carbsPer100g * factor
                val calcFat = product.fatPer100g * factor

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!product.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = product.imageUrl,
                                    contentDescription = product.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    product.nutriScore?.let { NutriScoreBadge(it) }
                                }
                                Text(
                                    text = listOfNotNull(product.brand, product.servingLabel, product.barcode)
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            NutritionMiniStat("Calorías", "${calcKcal.roundToInt()} kcal", MaterialTheme.colorScheme.primary)
                            NutritionMiniStat("Prot.", "${calcProt.roundToInt()} g", MedBlue)
                            NutritionMiniStat("Carbs", "${calcCarbs.roundToInt()} g", Terracotta)
                            NutritionMiniStat("Grasas", "${calcFat.roundToInt()} g", SaffronAmber)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ración (${grams.roundToInt()} g/ml)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { grams = (grams - 25.0).coerceAtLeast(10.0) }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Menos gramos")
                                }
                                IconButton(onClick = { grams = (grams + 25.0).coerceAtMost(2000.0) }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Más gramos")
                                }
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30.0, 50.0, 100.0, 150.0, 200.0, 250.0).forEach { preset ->
                                FilterChip(
                                    selected = (grams - preset).let { it > -0.5 && it < 0.5 },
                                    onClick = { grams = preset },
                                    label = { Text("${preset.toInt()} g") }
                                )
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MealType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedMealType == type,
                                    onClick = { selectedMealType = type },
                                    label = { Text(type.labelEs) }
                                )
                            }
                        }

                        Button(
                            onClick = { onSaveProduct(product, grams, selectedMealType) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("save_barcode_product_button")
                        ) {
                            Text("${stringResource(R.string.scan_save_to_diary)} (${calcKcal.roundToInt()} kcal)")
                        }

                        OutlinedButton(
                            onClick = onReset,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Escanear otro producto")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NutritionMiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val maxEdge = maxOf(info.size.width, info.size.height)
            if (maxEdge > 1280) {
                val factor = maxEdge / 1024f
                decoder.setTargetSize(
                    (info.size.width / factor).roundToInt().coerceAtLeast(1),
                    (info.size.height / factor).roundToInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }
} catch (_: Exception) {
    null
}
