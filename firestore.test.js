const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_waida";
const ADMIN_EMAIL = "waidakyaw666@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProductPayload(now = new Date(Date.now() - 5000)) {
  return {
    name: "iPhone 16 Pro Max",
    brand: "Apple",
    price: 1199.0,
    originalPrice: 1299.0,
    stockCount: 15,
    storageSpec: "256GB",
    colorSpec: "Desert Titanium",
    chipsetSpec: "A18 Pro",
    displaySpec: "6.9\" Super Retina XDR",
    cameraSpec: "48MP Triple Pro",
    batterySpec: "4685 mAh",
    description: "Flagship titanium smartphone with ProMotion 120Hz display.",
    imageKey: "img_phone_pro",
    featured: true,
    active: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validOrderPayload(userId, now = new Date(Date.now() - 5000)) {
  return {
    userId,
    customerName: "Alice Lin",
    customerEmail: "alice@example.com",
    shippingAddress: "420 Market St, San Francisco, CA 94105",
    contactPhone: "+1 415 555 0199",
    paymentSummary: "Visa **** 4242",
    items: [
      {
        productId: "prod_1",
        productName: "iPhone 16 Pro Max",
        brand: "Apple",
        unitPrice: 1199.0,
        quantity: 1,
        imageKey: "img_phone_pro",
      },
    ],
    subtotal: 1199.0,
    discountAmount: 0.0,
    totalAmount: 1199.0,
    status: "PLACED",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("products").where("active", "==", true).get());
  await assertFails(unauthDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("promotions").where("active", "==", true).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Products: admin can create, update price/stock, and non-admin cannot tamper with price", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Spoofed unverified email must fail
  await assertFails(spoofAdminDb.collection("products").doc("prod_1").set(validProductPayload()));

  // Verified bootstrapped admin succeeds
  await assertSucceeds(adminDb.collection("products").doc("prod_1").set(validProductPayload()));

  // Admin can update pricing and inventory
  await assertSucceeds(
    adminDb.collection("products").doc("prod_1").update({
      price: 1099.0,
      stockCount: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Client filtered catalog query succeeds; unfiltered query fails for non-admin
  await assertSucceeds(aliceDb.collection("products").where("active", "==", true).get());
  await assertFails(aliceDb.collection("products").get());

  // Non-admin cannot change price
  await assertFails(
    aliceDb.collection("products").doc("prod_1").update({
      price: 1.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-admin checkout can decrement stockCount only
  await assertSucceeds(
    aliceDb.collection("products").doc("prod_1").update({
      stockCount: 24,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-admin cannot inflate stockCount
  await assertFails(
    aliceDb.collection("products").doc("prod_1").update({
      stockCount: 999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profiles, cart, and notifications: strict owner isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("products").doc("prod_1").set(validProductPayload());
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // Alice creates her profile and cart item
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cart").doc("prod_1").set({
      userId: ALICE_UID,
      productId: "prod_1",
      quantity: 2,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "Order Placed",
      body: "Your order is confirmed.",
      type: "ORDER_STATUS",
      orderId: "ord_1",
      read: false,
      createdAt: now,
    })
  );

  // Bob cannot read or write Alice's profile, cart, or notifications
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cart").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notifications").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      read: true,
    })
  );
});

test("Orders: owner creates and queries own orders; admin advances status; cross-user denied", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_1").set(validOrderPayload(ALICE_UID))
  );

  // Query alignment
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());

  // Bob cannot read or update Alice's order
  await assertFails(bobDb.collection("orders").doc("ord_1").get());
  await assertFails(
    bobDb.collection("orders").doc("ord_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot mark her own order SHIPPED
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      status: "SHIPPED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can advance status and attach trackingNumber
  await assertSucceeds(
    adminDb.collection("orders").doc("ord_1").update({
      status: "SHIPPED",
      trackingNumber: "AK-998821",
      statusNote: "Dispatched via Express Courier",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // After SHIPPED, Alice cannot cancel
  await assertFails(
    aliceDb.collection("orders").doc("ord_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Promotions: admin publishes special discount events; clients read active promos", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const promoPayload = {
    title: "Flash Weekend Sale",
    subtitle: "Save 15% on all flagship phones today",
    promoCode: "AKFLASH15",
    discountPercent: 15,
    brandFilter: "All",
    expiresLabel: "Ends Sunday",
    active: true,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin cannot create promotions
  await assertFails(aliceDb.collection("promotions").doc("promo_1").set(promoPayload));

  // Admin creates promotion
  await assertSucceeds(adminDb.collection("promotions").doc("promo_1").set(promoPayload));

  // Client filtered query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("promotions").where("active", "==", true).get());
  await assertFails(aliceDb.collection("promotions").get());
});
