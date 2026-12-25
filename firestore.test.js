const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_nutri_01";
const BOB_UID = "bob_nutri_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMealPayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "Tostada de aguacate y huevo",
    mealType: "DESAYUNO",
    dateKey: "2026-12-25",
    source: "FOTO_IA",
    portionGrams: 185,
    calories: 340.5,
    proteinG: 14.2,
    carbsG: 26.0,
    fatG: 19.8,
    fiberG: 5.4,
    aiNotes: "1 rebanada pan masa madre, medio aguacate, 1 huevo poché.",
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validProfilePayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    displayName: "Elena García",
    dailyCalorieGoal: 2000,
    proteinGoalG: 120,
    carbsGoalG: 230,
    fatGoalG: 65,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Usuario sin autenticar: no puede leer ni escribir comidas ni perfil", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("meals").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("meals")
      .doc("meal_1")
      .set(validMealPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profile")
      .doc("settings")
      .set(validProfilePayload(ALICE_UID))
  );
});

test("Propietario autenticado: crear, leer, actualizar y borrar comida válida", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const mealsRef = aliceDb.collection("users").doc(ALICE_UID).collection("meals");

  await assertSucceeds(mealsRef.doc("meal_1").set(validMealPayload(ALICE_UID)));

  // Consulta alineada con MealRepository.observeMeals()
  await assertSucceeds(mealsRef.get());

  // Actualización parcial preservando createdAt, userId y source
  await assertSucceeds(
    mealsRef.doc("meal_1").update({
      name: "Tostada doble de aguacate",
      portionGrams: 220,
      calories: 410,
      proteinG: 16,
      carbsG: 32,
      fatG: 23.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Rechazar mutación de campos inmutables
  await assertFails(
    mealsRef.doc("meal_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    mealsRef.doc("meal_1").update({
      source: "MANUAL",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Borrado por propietario
  await assertSucceeds(mealsRef.doc("meal_1").delete());
});

test("Aislamiento entre usuarios: Bob no puede leer ni modificar datos de Alice", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("meals")
      .doc("meal_alice")
      .set(validMealPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("profile")
      .doc("settings")
      .set(validProfilePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("meals")
      .doc("meal_alice")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("meals").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("meals")
      .doc("meal_alice")
      .update({
        calories: 0,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profile")
      .doc("settings")
      .get()
  );
});

test("Validación de esquema: rechaza campos fantasma, id redundante, timestamp futuro y rangos inválidos", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const mealsRef = aliceDb.collection("users").doc(ALICE_UID).collection("meals");

  // Campo `id` prohibido cuando Kotlin usa @DocumentId
  await assertFails(
    mealsRef.doc("meal_id_bad").set(validMealPayload(ALICE_UID, { id: "meal_id_bad" }))
  );

  // Campo extra no permitido (shadow update)
  await assertFails(
    mealsRef.doc("meal_ghost").set(validMealPayload(ALICE_UID, { isVerified: true }))
  );

  // Timestamp manipulado en el futuro
  await assertFails(
    mealsRef
      .doc("meal_future")
      .set(validMealPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Enum inválido
  await assertFails(
    mealsRef.doc("meal_enum").set(validMealPayload(ALICE_UID, { mealType: "BRUNCH" }))
  );

  // Formato dateKey inválido
  await assertFails(
    mealsRef.doc("meal_date").set(validMealPayload(ALICE_UID, { dateKey: "25/12/2026" }))
  );

  // Calorías fuera de rango
  await assertFails(
    mealsRef.doc("meal_cal").set(validMealPayload(ALICE_UID, { calories: -10 }))
  );

  // Perfil válido y límites
  const profileRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("profile")
    .doc("settings");
  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(
    profileRef.update({
      dailyCalorieGoal: 2200,
      proteinGoalG: 140,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    profileRef.update({
      dailyCalorieGoal: 300,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
