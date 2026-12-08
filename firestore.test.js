const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_01";
const ADMIN_EMAIL = "smpnegeri3ponggok@gmail.com";
const WALI_UID = "wali_uid_01";
const WALI_EMAIL = "wali7a@school.id";
const BK_UID = "bk_uid_01";
const BK_EMAIL = "gurubk@school.id";
const SISWA_UID = "siswa_uid_01";
const SISWA_EMAIL = "andi7a@school.id";
const OTHER_SISWA_UID = "siswa_uid_02";
const OTHER_SISWA_EMAIL = "budi7b@school.id";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function verifiedCtx(uid, email) {
  return testEnv.authenticatedContext(uid, { email, email_verified: true }).firestore();
}

function unverifiedCtx(uid, email) {
  return testEnv.authenticatedContext(uid, { email, email_verified: false }).firestore();
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated and unverified email users are blocked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("school_config").doc("main").get());
  await assertFails(unauthDb.collection("accounts").get());

  const spoofDb = unverifiedCtx("spoof_1", ADMIN_EMAIL);
  await assertFails(spoofDb.collection("accounts").get());
});

test("Admin can initialize school_config and create/update accounts; Siswa cannot create accounts", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  const studentPayload = {
    fullName: "Andi Pratama",
    username: "andi7a",
    email: SISWA_EMAIL,
    role: "SISWA",
    identityNumber: "0081234567",
    className: "7A",
    religion: "Islam",
    gender: "Laki-laki",
    faceEnrolled: true,
    faceEmbedding: [0.12, 0.34, 0.56],
    facePhotoBase64: "abc123",
    faceUpdatedAt: now,
    active: true,
    waliKelasEmail: WALI_EMAIL,
    bkEmails: [BK_EMAIL],
    adminEmails: [ADMIN_EMAIL],
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(adminDb.collection("accounts").doc("stu_andi").set(studentPayload));
  await assertFails(siswaDb.collection("accounts").doc("stu_hacker").set({ ...studentPayload, createdByUid: SISWA_UID }));
});

