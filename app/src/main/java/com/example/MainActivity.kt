package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.MealEntry
import com.example.data.model.MealSource
import com.example.data.repository.NutritionRepository
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.MealEditorSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ScanMode
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.NutriClaraTheme
import com.example.ui.viewmodel.NutritionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configurar Firebase App Check antes de setContent, ViewModels o llamadas de Firebase
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            NutriClaraTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NutriClaraRoot()
                }
            }
        }
    }
}

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TODAY(R.string.nav_today, Icons.Rounded.Home, Icons.Outlined.Home, "nav_today"),
    SCAN(R.string.nav_scan, Icons.Rounded.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_scan"),
    HISTORY(R.string.nav_history, Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_history"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_settings")
}

@Composable
private fun NutriClaraRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val auth = Firebase.auth
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NutritionViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NutritionViewModel(
                    repository = NutritionRepository(db),
                    currentUserId = currentUserId,
                    displayNameFallback = userDisplayName
                )
            }
        }
    )

    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val mealsUiState by viewModel.mealsState.collectAsStateWithLifecycle()
    val dayMeals by viewModel.selectedDayMeals.collectAsStateWithLifecycle()
    val totals by viewModel.selectedDayTotals.collectAsStateWithLifecycle()
    val goalProfile by viewModel.goalProfileState.collectAsStateWithLifecycle()
    val weeklySummaries by viewModel.weeklySummaries.collectAsStateWithLifecycle()
    val streakDays by viewModel.currentStreakDays.collectAsStateWithLifecycle()
    val photoState by viewModel.photoState.collectAsStateWithLifecycle()
    val barcodeState by viewModel.barcodeState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.TODAY) }
    var activeScanMode by remember { mutableStateOf(ScanMode.PHOTO_AI) }
    var showManualAddSheet by remember { mutableStateOf(false) }
    var editingMeal by remember { mutableStateOf<MealEntry?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Permitir volver a "Hoy" con el botón Atrás del sistema desde pestañas secundarias
    BackHandler(enabled = currentTab != AppTab.TODAY) {
        currentTab = AppTab.TODAY
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentTab == AppTab.TODAY) {
                    FloatingActionButton(
                        onClick = { showManualAddSheet = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_meal")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.manual_add_title)
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        AppTab.TODAY -> TodayScreen(
                            displayName = goalProfile.displayName.ifBlank { userDisplayName },
                            selectedDateKey = selectedDateKey,
                            mealsUiState = mealsUiState,
                            dayMeals = dayMeals,
                            totals = totals,
                            goalProfile = goalProfile,
                            onPreviousDay = { viewModel.shiftSelectedDate(-1) },
                            onNextDay = { viewModel.shiftSelectedDate(1) },
                            onOpenPhotoScan = {
                                activeScanMode = ScanMode.PHOTO_AI
                                currentTab = AppTab.SCAN
                            },
                            onOpenBarcodeScan = {
                                activeScanMode = ScanMode.BARCODE
                                currentTab = AppTab.SCAN
                            },
                            onOpenManualAdd = { showManualAddSheet = true },
                            onEditMeal = { editingMeal = it },
                            onDeleteMeal = { viewModel.deleteMeal(it.id) }
                        )

                        AppTab.SCAN -> ScanScreen(
                            activeMode = activeScanMode,
                            onModeChange = { activeScanMode = it },
                            photoState = photoState,
                            barcodeState = barcodeState,
                            onAnalyzePhoto = { viewModel.analyzeFoodPhoto(it) },
                            onUpdateDetectedItemGrams = { id, grams ->
                                viewModel.updateDetectedItemGrams(id, grams)
                            },
                            onRemoveDetectedItem = { id -> viewModel.removeDetectedItem(id) },
                            onResetPhoto = { viewModel.resetPhotoState() },
                            onSavePhotoAnalysis = { analysis, mealType, separately ->
                                viewModel.savePhotoAnalysisAsMeal(
                                    analysis = analysis,
                                    mealType = mealType,
                                    saveSeparately = separately,
                                    onDone = { currentTab = AppTab.TODAY }
                                )
                            },
                            onLookupBarcode = { viewModel.lookupBarcode(it) },
                            onResetBarcode = { viewModel.resetBarcodeState() },
                            onSaveBarcodeProduct = { product, grams, mealType ->
                                val ratio = grams / 100.0
                                viewModel.addMealManual(
                                    name = product.name,
                                    brand = product.brand,
                                    mealType = mealType,
                                    source = MealSource.CODIGO_BARRAS,
                                    barcode = product.barcode,
                                    portionGrams = grams,
                                    calories = product.caloriesPer100g * ratio,
                                    proteinG = product.proteinPer100g * ratio,
                                    carbsG = product.carbsPer100g * ratio,
                                    fatG = product.fatPer100g * ratio,
                                    fiberG = product.fiberPer100g?.times(ratio),
                                    nutriScore = product.nutriScore,
                                    onSaved = {
                                        viewModel.resetBarcodeState()
                                        currentTab = AppTab.TODAY
                                    }
                                )
                            },
                            onOpenManualFallback = { showManualAddSheet = true }
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            weeklySummaries = weeklySummaries,
                            dailyGoalKcal = goalProfile.calorieGoalInt,
                            streakDays = streakDays,
                            onSelectDate = { dateKey ->
                                viewModel.selectDate(dateKey)
                                currentTab = AppTab.TODAY
                            }
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            userEmail = userEmail,
                            profile = goalProfile,
                            onSaveGoals = { name, cal, prot, carbs, fat ->
                                viewModel.saveGoals(name, cal, prot, carbs, fat)
                            },
                            onSignOut = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showManualAddSheet) {
        MealEditorSheet(
            title = stringResource(R.string.manual_add_title),
            onDismiss = { showManualAddSheet = false },
            onConfirm = { name, brand, mealType, grams, kcal, prot, carbs, fat, fiber ->
                viewModel.addMealManual(
                    name = name,
                    brand = brand,
                    mealType = mealType,
                    portionGrams = grams,
                    calories = kcal,
                    proteinG = prot,
                    carbsG = carbs,
                    fatG = fat,
                    fiberG = fiber,
                    onSaved = { showManualAddSheet = false }
                )
            }
        )
    }

    editingMeal?.let { meal ->
        MealEditorSheet(
            title = stringResource(R.string.manual_edit_title),
            initialMeal = meal,
            onDismiss = { editingMeal = null },
            onConfirm = { name, brand, mealType, grams, kcal, prot, carbs, fat, fiber ->
                viewModel.updateMeal(
                    mealId = meal.id,
                    name = name,
                    brand = brand,
                    mealType = mealType,
                    dateKey = meal.dateKey,
                    portionGrams = grams,
                    calories = kcal,
                    proteinG = prot,
                    carbsG = carbs,
                    fatG = fat,
                    fiberG = fiber,
                    onSaved = { editingMeal = null }
                )
            }
        )
    }
}
