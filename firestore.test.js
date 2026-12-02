const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const STAFF_RW_UID = "staff_rw_uid_002";
const STAFF_RO_UID = "staff_ro_uid_003";
const INTRUDER_UID = "intruder_uid_999";
const WORKSPACE_ID = "ws_admin_001";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

async function seedWorkspaceWithRoles(rolesMap = { [ADMIN_UID]: "ADMIN", [STAFF_RW_UID]: "READ_WRITE", [STAFF_RO_UID]: "READ_ONLY" }) {
  const memberUids = Object.keys(rolesMap);
  const now = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("workspaces").doc(WORKSPACE_ID).set({
      ownerUid: ADMIN_UID,
      ownerEmail: "owner@example.com",
      ownerPhone: "03001234567",
      ownerName: "Israr",
      adminDeviceId: "dev-primary-1",
      businessName: "Israr Business",
      memberUids,
      memberRoles: rolesMap,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("phone_directory").doc("03001234567").set({
      workspaceId: WORKSPACE_ID,
      ownerUid: ADMIN_UID,
      businessName: "Israr Business",
      ownerName: "Israr",
      createdAt: now,
      updatedAt: now,
    });
  });
  return memberUids;
}

test("Unauthenticated user: denied all reads and writes", async () => {
  await seedWorkspaceWithRoles({ [ADMIN_UID]: "ADMIN" });
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("workspaces").doc(WORKSPACE_ID).get());
  await assertFails(unauthDb.collection("phone_directory").doc("03001234567").get());
  await assertFails(unauthDb.collection("workspaces").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertFails(unauthDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").get());
});

test("Main Admin: creates workspace, phone directory, and queries workspaces by memberUids", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).set({
      ownerUid: ADMIN_UID,
      ownerEmail: "owner@example.com",
      ownerPhone: "03001234567",
      ownerName: "Israr",
      adminDeviceId: "dev-primary-1",
      businessName: "Israr Business",
      memberUids: [ADMIN_UID],
      memberRoles: { [ADMIN_UID]: "ADMIN" },
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("workspaces").where("memberUids", "array-contains", ADMIN_UID).get()
  );

  // Unfiltered list query on workspaces must fail
  await assertFails(adminDb.collection("workspaces").get());
});