test("Role-scoped queries: Siswa sees own account, Wali Kelas sees class, Guru BK sees all", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("accounts").doc("stu_andi").set({
      fullName: "Andi Pratama",
      email: SISWA_EMAIL,
      role: "SISWA",
      identityNumber: "001",
      className: "7A",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const otherSiswaDb = verifiedCtx(OTHER_SISWA_UID, OTHER_SISWA_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);

  await assertSucceeds(siswaDb.collection("accounts").where("email", "==", SISWA_EMAIL).get());
  await assertFails(otherSiswaDb.collection("accounts").doc("stu_andi").get());
  await assertSucceeds(waliDb.collection("accounts").where("waliKelasEmail", "==", WALI_EMAIL).get());
  await assertSucceeds(bkDb.collection("accounts").where("bkEmails", "array-contains", BK_EMAIL).get());
  await assertFails(siswaDb.collection("accounts").get());
});

test("Attendance can only be created by Admin, never by Siswa", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 2000);

  const attPayload = {
    studentAccountId: "stu_andi",
    studentName: "Andi Pratama",
    studentEmail: SISWA_EMAIL,
    studentNisn: "001",
    className: "7A",
    dateKey: "2026-11-29",
    monthKey: "2026-11",
    status: "HADIR",
    checkInTimeWib: "06:50",
    checkOutTimeWib: "",
    faceMatchScore: 0.91,
    latitude: -8.0123,
    longitude: 112.1234,
    distanceMeters: 15.0,
    withinRadius: true,
    recordedByUid: ADMIN_UID,
    recordedByName: "Admin Sekolah",
    notes: "Datang (Tepat Waktu): Presensi wajah valid",
    waliKelasEmail: WALI_EMAIL,
    bkEmails: [BK_EMAIL],
    adminEmails: [ADMIN_EMAIL],
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(adminDb.collection("attendance_records").doc("att_andi_2026-11-29").set(attPayload));
  // Admin can record Pulang on the same daily document while preserving checkInTimeWib
  await assertSucceeds(
    adminDb.collection("attendance_records").doc("att_andi_2026-11-29").update({
      checkInTimeWib: "06:50",
      checkOutTimeWib: "14:05",
      notes: "Datang (Tepat Waktu): Presensi wajah valid | Pulang (Sesuai Jadwal): Presensi wajah",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(siswaDb.collection("attendance_records").doc("att_andi_fake").set({ ...attPayload, recordedByUid: SISWA_UID }));
  await assertFails(
    siswaDb.collection("attendance_records").doc("att_andi_2026-11-29").update({
      checkOutTimeWib: "15:00",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Siswa can submit G7KAIH log & Leave Request; Wali Kelas can approve Leave Request once", async () => {
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    siswaDb.collection("g7kaih_logs").doc("g7_andi_2026-11-29").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      className: "7A",
      religion: "Islam",
      dateKey: "2026-11-29",
      monthKey: "2026-11",
      wakeUpDone: true,
      wakeUpTimeWib: "04:20",
      wakeUpOnTime: true,
      worshipDone: true,
      worshipSubuhTime: "04:25",
      worshipSubuhOnTime: true,
      worshipDzuhurTime: "",
      worshipDzuhurOnTime: false,
      worshipAsharTime: "",
      worshipAsharOnTime: false,
      worshipMaghribTime: "",
      worshipMaghribOnTime: false,
      worshipIsyaTime: "",
      worshipIsyaOnTime: false,
      worshipGeneralTime: "",
      worshipGeneralNote: "",
      exerciseDone: true,
      exerciseType: "Jogging",
      exerciseTimeWib: "05:30",
      mealBreakfastDone: true,
      mealLunchDone: false,
      mealDinnerDone: false,
      mealMenuNote: "Nasi, telur, sayur",
      studyDone: false,
      studyTimeWib: "",
      studySubject: "",
      studyOnTime: false,
      communityDone: false,
      communityActivity: "",
      communityPhotoBase64: "",
      communityTimeWib: "",
      sleepDone: false,
      sleepTimeWib: "",
      sleepOnTime: false,
      completedCount: 3,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    siswaDb.collection("leave_requests").doc("req_andi_1").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      className: "7A",
      leaveType: "SAKIT",
      startDate: "2026-11-29",
      endDate: "2026-11-29",
      reason: "Demam tinggi sejak tadi malam",
      status: "MENUNGGU",
      reviewedByName: "",
      reviewNote: "",
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: SISWA_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    waliDb.collection("leave_requests").doc("req_andi_1").update({
      status: "DISETUJUI",
      reviewedByName: "Wali Kelas 7A",
      reviewNote: "Semoga lekas sembuh",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: Wali Kelas cannot change after DISETUJUI
  await assertFails(
    waliDb.collection("leave_requests").doc("req_andi_1").update({
      status: "DITOLAK",
      reviewedByName: "Wali Kelas 7A",
      reviewNote: "Ubah status",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Guru BK can reject a pending leave request
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    siswaDb.collection("leave_requests").doc("req_andi_2").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      className: "7A",
      leaveType: "IZIN",
      startDate: "2026-11-30",
      endDate: "2026-11-30",
      reason: "Acara keluarga",
      status: "MENUNGGU",
      reviewedByName: "",
      reviewNote: "",
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: SISWA_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  await assertSucceeds(
    bkDb.collection("leave_requests").doc("req_andi_2").update({
      status: "DITOLAK",
      reviewedByName: "Guru BK",
      reviewNote: "Mohon lampirkan surat izin orang tua",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Siswa can register/update own FCM token; cross-user writes and future timestamps fail", async () => {
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const otherSiswaDb = verifiedCtx(OTHER_SISWA_UID, OTHER_SISWA_EMAIL);
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const now = new Date(Date.now() - 2000);

  const tokenPayload = {
    uid: SISWA_UID,
    userEmail: SISWA_EMAIL,
    studentAccountId: "stu_andi",
    studentName: "Andi Pratama",
    role: "SISWA",
    className: "7A",
    religion: "Islam",
    fcmToken: "fcm_device_token_1234567890",
    notificationsEnabled: true,
    topics: ["g7kaih_siswa_all", "g7kaih_islam", "g7kaih_kelas_7a"],
    subuhTime: "04:05",
    dzuhurTime: "11:32",
    asharTime: "14:54",
    maghribTime: "17:38",
    isyaTime: "18:50",
    wakeWindowWib: "04:00-05:30",
    breakfastWindowWib: "06:00-10:00",
    lunchWindowWib: "11:00-15:00",
    dinnerWindowWib: "17:00-19:00",
    sleepWindowWib: "20:00-22:00",
    waliKelasEmail: WALI_EMAIL,
    bkEmails: [BK_EMAIL],
    adminEmails: [ADMIN_EMAIL],
    platform: "android",
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(siswaDb.collection("fcm_tokens").doc(SISWA_UID).set(tokenPayload));

  // Owner can refresh fcmToken while preserving createdAt
  await assertSucceeds(
    siswaDb.collection("fcm_tokens").doc(SISWA_UID).update({
      fcmToken: "fcm_refreshed_token_9876543210",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can read student token metadata
  await assertSucceeds(adminDb.collection("fcm_tokens").doc(SISWA_UID).get());

  // Other student cannot read or overwrite
  await assertFails(otherSiswaDb.collection("fcm_tokens").doc(SISWA_UID).get());
  await assertFails(
    otherSiswaDb.collection("fcm_tokens").doc(SISWA_UID).update({
      fcmToken: "hijacked_token_1234567890",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    siswaDb.collection("fcm_tokens").doc(SISWA_UID).update({
      fcmToken: "future_token_1234567890",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Wali Kelas and Guru BK can send G7KAIH reminder messages; Siswa can read & mark read only", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const otherSiswaDb = verifiedCtx(OTHER_SISWA_UID, OTHER_SISWA_EMAIL);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  const msgPayload = {
    studentAccountId: "stu_andi",
    studentName: "Andi Pratama",
    studentEmail: SISWA_EMAIL,
    className: "7A",
    dateKey: "2026-11-30",
    senderUid: WALI_UID,
    senderName: "Wali Kelas 7A",
    senderEmail: WALI_EMAIL,
    senderRole: "WALI_KELAS",
    title: "Pengingat G7KAIH Hari Ini",
    body: "Halo Andi, kegiatan Bangun Pagi dan Sarapan hari ini belum tercatat.",
    pendingHabits: ["Bangun Pagi", "Makan Sehat"],
    readByStudent: false,
    readAtTimeWib: "",
    waliKelasEmail: WALI_EMAIL,
    bkEmails: [BK_EMAIL],
    adminEmails: [ADMIN_EMAIL],
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(waliDb.collection("g7kaih_messages").doc("msg_1").set(msgPayload));

  // Siswa cannot create reminder messages
  await assertFails(
    siswaDb.collection("g7kaih_messages").doc("msg_spoof").set({
      ...msgPayload,
      senderUid: SISWA_UID,
      senderEmail: SISWA_EMAIL,
      senderRole: "WALI_KELAS",
    })
  );

  // Siswa can read own message and mark read
  await assertSucceeds(siswaDb.collection("g7kaih_messages").where("studentEmail", "==", SISWA_EMAIL).get());
  await assertSucceeds(
    siswaDb.collection("g7kaih_messages").doc("msg_1").update({
      readByStudent: true,
      readAtTimeWib: "08:30",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Siswa cannot edit message body
  await assertFails(
    siswaDb.collection("g7kaih_messages").doc("msg_1").update({
      body: "Diubah siswa",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Other student cannot read
  await assertFails(otherSiswaDb.collection("g7kaih_messages").doc("msg_1").get());

  // Guru BK can send reminder message too
  await assertSucceeds(
    bkDb.collection("g7kaih_messages").doc("msg_2").set({
      ...msgPayload,
      senderUid: BK_UID,
      senderName: "Guru BK",
      senderEmail: BK_EMAIL,
      senderRole: "GURU_BK",
    })
  );
});

test("Primary admin can add secondary Admin account; secondary Admin can manage accounts & list data; cannot remove primary admin", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const admin2Uid = "admin_uid_02";
  const admin2Email = "wakil.admin@school.id";
  const admin2Db = verifiedCtx(admin2Uid, admin2Email);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create primary admin doc and add secondary admin account + update school_config.adminEmails
  await assertSucceeds(
    adminDb.collection("accounts").doc("admin_utama").set({
      fullName: "Admin Utama",
      username: "admin",
      email: ADMIN_EMAIL,
      role: "ADMIN",
      identityNumber: "",
      className: "",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: "",
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL, admin2Email],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("accounts").doc("admin_2").set({
      fullName: "Wakil Admin Sekolah",
      username: "admin2",
      email: admin2Email,
      role: "ADMIN",
      identityNumber: "198501012010011001",
      className: "",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: "",
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL, admin2Email],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").update({
      adminEmails: [ADMIN_EMAIL, admin2Email],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Secondary Admin can list accounts scoped by adminEmails and create a new student account
  await assertSucceeds(
    admin2Db.collection("accounts").where("adminEmails", "array-contains", admin2Email).get()
  );
  await assertSucceeds(
    admin2Db.collection("accounts").doc("stu_baru").set({
      fullName: "Siswa Baru",
      email: SISWA_EMAIL,
      role: "SISWA",
      identityNumber: "008123",
      className: "7A",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL, admin2Email],
      createdByUid: admin2Uid,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Secondary Admin can update G7KAIH and attendance check-in/out schedule settings on school_config/main
  await assertSucceeds(
    admin2Db.collection("school_config").doc("main").update({
      wakeUpStartTime: "04:15",
      wakeUpEndTime: "05:30",
      wakeUpTimeLocked: true,
      exerciseFreeTime: false,
      exerciseStartTime: "05:30",
      exerciseEndTime: "07:00",
      mealTimeLocked: true,
      studyTimeLocked: true,
      communityPhotoRequired: false,
      sleepTimeLocked: false,
      attendanceCheckInStartTime: "06:00",
      attendanceCheckInEndTime: "07:15",
      attendanceCheckOutStartTime: "13:30",
      attendanceCheckOutEndTime: "16:30",
      attendanceTimeLocked: true,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Secondary Admin CANNOT remove primary Admin from school_config.adminEmails or delete primary admin doc
  await assertFails(
    admin2Db.collection("school_config").doc("main").update({
      adminEmails: [admin2Email],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(admin2Db.collection("accounts").doc("admin_utama").delete());
});

test("Admin can configure G7KAIH rules & generate student barcode/card; Wali/BK can edit own profile; Siswa submits name correction to Admin", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const otherSiswaDb = verifiedCtx(OTHER_SISWA_UID, OTHER_SISWA_EMAIL);
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      wakeUpStartTime: "04:15",
      wakeUpEndTime: "05:45",
      wakeUpTimeLocked: true,
      exerciseFreeTime: false,
      exerciseStartTime: "05:30",
      exerciseEndTime: "07:00",
      mealTimeLocked: true,
      breakfastStartTime: "06:00",
      breakfastEndTime: "09:30",
      lunchStartTime: "11:30",
      lunchEndTime: "14:30",
      dinnerStartTime: "17:30",
      dinnerEndTime: "19:30",
      studyTimeLocked: true,
      studyStartTime: "18:30",
      studyEndTime: "21:00",
      communityPhotoRequired: false,
      sleepStartTime: "20:30",
      sleepEndTime: "22:00",
      sleepTimeLocked: false,
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create accounts
  await assertSucceeds(
    adminDb.collection("accounts").doc("wali_1").set({
      fullName: "Wali Kelas 7A",
      email: WALI_EMAIL,
      role: "WALI_KELAS",
      identityNumber: "198001012005011001",
      className: "7A",
      religion: "Islam",
      gender: "Perempuan",
      faceEnrolled: false,
      facePhotoBase64: "",
      active: true,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("accounts").doc("bk_1").set({
      fullName: "Guru BK",
      email: BK_EMAIL,
      role: "GURU_BK",
      identityNumber: "198202022006012002",
      className: "",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      facePhotoBase64: "",
      active: true,
      waliKelasEmail: "",
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("accounts").doc("stu_1").set({
      fullName: "Budi Santosa",
      email: SISWA_EMAIL,
      role: "SISWA",
      identityNumber: "0099887766",
      className: "7A",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      barcodeValue: "",
      studentCardEnabled: false,
      active: true,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin can generate barcode and student card on stu_1
  await assertSucceeds(
    adminDb.collection("accounts").doc("stu_1").update({
      barcodeValue: "0099887766",
      studentCardEnabled: true,
      studentCardUpdatedAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Wali Kelas & Guru BK can edit own name, NIP, facePhotoBase64
  await assertSucceeds(
    waliDb.collection("accounts").doc("wali_1").update({
      fullName: "Siti Aminah, S.Pd",
      identityNumber: "198001012005011999",
      facePhotoBase64: "dGVzdF9waG90bw==",
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    bkDb.collection("accounts").doc("bk_1").update({
      fullName: "Drs. Hendra Wijaya",
      identityNumber: "198202022006012999",
      facePhotoBase64: "dGVzdF9iaw==",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Wali Kelas cannot elevate own role or edit active status
  await assertFails(
    waliDb.collection("accounts").doc("wali_1").update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Siswa submits name correction request with KK/Akte scan
  await assertSucceeds(
    siswaDb.collection("name_correction_requests").doc("nc_1").set({
      studentAccountId: "stu_1",
      currentFullName: "Budi Santosa",
      requestedFullName: "Budi Santoso, S.",
      studentEmail: SISWA_EMAIL,
      studentNisn: "0099887766",
      className: "7A",
      documentType: "Kartu Keluarga (KK)",
      documentPhotoBase64: "data_base64_kk_scan_valid_payload_string",
      status: "MENUNGGU",
      reviewedByName: "",
      reviewNote: "",
      adminEmails: [ADMIN_EMAIL],
      createdByUid: SISWA_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Siswa can query own requests; other student cannot read; student cannot self-approve
  await assertSucceeds(
    siswaDb.collection("name_correction_requests").where("studentEmail", "==", SISWA_EMAIL).get()
  );
  await assertFails(otherSiswaDb.collection("name_correction_requests").doc("nc_1").get());
  await assertFails(
    siswaDb.collection("name_correction_requests").doc("nc_1").update({
      status: "DISETUJUI",
      reviewedByName: "Budi",
      reviewNote: "Self approve",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Wali Kelas cannot approve name correction requests (Admin only)
  await assertFails(
    waliDb.collection("name_correction_requests").doc("nc_1").update({
      status: "DISETUJUI",
      reviewedByName: "Wali",
      reviewNote: "Ok",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin approves name correction and updates student fullName
  await assertSucceeds(
    adminDb.collection("name_correction_requests").doc("nc_1").update({
      status: "DISETUJUI",
      reviewedByName: "Admin Utama",
      reviewNote: "Sesuai KK",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("stu_1").update({
      fullName: "Budi Santoso, S.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin, Wali Kelas, and Guru BK can toggle g7NotificationsEnabled; Siswa cannot disable it", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      g7NotificationsEnabled: true,
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      waliEmails: [WALI_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Wali Kelas can disable student G7KAIH notifications & alarms
  await assertSucceeds(
    waliDb.collection("school_config").doc("main").update({
      g7NotificationsEnabled: false,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Guru BK can re-enable student G7KAIH notifications & alarms
  await assertSucceeds(
    bkDb.collection("school_config").doc("main").update({
      g7NotificationsEnabled: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Wali Kelas & Guru BK cannot modify unrelated school_config fields
  await assertFails(
    waliDb.collection("school_config").doc("main").update({
      schoolName: "Diubah Wali",
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertFails(
    bkDb.collection("school_config").doc("main").update({
      radiusMeters: 999,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Siswa cannot modify g7NotificationsEnabled
  await assertFails(
    siswaDb.collection("school_config").doc("main").update({
      g7NotificationsEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Admin can register FaceDevices and DeviceFaceEvents; Siswa/Wali/BK are blocked", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 3000);

  const devicePayload = {
    name: "Mesin Gerbang Utama",
    deviceCode: "FR-GERBANG-01",
    protocol: "LOCAL_WEBHOOK",
    locationLabel: "Pintu Masuk Utama",
    endpointUrl: "http://192.168.1.201:8080",
    authTokenHash: "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
    tokenHint: "••••0A08",
    directionMode: "AUTO_SCHEDULE",
    autoRecordAttendance: true,
    autoEnrollFace: true,
    active: true,
    onlineStatus: "CONNECTED",
    lastHeartbeatWib: "06:45",
    lastEventSummary: "Andi Pratama tercatat Datang",
    adminEmails: [ADMIN_EMAIL],
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(adminDb.collection("face_devices").doc("dev_gerbang_01").set(devicePayload));
  await assertSucceeds(
    adminDb.collection("face_devices").doc("dev_gerbang_01").update({
      lastHeartbeatWib: "06:46",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(adminDb.collection("face_devices").get());

  // Non-admins cannot create or read face_devices
  await assertFails(siswaDb.collection("face_devices").doc("dev_gerbang_01").get());
  await assertFails(waliDb.collection("face_devices").doc("dev_gerbang_01").get());
  await assertFails(bkDb.collection("face_devices").doc("dev_fake").set({ ...devicePayload, createdByUid: BK_UID }));

  const eventPayload = {
    deviceId: "dev_gerbang_01",
    deviceName: "Mesin Gerbang Utama",
    eventType: "ATTENDANCE",
    studentNisn: "0081234567",
    studentAccountId: "stu_andi",
    studentName: "Andi Pratama",
    className: "7A",
    direction: "DATANG",
    confidenceScore: 0.96,
    facePhotoBase64: "abc123",
    faceEmbedding: [0.11, 0.22, 0.33],
    eventTimeWib: "06:46",
    dateKey: "2026-12-01",
    processStatus: "PROCESSED",
    processMessage: "Kehadiran Datang tercatat otomatis (Tepat Waktu)",
    sourceProtocol: "LOCAL_WEBHOOK",
    adminEmails: [ADMIN_EMAIL],
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(adminDb.collection("device_scan_events").doc("evt_01").set(eventPayload));
  await assertSucceeds(
    adminDb.collection("device_scan_events").doc("evt_01").update({
      processStatus: "PROCESSED",
      processMessage: "Selesai sinkron",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(siswaDb.collection("device_scan_events").doc("evt_01").get());
  await assertFails(waliDb.collection("device_scan_events").doc("evt_02").set({ ...eventPayload, createdByUid: WALI_UID }));
});

test("Admin creates Perpustakaan account; Perpustakaan manages library_books & approves/tracks book_loans; Siswa borrows books", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const perpusUid = "perpus_uid_01";
  const perpusEmail = "perpus@school.id";
  const perpusDb = verifiedCtx(perpusUid, perpusEmail);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const otherSiswaDb = verifiedCtx(OTHER_SISWA_UID, OTHER_SISWA_EMAIL);
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      libraryEmails: [perpusEmail],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("accounts").doc("perpus_1").set({
      fullName: "Sari Puspa, S.IP",
      username: "perpus01",
      email: perpusEmail,
      role: "PERPUSTAKAAN",
      identityNumber: "198803032015012001",
      className: "",
      religion: "Islam",
      gender: "Perempuan",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: "",
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Perpustakaan cannot read student attendance records
  await assertSucceeds(
    adminDb.collection("attendance_records").doc("att_check_1").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      studentNisn: "0081234567",
      className: "7A",
      dateKey: "2026-12-06",
      monthKey: "2026-12",
      status: "HADIR",
      checkInTimeWib: "06:50",
      checkOutTimeWib: "",
      faceMatchScore: 0.9,
      latitude: -8.0123,
      longitude: 112.1234,
      distanceMeters: 12.0,
      withinRadius: true,
      recordedByUid: ADMIN_UID,
      recordedByName: "Admin Sekolah",
      notes: "Hadir",
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(perpusDb.collection("attendance_records").doc("att_check_1").get());
  await assertFails(perpusDb.collection("attendance_records").get());

  // Perpustakaan adds a library book; Siswa cannot write books
  const bookPayload = {
    bookCode: "LP-001",
    title: "Laskar Pelangi",
    publisher: "Bentang Pustaka",
    stock: 5,
    active: true,
    schoolId: "main",
    libraryEmails: [perpusEmail],
    adminEmails: [ADMIN_EMAIL],
    createdByUid: perpusUid,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(perpusDb.collection("library_books").doc("book_lp001").set(bookPayload));
  await assertFails(siswaDb.collection("library_books").doc("book_hack").set({ ...bookPayload, createdByUid: SISWA_UID }));

  // Siswa lists active catalog books
  await assertSucceeds(
    siswaDb.collection("library_books").where("schoolId", "==", "main").where("active", "==", true).get()
  );

  // Siswa submits book loan request in MENUNGGU state
  const loanPayload = {
    bookId: "book_lp001",
    bookCode: "LP-001",
    bookTitle: "Laskar Pelangi",
    bookPublisher: "Bentang Pustaka",
    studentAccountId: "stu_andi",
    studentName: "Andi Pratama",
    studentEmail: SISWA_EMAIL,
    studentNisn: "0081234567",
    className: "7A",
    loanDateKey: "2026-12-06",
    loanTimeWib: "09:15",
    monthKey: "2026-12",
    borrowNote: "Untuk tugas merangkum Bahasa Indonesia",
    status: "MENUNGGU",
    bookTaken: false,
    takenDateKey: "",
    takenTimeWib: "",
    bookReturned: false,
    returnedDateKey: "",
    returnedTimeWib: "",
    reviewedByName: "",
    reviewNote: "",
    returnedConfirmedByName: "",
    libraryEmails: [perpusEmail],
    adminEmails: [ADMIN_EMAIL],
    createdByUid: SISWA_UID,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(siswaDb.collection("book_loans").doc("loan_andi_1").set(loanPayload));

  // Siswa cannot create an already-approved or non-existent book loan
  await assertFails(
    siswaDb.collection("book_loans").doc("loan_cheat").set({
      ...loanPayload,
      status: "DISETUJUI",
    })
  );
  await assertFails(
    siswaDb.collection("book_loans").doc("loan_missing_book").set({
      ...loanPayload,
      bookId: "book_does_not_exist",
    })
  );

  // Cross-student read denied; unfiltered collection list denied
  await assertFails(otherSiswaDb.collection("book_loans").doc("loan_andi_1").get());
  await assertFails(siswaDb.collection("book_loans").get());

  // Perpustakaan queries loan list, approves -> marks taken -> marks returned
  await assertSucceeds(
    perpusDb.collection("book_loans").where("libraryEmails", "array-contains", perpusEmail).get()
  );
  await assertSucceeds(
    perpusDb.collection("book_loans").doc("loan_andi_1").update({
      status: "DISETUJUI",
      reviewedByName: "Sari Puspa, S.IP",
      reviewNote: "Silakan ambil di meja perpustakaan",
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertSucceeds(
    perpusDb.collection("book_loans").doc("loan_andi_1").update({
      status: "DIPINJAM",
      bookTaken: true,
      takenDateKey: "2026-12-06",
      takenTimeWib: "10:00",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    perpusDb.collection("book_loans").doc("loan_andi_1").update({
      status: "DIKEMBALIKAN",
      bookReturned: true,
      returnedDateKey: "2026-12-06",
      returnedTimeWib: "13:15",
      returnedConfirmedByName: "Sari Puspa, S.IP",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: Perpustakaan cannot revert DIKEMBALIKAN back to DIPINJAM
  await assertFails(
    perpusDb.collection("book_loans").doc("loan_andi_1").update({
      status: "DIPINJAM",
      bookReturned: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin toggles dzuhurAttendanceEnabled and records Dhuhr prayer synced to attendance_records and g7kaih_logs", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      dzuhurAttendanceEnabled: true,
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      waliEmails: [WALI_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin can disable/enable dzuhurAttendanceEnabled; Wali Kelas cannot modify dzuhurAttendanceEnabled
  await assertSucceeds(
    adminDb.collection("school_config").doc("main").update({
      dzuhurAttendanceEnabled: false,
      updatedAt: new Date(Date.now() - 4000),
    })
  );
  await assertFails(
    waliDb.collection("school_config").doc("main").update({
      dzuhurAttendanceEnabled: true,
      updatedAt: new Date(Date.now() - 3500),
    })
  );
  await assertSucceeds(
    adminDb.collection("school_config").doc("main").update({
      dzuhurAttendanceEnabled: true,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Admin records Dhuhr attendance in attendance_records (preserving existing checkInTimeWib)
  await assertSucceeds(
    adminDb.collection("attendance_records").doc("att_andi_2026-12-04").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      studentNisn: "0081234567",
      className: "7A",
      dateKey: "2026-12-04",
      monthKey: "2026-12",
      status: "HADIR",
      checkInTimeWib: "06:48",
      checkOutTimeWib: "",
      dzuhurTimeWib: "11:40",
      dzuhurOnTime: true,
      faceMatchScore: 0.94,
      latitude: -8.0123,
      longitude: 112.1234,
      distanceMeters: 10.0,
      withinRadius: true,
      recordedByUid: ADMIN_UID,
      recordedByName: "Admin Sekolah",
      notes: "Datang (Tepat Waktu) | Shalat Dzuhur (11:40 WIB • Tepat Waktu)",
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin auto-creates/updates student's g7kaih_logs with PRESENSI_SEKOLAH source
  await assertSucceeds(
    adminDb.collection("g7kaih_logs").doc("g7_andi_2026-12-04").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      className: "7A",
      religion: "Islam",
      dateKey: "2026-12-04",
      monthKey: "2026-12",
      wakeUpDone: false,
      wakeUpTimeWib: "",
      wakeUpOnTime: false,
      worshipDone: false,
      worshipSubuhTime: "",
      worshipSubuhOnTime: false,
      worshipDzuhurTime: "11:40",
      worshipDzuhurOnTime: true,
      worshipDzuhurSource: "PRESENSI_SEKOLAH",
      worshipAsharTime: "",
      worshipAsharOnTime: false,
      worshipMaghribTime: "",
      worshipMaghribOnTime: false,
      worshipIsyaTime: "",
      worshipIsyaOnTime: false,
      worshipGeneralTime: "",
      worshipGeneralNote: "",
      exerciseDone: false,
      exerciseType: "",
      exerciseTimeWib: "",
      mealBreakfastDone: false,
      mealLunchDone: false,
      mealDinnerDone: false,
      mealMenuNote: "",
      studyDone: false,
      studyTimeWib: "",
      studySubject: "",
      studyOnTime: false,
      communityDone: false,
      communityActivity: "",
      communityPhotoBase64: "",
      communityTimeWib: "",
      sleepDone: false,
      sleepTimeWib: "",
      sleepOnTime: false,
      completedCount: 0,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Siswa can still update other prayers in their own G7 log
  await assertSucceeds(
    siswaDb.collection("g7kaih_logs").doc("g7_andi_2026-12-04").update({
      worshipAsharTime: "15:02",
      worshipAsharOnTime: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Admin manages healthyMealMenuOptions and toggles healthyMenuSelectionEnabled on school_config", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      healthyMenuSelectionEnabled: true,
      healthyMealMenuOptions: ["Nasi + Ikan + Sayur Bayam + Jeruk"],
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      waliEmails: [WALI_EMAIL],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").update({
      healthyMealMenuOptions: [
        "Nasi + Ikan + Sayur Bayam + Jeruk",
        "Nasi Merah + Telur + Sup Sayur + Pisang",
      ],
      healthyMenuSelectionEnabled: false,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  await assertFails(
    waliDb.collection("school_config").doc("main").update({
      healthyMenuSelectionEnabled: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertFails(
    siswaDb.collection("school_config").doc("main").update({
      healthyMealMenuOptions: ["Mie Instan"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("All roles can update own username, webPasswordHash, and login email safely; bootstrapped admin email & roles stay locked", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const secondaryAdminUid = "admin_uid_02";
  const secondaryAdminEmail = "admin2@school.id";
  const secondaryAdminDb = verifiedCtx(secondaryAdminUid, secondaryAdminEmail);
  const perpusUid = "perpus_uid_01";
  const perpusEmail = "perpus@school.id";
  const perpusDb = verifiedCtx(perpusUid, perpusEmail);
  const waliDb = verifiedCtx(WALI_UID, WALI_EMAIL);
  const bkDb = verifiedCtx(BK_UID, BK_EMAIL);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 8000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL, secondaryAdminEmail],
      bkEmails: [BK_EMAIL],
      waliEmails: [WALI_EMAIL],
      libraryEmails: [perpusEmail],
      createdAt: now,
      updatedAt: now,
    })
  );

  const baseAccount = {
    identityNumber: "19900101",
    className: "",
    religion: "Islam",
    gender: "Laki-laki",
    faceEnrolled: false,
    active: true,
    waliKelasEmail: "",
    bkEmails: [BK_EMAIL],
    adminEmails: [ADMIN_EMAIL, secondaryAdminEmail],
    libraryEmails: [],
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_boot_admin").set({
      ...baseAccount,
      fullName: "Admin Utama",
      username: "adminutama",
      webPasswordHash: "hash_old_admin",
      email: ADMIN_EMAIL,
      role: "ADMIN",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_sec_admin").set({
      ...baseAccount,
      fullName: "Admin Kedua",
      username: "admin2",
      webPasswordHash: "hash_old_sec",
      email: secondaryAdminEmail,
      role: "ADMIN",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_wali").set({
      ...baseAccount,
      fullName: "Wali 7A",
      username: "wali7a",
      webPasswordHash: "hash_old_wali",
      email: WALI_EMAIL,
      role: "WALI_KELAS",
      className: "7A",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_bk").set({
      ...baseAccount,
      fullName: "Guru BK",
      username: "gurubk",
      webPasswordHash: "hash_old_bk",
      email: BK_EMAIL,
      role: "GURU_BK",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_perpus").set({
      ...baseAccount,
      fullName: "Petugas Perpus",
      username: "perpus01",
      webPasswordHash: "hash_old_perpus",
      email: perpusEmail,
      role: "PERPUSTAKAAN",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_siswa").set({
      ...baseAccount,
      fullName: "Andi Pratama",
      username: "andi7a",
      webPasswordHash: "hash_old_siswa",
      email: SISWA_EMAIL,
      role: "SISWA",
      identityNumber: "0081234567",
      className: "7A",
      waliKelasEmail: WALI_EMAIL,
      libraryEmails: [perpusEmail],
    })
  );

  // Bootstrapped admin can change username & password, but CANNOT change email even via admin rules
  await assertSucceeds(
    adminDb.collection("accounts").doc("acc_boot_admin").update({
      username: "adminutama_baru",
      webPasswordHash: "hash_new_admin",
      updatedAt: new Date(Date.now() - 5000),
    })
  );
  await assertFails(
    adminDb.collection("accounts").doc("acc_boot_admin").update({
      email: "hijack@gmail.com",
      updatedAt: new Date(Date.now() - 4800),
    })
  );

  // Secondary Admin can update own username, password, and email
  await assertSucceeds(
    secondaryAdminDb.collection("accounts").doc("acc_sec_admin").update({
      username: "admin2_baru",
      webPasswordHash: "hash_new_sec",
      email: "admin2_baru@school.id",
      updatedAt: new Date(Date.now() - 4500),
    })
  );

  // Siswa cannot escalate role or hijack another user's credentials
  await assertFails(
    siswaDb.collection("accounts").doc("acc_siswa").update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 4000),
    })
  );
  await assertFails(
    siswaDb.collection("accounts").doc("acc_wali").update({
      username: "hacked_wali",
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Siswa, Wali Kelas, Guru BK, and Perpustakaan can update own credentials & email
  await assertSucceeds(
    siswaDb.collection("accounts").doc("acc_siswa").update({
      username: "andi_baru",
      webPasswordHash: "hash_new_siswa",
      email: "andi_baru@school.id",
      updatedAt: new Date(Date.now() - 3500),
    })
  );
  await assertSucceeds(
    waliDb.collection("accounts").doc("acc_wali").update({
      username: "wali7a_baru",
      webPasswordHash: "hash_new_wali",
      email: "wali7a_baru@school.id",
      updatedAt: new Date(Date.now() - 3200),
    })
  );
  await assertSucceeds(
    waliDb.collection("school_config").doc("main").update({
      waliEmails: ["wali7a_baru@school.id"],
      updatedAt: new Date(Date.now() - 3100),
    })
  );

  await assertSucceeds(
    bkDb.collection("accounts").doc("acc_bk").update({
      username: "bk_baru",
      webPasswordHash: "hash_new_bk",
      email: "bk_baru@school.id",
      updatedAt: new Date(Date.now() - 2800),
    })
  );
  await assertSucceeds(
    bkDb.collection("school_config").doc("main").update({
      bkEmails: ["bk_baru@school.id"],
      updatedAt: new Date(Date.now() - 2700),
    })
  );

  await assertSucceeds(
    perpusDb.collection("accounts").doc("acc_perpus").update({
      username: "perpus_baru",
      webPasswordHash: "hash_new_perpus",
      email: "perpus_baru@school.id",
      updatedAt: new Date(Date.now() - 2400),
    })
  );
  await assertSucceeds(
    perpusDb.collection("school_config").doc("main").update({
      libraryEmails: ["perpus_baru@school.id"],
      updatedAt: new Date(Date.now() - 2300),
    })
  );
});

test("Perpustakaan reads student roster (Nama & NISN), records Berkunjung directly into G7KAIH Gemar Belajar, and Bermasyarakat enforces 100 KB photo limit", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const perpusEmail = "perpus@school.id";
  const perpusDb = verifiedCtx("perpus_uid_01", perpusEmail);
  const siswaDb = verifiedCtx(SISWA_UID, SISWA_EMAIL);
  const now = new Date(Date.now() - 6000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL],
      bkEmails: [BK_EMAIL],
      waliEmails: [WALI_EMAIL],
      libraryEmails: [perpusEmail],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("accounts").doc("stu_andi").set({
      fullName: "Andi Pratama",
      username: "andi7a",
      email: SISWA_EMAIL,
      role: "SISWA",
      identityNumber: "0081234567",
      className: "7A",
      religion: "Islam",
      gender: "Laki-laki",
      faceEnrolled: false,
      active: true,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      libraryEmails: [perpusEmail],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Perpustakaan queries student accounts scoped by libraryEmails, but cannot list staff accounts without role=='SISWA'
  await assertSucceeds(
    perpusDb.collection("accounts").where("libraryEmails", "array-contains", perpusEmail).get()
  );

  // Perpustakaan records student Berkunjung visit on a fresh daily G7 log (Gemar Belajar auto-completed)
  await assertSucceeds(
    perpusDb.collection("g7kaih_logs").doc("g7_andi_2026-12-08").set({
      studentAccountId: "stu_andi",
      studentName: "Andi Pratama",
      studentEmail: SISWA_EMAIL,
      className: "7A",
      religion: "Islam",
      dateKey: "2026-12-08",
      monthKey: "2026-12",
      wakeUpDone: false,
      wakeUpTimeWib: "",
      wakeUpOnTime: false,
      worshipDone: false,
      worshipSubuhTime: "",
      worshipSubuhOnTime: false,
      worshipDzuhurTime: "",
      worshipDzuhurOnTime: false,
      worshipDzuhurSource: "",
      worshipAsharTime: "",
      worshipAsharOnTime: false,
      worshipMaghribTime: "",
      worshipMaghribOnTime: false,
      worshipIsyaTime: "",
      worshipIsyaOnTime: false,
      worshipGeneralTime: "",
      worshipGeneralNote: "",
      exerciseDone: false,
      exerciseType: "",
      exerciseTimeWib: "",
      mealBreakfastDone: false,
      mealLunchDone: false,
      mealDinnerDone: false,
      mealMenuNote: "",
      studyDone: true,
      studyTimeWib: "09:30",
      studySubject: "Kunjungan Perpustakaan Sekolah",
      studyOnTime: true,
      libraryVisitDone: true,
      libraryVisitTimeWib: "09:30",
      libraryVisitRecordedBy: "Petugas Perpustakaan",
      libraryBorrowedBookTitle: "",
      libraryBorrowedTimeWib: "",
      communityDone: false,
      communityActivity: "",
      communityPhotoBase64: "",
      communityTimeWib: "",
      sleepDone: false,
      sleepTimeWib: "",
      sleepOnTime: false,
      completedCount: 1,
      waliKelasEmail: WALI_EMAIL,
      bkEmails: [BK_EMAIL],
      adminEmails: [ADMIN_EMAIL],
      libraryEmails: [perpusEmail],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Perpustakaan can read today's library G7 logs, but cannot modify communityPhotoBase64
  await assertSucceeds(
    perpusDb.collection("g7kaih_logs").where("libraryEmails", "array-contains", perpusEmail).where("dateKey", "==", "2026-12-08").get()
  );
  await assertFails(
    perpusDb.collection("g7kaih_logs").doc("g7_andi_2026-12-08").update({
      communityDone: true,
      communityPhotoBase64: "abc",
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Siswa updates their existing log with Bermasyarakat photo <= 100 KB (102400 chars) succeeds, > 102400 fails
  await assertSucceeds(
    siswaDb.collection("g7kaih_logs").doc("g7_andi_2026-12-08").update({
      communityDone: true,
      communityActivity: "Kerja bakti membersihkan selokan",
      communityPhotoBase64: "A".repeat(100000),
      communityTimeWib: "15:10",
      completedCount: 2,
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertFails(
    siswaDb.collection("g7kaih_logs").doc("g7_andi_2026-12-08").update({
      communityPhotoBase64: "A".repeat(102401),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Perpustakaan can still update study/libraryVisitDone on an existing student log
  await assertSucceeds(
    perpusDb.collection("g7kaih_logs").doc("g7_andi_2026-12-08").update({
      studyDone: true,
      studyTimeWib: "10:15",
      studySubject: "Kunjungan Perpustakaan Sekolah",
      studyOnTime: true,
      libraryVisitDone: true,
      libraryVisitTimeWib: "10:15",
      libraryVisitRecordedBy: "Petugas Perpustakaan",
      libraryEmails: [perpusEmail],
      completedCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Every newly Admin-registered account (all roles) with mustChangeCredentials=true can immediately change username & password and clear flag", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL);
  const secAdminEmail = "newadmin@school.id";
  const waliNewEmail = "newwali@school.id";
  const bkNewEmail = "newbk@school.id";
  const perpusNewEmail = "newperpus@school.id";
  const siswaNewEmail = "newsiswa@school.id";

  const secAdminDb = verifiedCtx("new_admin_uid", secAdminEmail);
  const waliDb = verifiedCtx("new_wali_uid", waliNewEmail);
  const bkDb = verifiedCtx("new_bk_uid", bkNewEmail);
  const perpusDb = verifiedCtx("new_perpus_uid", perpusNewEmail);
  const siswaDb = verifiedCtx("new_siswa_uid", siswaNewEmail);
  const now = new Date(Date.now() - 8000);

  await assertSucceeds(
    adminDb.collection("school_config").doc("main").set({
      schoolName: "SMPN 3 Ponggok",
      latitude: -8.0123,
      longitude: 112.1234,
      radiusMeters: 150,
      geofenceEnabled: true,
      regionName: "Kab. Blitar",
      subuhTime: "04:05",
      dzuhurTime: "11:32",
      asharTime: "14:54",
      maghribTime: "17:38",
      isyaTime: "18:50",
      ownerUid: ADMIN_UID,
      ownerEmail: ADMIN_EMAIL,
      adminEmails: [ADMIN_EMAIL, secAdminEmail],
      bkEmails: [bkNewEmail],
      waliEmails: [waliNewEmail],
      libraryEmails: [perpusNewEmail],
      createdAt: now,
      updatedAt: now,
    })
  );

  const common = {
    identityNumber: "123456",
    className: "",
    religion: "Islam",
    gender: "Laki-laki",
    faceEnrolled: false,
    active: true,
    waliKelasEmail: "",
    bkEmails: [bkNewEmail],
    adminEmails: [ADMIN_EMAIL, secAdminEmail],
    libraryEmails: [],
    mustChangeCredentials: true,
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    adminDb.collection("accounts").doc("new_sec_admin").set({
      ...common,
      fullName: "Admin Baru",
      username: "admin.awal",
      webPasswordHash: "hash_awal",
      email: secAdminEmail,
      role: "ADMIN",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("new_wali").set({
      ...common,
      fullName: "Wali Baru",
      username: "",
      webPasswordHash: "",
      email: waliNewEmail,
      role: "WALI_KELAS",
      className: "7A",
      waliKelasEmail: waliNewEmail,
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("new_bk").set({
      ...common,
      fullName: "BK Baru",
      username: "bk.awal",
      webPasswordHash: "hash_bk_awal",
      email: bkNewEmail,
      role: "GURU_BK",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("new_perpus").set({
      ...common,
      fullName: "Perpus Baru",
      username: "perpus.awal",
      webPasswordHash: "hash_perpus_awal",
      email: perpusNewEmail,
      role: "PERPUSTAKAAN",
    })
  );
  await assertSucceeds(
    adminDb.collection("accounts").doc("new_siswa").set({
      ...common,
      fullName: "Siswa Baru",
      username: "",
      webPasswordHash: "",
      email: siswaNewEmail,
      role: "SISWA",
      className: "7A",
      waliKelasEmail: waliNewEmail,
      libraryEmails: [perpusNewEmail],
    })
  );

  const updTime = new Date(Date.now() - 2000);
  await assertSucceeds(
    secAdminDb.collection("accounts").doc("new_sec_admin").update({
      username: "admin.pribadi",
      webPasswordHash: "pbkdf2_sha256$100000$newadmin$secret",
      mustChangeCredentials: false,
      email: secAdminEmail,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    waliDb.collection("accounts").doc("new_wali").update({
      username: "wali.7a.pribadi",
      webPasswordHash: "pbkdf2_sha256$100000$newwali$secret",
      mustChangeCredentials: false,
      email: waliNewEmail,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    bkDb.collection("accounts").doc("new_bk").update({
      username: "bk.pribadi",
      webPasswordHash: "pbkdf2_sha256$100000$newbk$secret",
      mustChangeCredentials: false,
      email: bkNewEmail,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    perpusDb.collection("accounts").doc("new_perpus").update({
      username: "perpus.pribadi",
      webPasswordHash: "pbkdf2_sha256$100000$newperpus$secret",
      mustChangeCredentials: false,
      email: perpusNewEmail,
      updatedAt: updTime,
    })
  );
  await assertSucceeds(
    siswaDb.collection("accounts").doc("new_siswa").update({
      username: "siswa.pribadi",
      webPasswordHash: "pbkdf2_sha256$100000$newsiswa$secret",
      mustChangeCredentials: false,
      email: siswaNewEmail,
      updatedAt: updTime,
    })
  );

  // Cannot modify other users' credentials or escalate role
  await assertFails(
    siswaDb.collection("accounts").doc("new_wali").update({
      mustChangeCredentials: false,
      updatedAt: updTime,
    })
  );
  await assertFails(
    waliDb.collection("accounts").doc("new_wali").update({
      role: "ADMIN",
      updatedAt: updTime,
    })
  );
});


