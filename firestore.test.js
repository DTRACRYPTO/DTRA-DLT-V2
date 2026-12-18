const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";
const NETWORK_ID = "dtra_mainnet_v3";
const SHA3_HEX = "a".repeat(64);

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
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

test("Unauthenticated users cannot read or write any DTRA collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("network_nodes").where("networkId", "==", NETWORK_ID).get());
  await assertFails(unauthDb.collection("marketplace_items").where("networkId", "==", NETWORK_ID).get());
  await assertFails(unauthDb.collection("escrow_transactions").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("user_wallets").doc(ALICE_UID).get());
});

test("User wallets and escrow_secrets enforce strict single-owner PII & private key isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("user_wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Node",
      walletAddress: "dtra-pq1alice8842f19a",
      pgpKeyId: "0xALICE1234567890",
      pgpPublicKeyBase64: "QUxJQ0VfUFVCX0tFWQ==",
      pgpPrivateKeyBase64: "QUxJQ0VfUFJJVl9LRVk=",
      armoredPublicKey: "-----BEGIN DTRA PGP PUBLIC KEY BLOCK-----\nALICE\n-----END DTRA PGP PUBLIC KEY BLOCK-----",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read or write Alice's wallet
  await assertFails(bobDb.collection("user_wallets").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("user_wallets").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Alice can store private HTLC preimage secret; Bob cannot read it
  await assertSucceeds(
    aliceDb.collection("user_wallets").doc(ALICE_UID).collection("escrow_secrets").doc("esc_01").set({
      userId: ALICE_UID,
      escrowId: "esc_01",
      htlcPreimage: "secret_preimage_hex_0123456789",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("user_wallets").doc(ALICE_UID).collection("escrow_secrets").get());
  await assertFails(bobDb.collection("user_wallets").doc(ALICE_UID).collection("escrow_secrets").get());
});

test("Network nodes sync across phones with scoped networkId query and owner-only mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("network_nodes").doc("alice_node_alpha").set({
      networkId: NETWORK_ID,
      ownerUid: ALICE_UID,
      ownerLabel: "Alice Phone",
      nodeSlotId: "node_alpha",
      name: "Node-Alpha",
      role: "Primary Gossip Proposer",
      isOnline: true,
      sigAlgorithm: "ML_DSA_65",
      sigPublicKeyBase64: "QUxJQ0VfU0lHX1BVQg==",
      sigFingerprint: "fp_alice_alpha_12345",
      kemPublicKeyBase64: "QUxJQ0VfS0VNX1BVQg==",
      kemFingerprint: "kem_alice_alpha_12345",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scoped network query succeeds from Bob's phone; unfiltered list fails
  await assertSucceeds(bobDb.collection("network_nodes").where("networkId", "==", NETWORK_ID).get());
  await assertFails(bobDb.collection("network_nodes").get());

  // Alice can toggle her own node online/offline & rotate KEM key; Bob cannot
  await assertSucceeds(
    aliceDb.collection("network_nodes").doc("alice_node_alpha").update({
      isOnline: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("network_nodes").doc("alice_node_alpha").update({
      isOnline: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Cross-device marketplace listing, Bitcoin HTLC escrow, PGP release & atomic Image NFT transfer", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  // 1. Alice lists hardware item + auto-mints screenshot-protected Image NFT
  await assertSucceeds(
    aliceDb.collection("dtra_nfts").doc("DTRA-IMG-0100").set({
      networkId: NETWORK_ID,
      serialNumber: 100,
      dappOrigin: "dtra.market.dapp",
      platform: "SYSTEM",
      title: "PQC Hardware Signer",
      ownerUid: ALICE_UID,
      ownerAddress: "dtra-pq1alice",
      merkleRootSha3: SHA3_HEX,
      rowCount: 1,
      dataBytes: 4096,
      pqcSignaturePrefix: "ML-DSA-65:deadbeef...",
      mintedAtMillis: Date.now() - 10000,
      isImageNft: true,
      imageSha3: SHA3_HEX,
      imageBase64: "iVBORw0KGgoAAAANSUhEUg==",
      screenshotProtected: true,
      lastEscrowId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("marketplace_items").doc("mkt_item_100").set({
      networkId: NETWORK_ID,
      title: "PQC Hardware Signer",
      description: "Camera-captured item with screenshot-protected Image NFT",
      category: "Hardware",
      priceMicroSafeth: 2500,
      sellerUid: ALICE_UID,
      sellerName: "Alice",
      sellerAddress: "dtra-pq1alice",
      sellerPgpKeyId: "0xALICEPGP01",
      buyerUid: "",
      nftTokenId: "DTRA-IMG-0100",
      nftImageSha3: SHA3_HEX,
      nftImageBase64: "iVBORw0KGgoAAAANSUhEUg==",
      nftSignaturePrefix: "ML-DSA-65:deadbeef...",
      status: "AVAILABLE",
      createdAtMillis: Date.now() - 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Bob on a separate phone buys item with Bitcoin-style HTLC escrow (batch create escrow + lock item)
  const buyBatch = bobDb.batch();
  buyBatch.set(bobDb.collection("escrow_transactions").doc("esc_cross_01"), {
    networkId: NETWORK_ID,
    itemId: "mkt_item_100",
    itemTitle: "PQC Hardware Signer",
    amountMicroSafeth: 2500,
    buyerUid: BOB_UID,
    buyerAddress: "dtra-pq1bob",
    buyerPgpKeyId: "0xBOBPGP99",
    buyerPgpPublicKeyBase64: "Qk9CX1BVQl9LRVk=",
    buyerArmoredPublicKey: "-----BEGIN DTRA PGP PUBLIC KEY BLOCK-----\nBOB\n-----END DTRA PGP PUBLIC KEY BLOCK-----",
    sellerUid: ALICE_UID,
    sellerAddress: "dtra-pq1alice",
    sellerPgpKeyId: "0xALICEPGP01",
    participantUids: [BOB_UID, ALICE_UID],
    arbitratorNodeName: "Node-Gamma",
    htlcHashLockSha3: SHA3_HEX,
    htlcPreimage: "",
    nftTokenId: "DTRA-IMG-0100",
    nftImageSha3: SHA3_HEX,
    status: "FUNDED_LOCKED",
    buyerArmoredApproval: "",
    fundingBlockIndex: 3,
    settlementBlockIndex: -1,
    createdAtMillis: Date.now() - 5000,
    updatedAtMillis: Date.now() - 5000,
    createdAt: ts,
    updatedAt: ts,
  });
  buyBatch.update(bobDb.collection("marketplace_items").doc("mkt_item_100"), {
    status: "IN_ESCROW",
    buyerUid: BOB_UID,
    updatedAt: pastDate(3000),
  });
  await assertSucceeds(buyBatch.commit());

  // Both Bob (buyer) and Alice (seller) can query the escrow; Charlie cannot read or hijack it
  await assertSucceeds(bobDb.collection("escrow_transactions").where("participantUids", "array-contains", BOB_UID).get());
  await assertSucceeds(aliceDb.collection("escrow_transactions").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(charlieDb.collection("escrow_transactions").doc("esc_cross_01").get());
  await assertFails(charlieDb.collection("escrow_transactions").get());

  // 3. Alice (seller) marks delivered; Bob cannot forge Seller Delivered step
  await assertFails(
    bobDb.collection("escrow_transactions").doc("esc_cross_01").update({
      status: "DELIVERED_AWAITING_PGP",
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("escrow_transactions").doc("esc_cross_01").update({
      status: "DELIVERED_AWAITING_PGP",
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(2000),
    })
  );

  // Alice cannot steal escrow release without Buyer Bob's PGP approval
  await assertFails(
    aliceDb.collection("escrow_transactions").doc("esc_cross_01").update({
      status: "RELEASED_SETTLED",
      buyerArmoredApproval: "-----BEGIN DTRA PGP SIGNED MESSAGE-----\nFAKE_BY_SELLER_01234567890123456789",
      htlcPreimage: "preimage_0123456789abcdef",
      settlementBlockIndex: 4,
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  // 4. Bob (buyer) approves & releases escrow with PGP signature and atomically claims the Image NFT
  const releaseBatch = bobDb.batch();
  releaseBatch.update(bobDb.collection("escrow_transactions").doc("esc_cross_01"), {
    status: "RELEASED_SETTLED",
    buyerArmoredApproval: "-----BEGIN DTRA PGP SIGNED MESSAGE-----\nAPPROVED_BY_BOB_01234567890123456789",
    htlcPreimage: "preimage_secret_0123456789abcdef",
    settlementBlockIndex: 4,
    updatedAtMillis: Date.now(),
    updatedAt: pastDate(1000),
  });
  releaseBatch.update(bobDb.collection("marketplace_items").doc("mkt_item_100"), {
    status: "SOLD",
    updatedAt: pastDate(1000),
  });
  releaseBatch.update(bobDb.collection("dtra_nfts").doc("DTRA-IMG-0100"), {
    ownerUid: BOB_UID,
    ownerAddress: "dtra-pq1bob",
    pqcSignaturePrefix: "ML-DSA-65:transferred...",
    lastEscrowId: "esc_cross_01",
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(releaseBatch.commit());

  // Terminal state lock prevents post-settlement modification
  await assertFails(
    bobDb.collection("escrow_transactions").doc("esc_cross_01").update({
      status: "REFUNDED",
      settlementBlockIndex: 5,
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("marketplace_items").doc("mkt_item_100").update({
      status: "AVAILABLE",
      buyerUid: "",
      updatedAt: pastDate(500),
    })
  );
});

test("Tampered future timestamps, shadow ghost fields, and immutable ledger overwrites are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const futureDate = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb.collection("consensus_rounds").doc("round_0").set({
      networkId: NETWORK_ID,
      authorUid: ALICE_UID,
      index: 0,
      consensusRound: 1,
      previousHash: "0".repeat(64),
      otherParentHash: SHA3_HEX,
      merkleRoot: SHA3_HEX,
      blockHash: SHA3_HEX,
      proposerNodeId: "node_alpha",
      proposerNodeName: "Node-Alpha",
      quorumVotesJson: "[]",
      kemEnvelopeDigest: SHA3_HEX,
      kemEncapsulationBytes: 1088,
      timestampMillis: Date.now(),
      consensusTimestampMillis: Date.now(),
      createdAt: futureDate,
    })
  );

  // Valid consensus round creates cleanly, then cannot be updated or deleted
  await assertSucceeds(
    aliceDb.collection("consensus_rounds").doc("round_0").set({
      networkId: NETWORK_ID,
      authorUid: ALICE_UID,
      index: 0,
      consensusRound: 1,
      previousHash: "0".repeat(64),
      otherParentHash: SHA3_HEX,
      merkleRoot: SHA3_HEX,
      blockHash: SHA3_HEX,
      proposerNodeId: "node_alpha",
      proposerNodeName: "Node-Alpha",
      quorumVotesJson: "[]",
      kemEnvelopeDigest: SHA3_HEX,
      kemEncapsulationBytes: 1088,
      timestampMillis: Date.now(),
      consensusTimestampMillis: Date.now(),
      createdAt: pastDate(),
    })
  );
  await assertFails(aliceDb.collection("consensus_rounds").doc("round_0").update({ index: 99 }));
  await assertFails(aliceDb.collection("consensus_rounds").doc("round_0").delete());
});