test("QR Invite & Internet OTP atomic single-use join enforces exact grantedPermission", async () => {
  await seedWorkspaceWithRoles({ [ADMIN_UID]: "ADMIN" });
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const ts = pastDate();

  // Admin creates a READ_ONLY QR invite
  await assertSucceeds(
    adminDb.collection("qr_invites").doc("QR_TOKEN_12345").set({
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      businessName: "Israr Business",
      grantedPermission: "READ_ONLY",
      mode: "QR",
      used: false,
      expiresAtMillis: Date.now() + 600000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Random listing of qr_invites or phone_directory is blocked
  await assertFails(staffDb.collection("qr_invites").get());
  await assertFails(staffDb.collection("phone_directory").get());

  // Staff tries to escalate themselves to READ_WRITE while claiming READ_ONLY invite -> MUST FAIL
  const badBatch = staffDb.batch();
  badBatch.update(staffDb.collection("workspaces").doc(WORKSPACE_ID), {
    memberUids: [ADMIN_UID, STAFF_RO_UID],
    memberRoles: { [ADMIN_UID]: "ADMIN", [STAFF_RO_UID]: "READ_WRITE" },
    activeInviteToken: "QR_TOKEN_12345",
    updatedAt: ts,
  });
  badBatch.update(staffDb.collection("qr_invites").doc("QR_TOKEN_12345"), {
    used: true,
    claimedByUid: STAFF_RO_UID,
    updatedAt: ts,
  });
  await assertFails(badBatch.commit());

  // Staff joins atomically with exact READ_ONLY permission -> SUCCEEDS
  const goodBatch = staffDb.batch();
  goodBatch.update(staffDb.collection("workspaces").doc(WORKSPACE_ID), {
    memberUids: [ADMIN_UID, STAFF_RO_UID],
    memberRoles: { [ADMIN_UID]: "ADMIN", [STAFF_RO_UID]: "READ_ONLY" },
    activeInviteToken: "QR_TOKEN_12345",
    updatedAt: ts,
  });
  goodBatch.update(staffDb.collection("qr_invites").doc("QR_TOKEN_12345"), {
    used: true,
    claimedByUid: STAFF_RO_UID,
    updatedAt: ts,
  });
  await assertSucceeds(goodBatch.commit());
});

test("READ_ONLY device can read business records & audit fields, but CANNOT write, edit, or delete", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const ts = pastDate();

  // Admin writes a Khata transaction with collector attribution
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("khata_transactions").doc("tx_001").set({
      syncId: "tx_001",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      partySyncId: "party_001",
      partyName: "Rashid Mahmood",
      partyType: "CUSTOMER",
      transactionType: "RECEIVED_PAYMENT",
      amount: 1500.0,
      balanceAfter: 1950.0,
      note: "Cash received",
      timestampMillis: Date.now() - 3000,
      createdByDeviceId: "dev-primary-1",
      createdByDeviceName: "Main Phone",
      createdByRole: "Main Admin",
      collectedByLabel: "Main Admin (Israr)",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 3000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // READ_ONLY device can list with memberUids filter
  await assertSucceeds(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("khata_transactions")
      .where("memberUids", "array-contains", STAFF_RO_UID)
      .get()
  );

  // READ_ONLY device CANNOT create a khata entry, product, or expense
  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("expenses").doc("exp_ro").set({
      syncId: "exp_ro",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      amount: 200.0,
      category: "Tea & Refreshment",
      note: "Attempt by read-only",
      timestampMillis: Date.now() - 2000,
      createdByDeviceId: "dev-ro-1",
      createdByDeviceName: "Viewer Phone",
      createdByRole: "Read-Only",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // READ_ONLY device CANNOT soft-delete existing record
  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("khata_transactions").doc("tx_001").update({
      deleted: true,
      deletedByDeviceName: "Viewer Phone",
      deletedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );
});

test("READ_WRITE device can create & soft-delete, CANNOT recover deleted item; ONLY Main Admin can recover or purge", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const ts = pastDate(4000);

  // Linked READ_WRITE device creates a product
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("prod_001").set({
      syncId: "prod_001",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      name: "Dalda Oil 1L",
      category: "Groceries",
      barcode: "8964001001",
      purchasePrice: 480.0,
      salePrice: 540.0,
      stockQuantity: 30,
      lowStockAlert: 5,
      unit: "ltr",
      revision: 1,
      createdByDeviceId: "dev-rw-2",
      createdByDeviceName: "Counter 2 - Ali",
      createdByRole: "Counter Staff",
      createdByUserId: STAFF_RW_UID,
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 4000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Linked READ_WRITE device soft-deletes it (moves to Trash with attribution) -> SUCCEEDS
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("prod_001").update({
      deleted: true,
      revision: 2,
      deletedByDeviceId: "dev-rw-2",
      deletedByDeviceName: "Counter 2 - Ali",
      deletedByRole: "Linked Device (Read & Write)",
      deletedAtMillis: Date.now() - 1500,
      clientUpdatedAtMillis: Date.now() - 1500,
      updatedAt: pastDate(1500),
    })
  );

  // Linked READ_WRITE device tries to RECOVER (deleted: true -> false) -> MUST FAIL
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("prod_001").update({
      deleted: false,
      deletedByDeviceId: "",
      deletedByDeviceName: "",
      deletedByRole: "",
      deletedAtMillis: 0,
      clientUpdatedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(1000),
    })
  );

  // Linked READ_WRITE device tries to hard-delete -> MUST FAIL
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("prod_001").delete()
  );

  // Main Admin RECOVERS the deleted item (deleted: true -> false) -> SUCCEEDS
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("prod_001").update({
      deleted: false,
      revision: 3,
      deletedByDeviceId: "",
      deletedByDeviceName: "",
      deletedByRole: "",
      deletedAtMillis: 0,
      clientUpdatedAtMillis: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );
});

test("Intruder & privilege escalation checks: cannot read workspace, cannot modify device permissions, cannot write future timestamp", async () => {
  await seedWorkspaceWithRoles();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const ts = pastDate();

  // Intruder cannot read workspace, cannot list unfiltered or admin-filtered subcollections, and cannot read docs
  await assertFails(intruderDb.collection("workspaces").doc(WORKSPACE_ID).get());
  await assertFails(intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("parties").get());
  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("parties")
      .where("memberUids", "array-contains", ADMIN_UID).get()
  );
  await assertFails(intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("parties").doc("party_1").get());

  // Secondary device registers its own device metadata, but cannot promote its permissionMode
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("devices").doc("dev_rw_2").set({
      deviceId: "dev_rw_2",
      deviceName: "Counter 2",
      deviceRole: "SECONDARY_DEVICE",
      permissionMode: "READ_WRITE",
      phoneNumber: "03001234567",
      model: "Samsung A54",
      ownerUid: STAFF_RW_UID,
      active: true,
      linkedAtMillis: Date.now() - 1000,
      lastActiveAtMillis: Date.now() - 1000,
      memberUids: [ADMIN_UID, STAFF_RW_UID, STAFF_RO_UID],
      adminUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("devices").doc("dev_rw_2").update({
      permissionMode: "ADMIN",
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp tampering rejected
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("expenses").doc("exp_future").set({
      syncId: "exp_future",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_RW_UID, STAFF_RO_UID],
      businessSyncId: "biz_001",
      amount: 100.0,
      category: "Misc",
      deleted: false,
      clientUpdatedAtMillis: Date.now(),
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("ERP v5 collections: purchases, sale_returns, stock_movements, cash_bank, and immutable audit_logs enforce permissions", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const ts = pastDate();

  // READ_WRITE creates purchase invoice -> SUCCEEDS
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("purchases").doc("pur_001").set({
      syncId: "pur_001",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      invoiceNumber: "PUR-1001",
      supplierName: "Al-Rahim Wholesale",
      grandTotal: 15000.0,
      paidAmount: 10000.0,
      dueAmount: 5000.0,
      paymentMethod: "Cash",
      timestampMillis: Date.now() - 2000,
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // READ_WRITE creates cash_bank_account and internal transfer -> SUCCEEDS
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("cash_bank_accounts").doc("cba_cash_1").set({
      syncId: "cba_cash_1",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      accountName: "Shop Counter Cash",
      accountType: "CASH",
      currentBalance: 12000.0,
      isDefaultAccount: true,
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Audit logs are append-only: create succeeds, update fails even for member
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("audit_logs").doc("aud_001").set({
      syncId: "aud_001",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      actorName: "Counter 2",
      actorRole: "Manager",
      action: "CREATE_PURCHASE",
      recordType: "PURCHASE",
      newValue: "PUR-1001",
      timestampMillis: Date.now() - 1000,
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("audit_logs").doc("aud_001").update({
      action: "TAMPERED",
      updatedAt: pastDate(200),
    })
  );

  // READ_ONLY can read audit_logs scoped by memberUids, cannot write stock_movements
  await assertSucceeds(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("audit_logs")
      .where("memberUids", "array-contains", STAFF_RO_UID)
      .get()
  );

  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("stock_movements").doc("smv_bad").set({
      syncId: "smv_bad",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      productSyncId: "prd_001",
      movementType: "ADJUSTMENT_IN",
      previousQty: 10,
      addedQty: 5,
      deductedQty: 0,
      newQty: 15,
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("App update policy & Cloud Vault backups enforce Main Admin ownership and member isolation", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  // Global app_config/version_policy is readable directly, non-writable by clients, non-listable
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("app_config").doc("version_policy").set({
      minRequiredVersionCode: 4,
      latestVersionCode: 4,
      latestVersionName: "1.3",
      forceUpdate: true,
    });
  });
  await assertSucceeds(unauthDb.collection("app_config").doc("version_policy").get());
  await assertFails(unauthDb.collection("app_config").get());
  await assertFails(
    adminDb.collection("app_config").doc("version_policy").set({ minRequiredVersionCode: 99, forceUpdate: true })
  );

  // Main Admin can publish workspace force-update policy; READ_WRITE staff cannot
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).update({
      minRequiredVersionCode: 4,
      latestVersionCode: 4,
      latestVersionName: "1.3",
      forceUpdate: true,
      updateMessage: "Mandatory update to v1.3",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).update({
      minRequiredVersionCode: 99,
      forceUpdate: true,
      updatedAt: pastDate(200),
    })
  );

  // Cloud Vault Backup: Main Admin writes MASTER snapshot; READ_WRITE writes LINKED_SAVE_ONLY (cannot overwrite MASTER)
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("cloud_backups").doc("master_latest").set({
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      deviceId: "dev-primary-1",
      deviceName: "Main Phone",
      ownerEmail: "owner@gmail.com",
      roleType: "MASTER",
      contentHash: "abc123",
      payloadJson: "{\"app\":\"IPK Bizpro\"}",
      updatedAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("cloud_backups").doc("master_latest").set({
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      deviceId: "dev-counter-2",
      roleType: "MASTER",
      payloadJson: "{\"tampered\":true}",
      updatedAtMillis: Date.now() - 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("cloud_backups").doc("linked_counter_2").set({
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      deviceId: "dev-counter-2",
      deviceName: "Counter 2",
      ownerEmail: "counter@gmail.com",
      roleType: "LINKED_SAVE_ONLY",
      contentHash: "def456",
      payloadJson: "{\"app\":\"IPK Bizpro\"}",
      updatedAtMillis: Date.now() - 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("cloud_backups").doc("linked_ro").set({
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      roleType: "LINKED_SAVE_ONLY",
      payloadJson: "{}",
      updatedAtMillis: Date.now() - 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("pushDoc allow get on non-existent docs & diary_entries security rules work for members and fail for intruders", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();
  const ts = pastDate();

  // Workspace member calling .get() before .set() (resource == null) on new doc IDs must SUCCEED
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("new_prd_check_1").get()
  );
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("new_dry_check_1").get()
  );
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("cloud_backups").doc("master_latest").get()
  );
  await assertSucceeds(
    rwDb.collection("workspaces").doc("nonexistent_ws_99").get()
  );

  // Intruder calling .get() on non-existent subcollection doc in another workspace must FAIL
  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("products").doc("new_prd_check_1").get()
  );
  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("new_dry_check_1").get()
  );

  // diary_entries: READ_WRITE member can create & update; READ_ONLY & Intruder cannot write
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("dry_001").set({
      syncId: "dry_001",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      title: "Collect Cheque",
      content: "Call Rashid at 5 PM",
      category: "RECOVERY",
      partyName: "Rashid Mahmood",
      amount: 5000.0,
      entryTimestamp: Date.now() - 2000,
      reminderTimestamp: Date.now() + 3600000,
      reminderEnabled: true,
      completed: false,
      priority: "HIGH",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("dry_001").update({
      completed: true,
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("dry_ro_bad").set({
      syncId: "dry_ro_bad",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      title: "Blocked",
      category: "NOTE",
      amount: 0.0,
      entryTimestamp: Date.now() - 2000,
      reminderEnabled: false,
      completed: false,
      priority: "NORMAL",
      deleted: false,
      clientUpdatedAtMillis: Date.now() - 2000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("diary_entries").doc("dry_001").get()
  );
});

test("deleted_tombstones enforces Main Admin write/delete authority, member read isolation, and blocks staff/intruder writes", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();
  const ts = pastDate();

  // Main Admin creates a tombstone for a permanently purged party
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("pty_purged_1").set({
      syncId: "pty_purged_1",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      entityType: "PARTY",
      businessSyncId: "biz_001",
      deletedAtMillis: Date.now() - 2000,
      deletedByDeviceId: "dev-primary-1",
      deletedByUserId: ADMIN_UID,
      deletedByUserName: "Israr",
      deletedByGmail: "owner@example.com",
      deletedByDeviceModel: "Pixel",
      summaryLabel: "CUSTOMER: Deleted Test",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Members (READ_WRITE and READ_ONLY) can query tombstones scoped to memberUids
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones")
      .where("memberUids", "array-contains", STAFF_RW_UID)
      .get()
  );
  await assertSucceeds(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones")
      .where("memberUids", "array-contains", STAFF_RO_UID)
      .get()
  );

  // Linked READ_WRITE member CANNOT forge or delete a tombstone
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("pty_forged").set({
      syncId: "pty_forged",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      entityType: "PARTY",
      businessSyncId: "biz_001",
      deletedAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("pty_purged_1").delete()
  );

  // Intruder cannot read or write tombstones
  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("pty_purged_1").get()
  );
  await assertFails(
    intruderDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );

  // Main Admin can delete tombstone if needed
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("pty_purged_1").delete()
  );
});

test("Delegated permanentDeleteUids allows authorized READ_WRITE staff to purge records & write tombstones while blocking unauthorized members", async () => {
  const memberUids = await seedWorkspaceWithRoles();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const rwDb = testEnv.authenticatedContext(STAFF_RW_UID).firestore();
  const roDb = testEnv.authenticatedContext(STAFF_RO_UID).firestore();
  const ts = pastDate();

  // Admin creates an expense and grants permanentDeleteUids to STAFF_RW_UID
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).collection("expenses").doc("exp_purge_1").set({
      syncId: "exp_purge_1",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      businessSyncId: "biz_001",
      amount: 500.0,
      category: "Utilities",
      deleted: true,
      clientUpdatedAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Before permission is granted, READ_WRITE staff cannot write tombstone or hard delete
  await assertFails(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("exp_purge_1").set({
      syncId: "exp_purge_1",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      entityType: "EXPENSE",
      businessSyncId: "biz_001",
      deletedAtMillis: Date.now() - 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin grants permanentDeleteUids to STAFF_RW_UID
  await assertSucceeds(
    adminDb.collection("workspaces").doc(WORKSPACE_ID).update({
      permanentDeleteUids: [STAFF_RW_UID],
      updatedAt: pastDate(400),
    })
  );

  // Now authorized READ_WRITE staff can write tombstone and hard-delete the expense
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("deleted_tombstones").doc("exp_purge_1").set({
      syncId: "exp_purge_1",
      workspaceId: WORKSPACE_ID,
      adminUid: ADMIN_UID,
      memberUids,
      entityType: "EXPENSE",
      businessSyncId: "biz_001",
      deletedAtMillis: Date.now() - 300,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rwDb.collection("workspaces").doc(WORKSPACE_ID).collection("expenses").doc("exp_purge_1").delete()
  );

  // READ_ONLY member still cannot escalate or permanent-delete
  await assertFails(
    roDb.collection("workspaces").doc(WORKSPACE_ID).collection("expenses").doc("exp_purge_1").delete()
  );
});





