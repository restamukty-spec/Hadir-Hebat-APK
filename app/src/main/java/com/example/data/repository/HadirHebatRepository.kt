package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AppConstants
import com.example.data.model.AttendanceDirection
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.BookLoan
import com.example.data.model.BookLoanStatus
import com.example.data.model.DeviceConnectionStatus
import com.example.data.model.DeviceEventProcessStatus
import com.example.data.model.DeviceEventType
import com.example.data.model.DeviceFaceEvent
import com.example.data.model.FaceDevice
import com.example.data.model.FaceDeviceProtocol
import com.example.data.model.DeviceDirectionMode
import com.example.data.model.G7KaihLog
import com.example.data.model.G7KaihMessage
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.LeaveType
import com.example.data.model.LibraryBook
import com.example.data.model.NameCorrectionRequest
import com.example.data.model.NameCorrectionStatus
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.local.CachedLoginAccountEntity
import com.example.data.local.HadirHebatDatabase
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.local.toLoginAccountEntity
import com.example.data.local.toProfileEntity
import com.example.util.ParsedAccountRow
import com.example.util.ParsedLibraryBookRow
import com.example.util.PasswordHasher
import com.example.util.TimeAndPrayerUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID

sealed interface LoginAuthorizationResult {
    data object Authorized : LoginAuthorizationResult
    data class Rejected(val reason: String) : LoginAuthorizationResult
}

data class BulkImportSummary(
    val created: Int,
    val updated: Int
)

data class OfflineWriteResult(
    val syncedToCloud: Boolean
)

data class OfflineSyncSummary(
    val syncedCount: Int,
    val remainingCount: Int
)

sealed interface UsernameLoginResult {
    data class Verified(val account: UserAccount) : UsernameLoginResult
    data class Failed(val reason: String) : UsernameLoginResult
}

data class CredentialUpdateResult(
    val updatedAccount: UserAccount,
    val emailChanged: Boolean,
    val syncedToCloud: Boolean
)

class HadirHebatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val localDb: HadirHebatDatabase? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        localDb = HadirHebatDatabase.getInstance(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun requireUserEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase()
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Email Google terverifikasi tidak ditemukan.")

    suspend fun verifyEmailAuthorizedForLogin(): LoginAuthorizationResult {
        val currentUser = auth.currentUser
            ?: return LoginAuthorizationResult.Rejected("Sesi masuk tidak ditemukan.")
        val cleanEmail = currentUser.email?.trim()?.lowercase().orEmpty()
        if (cleanEmail.isBlank()) {
            return LoginAuthorizationResult.Rejected("Email Google tidak ditemukan pada akun ini.")
        }
        if (!currentUser.isEmailVerified) {
            return LoginAuthorizationResult.Rejected("Email Google ($cleanEmail) belum terverifikasi.")
        }
        if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
            return LoginAuthorizationResult.Authorized
        }
        return try {
            val configSnap = db.collection("school_config").document("main").get().await()
            val config = if (configSnap.exists()) {
                configSnap.toObject(SchoolConfig::class.java)
            } else {
                null
            }
            if (config == null) {
                return LoginAuthorizationResult.Rejected(
                    "Akses ditolak: sekolah belum diinisialisasi. Hanya email Admin utama (${AppConstants.BOOTSTRAPPED_ADMIN_EMAIL}) yang dapat masuk pertama kali."
                )
            }

            val accSnap = db.collection("accounts")
                .whereEqualTo("email", cleanEmail)
                .limit(1)
                .get()
                .await()
            val account = accSnap.documents.firstOrNull()?.toObject(UserAccount::class.java)

            if (account != null && !account.active) {
                return LoginAuthorizationResult.Rejected(
                    "Akses login ditolak: akun $cleanEmail sedang dinonaktifkan oleh Admin sekolah."
                )
            }

            val listedInConfig = config.adminEmails.any { it.equals(cleanEmail, ignoreCase = true) } ||
                config.bkEmails.any { it.equals(cleanEmail, ignoreCase = true) } ||
                config.libraryEmails.any { it.equals(cleanEmail, ignoreCase = true) }

            if ((account != null && account.active) || listedInConfig) {
                LoginAuthorizationResult.Authorized
            } else {
                LoginAuthorizationResult.Rejected(
                    "Akses login ditolak: email $cleanEmail belum terdaftar di akun Admin sekolah. Hubungi Admin untuk mendaftarkan email Anda."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoginAuthorizationResult.Rejected(
                "Gagal memverifikasi status pendaftaran email $cleanEmail: ${e.localizedMessage ?: "periksa koneksi internet Anda."}"
            )
        }
    }

    suspend fun authenticateLocalUsernamePassword(
        username: String,
        password: String
    ): UsernameLoginResult {
        val cleanUsername = username.trim().lowercase().replace("\\s+".toRegex(), "")
        if (cleanUsername.isBlank() || password.isEmpty()) {
            return UsernameLoginResult.Failed("Masukkan username dan kata sandi terlebih dahulu.")
        }
        val sessionDao = localDb?.sessionDao()
            ?: return UsernameLoginResult.Failed("Penyimpanan lokal belum siap. Silakan masuk dengan Google.")
        val cached = sessionDao.getLoginAccountByUsername(cleanUsername)
            ?: return UsernameLoginResult.Failed(
                "Akun username @$cleanUsername belum tersinkron di perangkat ini. Masuk dengan Google minimal satu kali agar akun & kata sandi Anda tersimpan."
            )
        if (!cached.active) {
            return UsernameLoginResult.Failed(
                "Akses login ditolak: akun ${cached.fullName} sedang dinonaktifkan oleh Admin sekolah."
            )
        }
        if (cached.webPasswordHash.isBlank()) {
            return UsernameLoginResult.Failed(
                "Kata sandi untuk username @$cleanUsername belum diatur. Masuk dengan Google atau minta Admin mengatur kata sandi."
            )
        }
        val valid = withContext(Dispatchers.Default) {
            PasswordHasher.verifyWebPassword(password, cached.webPasswordHash)
        }
        return if (valid) {
            UsernameLoginResult.Verified(cached.toDomain())
        } else {
            UsernameLoginResult.Failed("Username atau kata sandi salah. Periksa kembali dan coba lagi.")
        }
    }

    fun observeSchoolConfig(): Flow<SchoolConfig?> {
        val sessionDao = localDb?.sessionDao()
        if (sessionDao == null) {
            return flow {
                requireUserId()
                val path = "school_config/main"
                db.collection("school_config").document("main")
                    .snapshots()
                    .map { snapshot ->
                        if (!snapshot.exists()) null
                        else snapshot.toObject(SchoolConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> unwrapAndLog(error, OperationType.GET, path) }
                    .collect { emit(it) }
            }
        }
        if (auth.currentUser == null) {
            return sessionDao.observeSchoolConfig().map { it?.toDomain() }
        }
        return channelFlow {
            requireUserId()
            val path = "school_config/main"
            var emittedFromCache = false
            val cached = sessionDao.getSchoolConfig()?.toDomain()
            if (cached != null) {
                emittedFromCache = true
                send(cached)
            }
            val remoteJob = launch {
                db.collection("school_config").document("main")
                    .snapshots()
                    .map { snapshot ->
                        if (!snapshot.exists()) null
                        else snapshot.toObject(SchoolConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        if (!emittedFromCache) {
                            unwrapAndLog(error, OperationType.GET, path)
                            throw error
                        }
                    }
                    .collect { cfg ->
                        if (cfg != null) {
                            sessionDao.upsertSchoolConfig(cfg.toEntity())
                        }
                        if (!emittedFromCache || cfg != null) {
                            send(cfg)
                        }
                    }
            }
            remoteJob.join()
        }
    }

    fun observeMyAccount(email: String): Flow<UserAccount?> {
        val cleanEmail = email.trim().lowercase()
        val sessionDao = localDb?.sessionDao()
        if (sessionDao == null) {
            return flow {
                val uid = requireUserId()
                val path = "accounts"
                db.collection(path)
                    .whereEqualTo("email", cleanEmail)
                    .limit(1)
                    .snapshots()
                    .map { snap ->
                        snap.documents.firstOrNull()
                            ?.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, path)
                        throw error
                    }
                    .collect { emit(it) }
            }
        }
        if (auth.currentUser == null) {
            return combine(
                sessionDao.observeLoginAccountByEmail(cleanEmail),
                sessionDao.observeProfile(cleanEmail)
            ) { loginAcc, profile ->
                loginAcc?.toDomain() ?: profile?.toDomain()
            }
        }
        return channelFlow {
            val uid = requireUserId()
            val path = "accounts"
            var emittedFromCache = false
            val cached = sessionDao.getProfile(cleanEmail)?.toDomain()
            if (cached != null) {
                emittedFromCache = true
                send(cached)
            }
            val remoteJob = launch {
                db.collection(path)
                    .whereEqualTo("email", cleanEmail)
                    .limit(1)
                    .snapshots()
                    .map { snap ->
                        snap.documents.firstOrNull()
                            ?.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        if (!emittedFromCache) {
                            if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, path)
                            throw error
                        }
                    }
                    .collect { acc ->
                        if (acc != null) {
                            sessionDao.upsertProfile(acc.toProfileEntity())
                            sessionDao.upsertLoginAccounts(listOf(acc.toLoginAccountEntity()))
                        }
                        if (!emittedFromCache || acc != null) {
                            send(acc)
                        }
                    }
            }
            remoteJob.join()
        }
    }

    fun observeAccountsForRole(role: UserRole, email: String): Flow<List<UserAccount>> {
        val sessionDao = localDb?.sessionDao()
            ?: return observeRoleScopedQuery(
                collection = "accounts",
                role = role,
                email = email,
                studentEmailField = "email",
                clazz = UserAccount::class.java
            )
        val cleanEmail = email.trim().lowercase()
        if (auth.currentUser == null) {
            return sessionDao.observeLoginAccounts().map { entities ->
                entities.filter {
                    matchesRoleScope(
                        recordStudentEmail = it.email,
                        waliKelasEmail = it.waliKelasEmail,
                        bkEmails = it.bkEmails,
                        adminEmails = it.adminEmails,
                        role = role,
                        cleanEmail = cleanEmail,
                        libraryEmails = it.libraryEmails
                    )
                }.map { it.toDomain() }
            }
        }
        return channelFlow {
            val uid = requireUserId()
            val syncJob = launch {
                buildRoleScopedQuery("accounts", role, cleanEmail, "email")
                    .snapshots()
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) {
                            runCatching { unwrapAndLog(error, OperationType.LIST, "accounts") }
                        }
                    }
                    .collect { snapshot ->
                        val remote = snapshot.toObjects(
                            UserAccount::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        if (remote.isNotEmpty()) {
                            sessionDao.upsertLoginAccounts(remote.map { it.toLoginAccountEntity() })
                        }
                        if (!snapshot.metadata.isFromCache) {
                            val remoteIds = remote.map { it.id }.toSet()
                            sessionDao.getAllLoginAccounts()
                                .filter {
                                    matchesRoleScope(
                                        recordStudentEmail = it.email,
                                        waliKelasEmail = it.waliKelasEmail,
                                        bkEmails = it.bkEmails,
                                        adminEmails = it.adminEmails,
                                        role = role,
                                        cleanEmail = cleanEmail,
                                        libraryEmails = it.libraryEmails
                                    )
                                }
                                .filter { it.id !in remoteIds }
                                .forEach { stale -> sessionDao.deleteLoginAccountById(stale.id) }
                        }
                    }
            }
            sessionDao.observeLoginAccounts()
                .map { entities ->
                    entities.filter {
                        matchesRoleScope(
                            recordStudentEmail = it.email,
                            waliKelasEmail = it.waliKelasEmail,
                            bkEmails = it.bkEmails,
                            adminEmails = it.adminEmails,
                            role = role,
                            cleanEmail = cleanEmail,
                            libraryEmails = it.libraryEmails
                        )
                    }.map { it.toDomain() }
                }
                .collect { send(it) }
            syncJob.cancel()
        }
    }

    fun observeAttendanceForRole(
        role: UserRole,
        email: String,
        monthKey: String? = null
    ): Flow<List<AttendanceRecord>> {
        if (role == UserRole.PERPUSTAKAAN) return flowOf(emptyList())
        val cleanMonth = monthKey?.trim()?.takeIf { it.isNotBlank() }
        val cleanEmail = email.trim().lowercase()
        val attDao = localDb?.attendanceDao()
        if (attDao == null) {
            return flow {
                if (auth.currentUser == null) {
                    emit(emptyList())
                    return@flow
                }
                val uid = requireUserId()
                val primary = buildMonthScopedQuery("attendance_records", role, cleanEmail, "studentEmail", cleanMonth)
                val fallback = buildRoleScopedQuery("attendance_records", role, cleanEmail, "studentEmail")
                snapshotsWithIndexFallback(primary, fallback)
                    .map { snap ->
                        snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { cleanMonth == null || it.monthKey == cleanMonth }
                    }
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, "attendance_records")
                        throw error
                    }
                    .collect { emit(it) }
            }
        }
        if (auth.currentUser == null) {
            return attDao.observeAll().map { entities ->
                entities.filter {
                    (cleanMonth == null || it.monthKey == cleanMonth) &&
                        matchesRoleScope(
                            it.studentEmail,
                            it.waliKelasEmail,
                            it.bkEmails,
                            it.adminEmails,
                            role,
                            cleanEmail
                        )
                }.map { it.toDomain() }
            }
        }
        return channelFlow {
            val uid = requireUserId()
            val syncJob = launch {
                val primary = buildMonthScopedQuery("attendance_records", role, cleanEmail, "studentEmail", cleanMonth)
                val fallback = buildRoleScopedQuery("attendance_records", role, cleanEmail, "studentEmail")
                snapshotsWithIndexFallback(primary, fallback)
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) {
                            runCatching { unwrapAndLog(error, OperationType.LIST, "attendance_records") }
                        }
                    }
                    .collect { snapshot ->
                        val remote = snapshot.toObjects(
                            AttendanceRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        val pendingIds = attDao.getPendingIds().toSet()
                        val toUpsert = remote
                            .filter { it.id !in pendingIds }
                            .map { it.toEntity(pendingSync = false) }
                        if (toUpsert.isNotEmpty()) {
                            attDao.upsertAll(toUpsert)
                        }
                        if (!snapshot.metadata.isFromCache) {
                            val remoteIds = remote.map { it.id }.toSet()
                            attDao.getSyncedSnapshots()
                                .filter {
                                    (cleanMonth == null || it.monthKey == cleanMonth) &&
                                        matchesRoleScope(
                                            it.studentEmail,
                                            it.waliKelasEmail,
                                            it.bkEmails,
                                            it.adminEmails,
                                            role,
                                            cleanEmail
                                        )
                                }
                                .filter { it.id !in remoteIds }
                                .forEach { stale -> attDao.deleteSyncedById(stale.id) }
                        }
                    }
            }
            attDao.observeAll()
                .map { entities ->
                    entities.filter {
                        (cleanMonth == null || it.monthKey == cleanMonth) &&
                            matchesRoleScope(
                                it.studentEmail,
                                it.waliKelasEmail,
                                it.bkEmails,
                                it.adminEmails,
                                role,
                                cleanEmail
                            )
                    }.map { it.toDomain() }
                }
                .collect { send(it) }
            syncJob.cancel()
        }
    }

    fun observeLeaveRequestsForRole(role: UserRole, email: String): Flow<List<LeaveRequest>> =
        observeRoleScopedQuery(
            collection = "leave_requests",
            role = role,
            email = email,
            studentEmailField = "studentEmail",
            clazz = LeaveRequest::class.java,
            limitCount = 200L
        )

    fun observeG7MessagesForRole(role: UserRole, email: String): Flow<List<G7KaihMessage>> =
        observeRoleScopedQuery(
            collection = "g7kaih_messages",
            role = role,
            email = email,
            studentEmailField = "studentEmail",
            clazz = G7KaihMessage::class.java,
            limitCount = 150L
        )

    fun observeNameCorrectionsForRole(role: UserRole, email: String): Flow<List<NameCorrectionRequest>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        val cleanEmail = email.trim().lowercase()
        return when (role) {
            UserRole.ADMIN -> flow {
                val uid = requireUserId()
                val baseQuery = if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    db.collection("name_correction_requests")
                } else {
                    db.collection("name_correction_requests").whereArrayContains("adminEmails", cleanEmail)
                }
                val primaryQuery = baseQuery.orderBy("createdAt", Query.Direction.DESCENDING).limit(150L)
                snapshotsWithIndexFallback(primaryQuery, baseQuery)
                    .map { it.toObjects(NameCorrectionRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { err ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "name_correction_requests")
                        throw err
                    }
                    .collect { emit(it) }
            }
            UserRole.SISWA -> flow {
                val uid = requireUserId()
                val baseQuery = db.collection("name_correction_requests")
                    .whereEqualTo("studentEmail", cleanEmail)
                val primaryQuery = baseQuery.orderBy("createdAt", Query.Direction.DESCENDING).limit(50L)
                snapshotsWithIndexFallback(primaryQuery, baseQuery)
                    .map { it.toObjects(NameCorrectionRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { err ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "name_correction_requests")
                        throw err
                    }
                    .collect { emit(it) }
            }
            UserRole.WALI_KELAS, UserRole.GURU_BK, UserRole.PERPUSTAKAAN -> flowOf(emptyList())
        }
    }

    fun observeLibraryBooksForRole(role: UserRole, email: String): Flow<List<LibraryBook>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        val cleanEmail = email.trim().lowercase()
        return flow {
            val uid = requireUserId()
            val query: Query = when (role) {
                UserRole.ADMIN -> if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    db.collection("library_books")
                } else {
                    db.collection("library_books").whereArrayContains("adminEmails", cleanEmail)
                }
                UserRole.PERPUSTAKAAN -> db.collection("library_books")
                    .whereArrayContains("libraryEmails", cleanEmail)
                UserRole.SISWA, UserRole.WALI_KELAS, UserRole.GURU_BK -> db.collection("library_books")
                    .whereEqualTo("schoolId", "main")
                    .whereEqualTo("active", true)
            }
            query.snapshots()
                .map { snap ->
                    snap.toObjects(LibraryBook::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy({ it.title.lowercase() }, { it.bookCode.lowercase() }))
                }
                .catch { err ->
                    if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "library_books")
                    throw err
                }
                .collect { emit(it) }
        }
    }

    suspend fun fetchActiveLibraryBooksOnce(role: UserRole, email: String): Result<List<LibraryBook>> {
        if (auth.currentUser == null) return Result.success(emptyList())
        val path = "library_books"
        return try {
            val uid = requireUserId()
            val cleanEmail = email.trim().lowercase()
            val primaryQuery: Query = when (role) {
                UserRole.ADMIN -> if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    db.collection(path).whereEqualTo("active", true)
                } else {
                    db.collection(path)
                        .whereArrayContains("adminEmails", cleanEmail)
                        .whereEqualTo("active", true)
                }
                UserRole.PERPUSTAKAAN -> db.collection(path)
                    .whereArrayContains("libraryEmails", cleanEmail)
                    .whereEqualTo("active", true)
                UserRole.SISWA, UserRole.WALI_KELAS, UserRole.GURU_BK -> db.collection(path)
                    .whereEqualTo("schoolId", "main")
                    .whereEqualTo("active", true)
            }
            val snap = try {
                primaryQuery.get().await()
            } catch (err: Exception) {
                val fsErr = generateSequence<Throwable>(err) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION &&
                    (role == UserRole.ADMIN || role == UserRole.PERPUSTAKAAN)
                ) {
                    val fallback = when (role) {
                        UserRole.ADMIN -> if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                            db.collection(path)
                        } else {
                            db.collection(path).whereArrayContains("adminEmails", cleanEmail)
                        }
                        UserRole.PERPUSTAKAAN -> db.collection(path)
                            .whereArrayContains("libraryEmails", cleanEmail)
                        else -> primaryQuery
                    }
                    fallback.get().await()
                } else {
                    throw err
                }
            }
            if (auth.currentUser?.uid != uid) return Result.success(emptyList())
            val books = snap.toObjects(LibraryBook::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.active }
                .sortedWith(compareBy({ it.title.lowercase() }, { it.bookCode.lowercase() }))
            Result.success(books)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { unwrapAndLog(e, OperationType.LIST, path) }
            Result.failure(e)
        }
    }

    fun observeBookLoansForRole(role: UserRole, email: String): Flow<List<BookLoan>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        val cleanEmail = email.trim().lowercase()
        if (role == UserRole.WALI_KELAS || role == UserRole.GURU_BK) {
            return flowOf(emptyList())
        }
        return flow {
            val uid = requireUserId()
            val baseQuery: Query = when (role) {
                UserRole.ADMIN -> if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    db.collection("book_loans")
                } else {
                    db.collection("book_loans").whereArrayContains("adminEmails", cleanEmail)
                }
                UserRole.PERPUSTAKAAN -> db.collection("book_loans")
                    .whereArrayContains("libraryEmails", cleanEmail)
                UserRole.SISWA -> db.collection("book_loans")
                    .whereEqualTo("studentEmail", cleanEmail)
                UserRole.WALI_KELAS, UserRole.GURU_BK -> return@flow
            }
            val limitCount = if (role == UserRole.SISWA) 100L else 300L
            val primaryQuery = baseQuery
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
            snapshotsWithIndexFallback(primaryQuery, baseQuery)
                .map { snap ->
                    snap.toObjects(BookLoan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending {
                            val sec = it.createdAt?.seconds ?: 0L
                            "%012d_%s_%s".format(sec, it.loanDateKey, it.loanTimeWib)
                        }
                }
                .catch { err ->
                    if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "book_loans")
                    throw err
                }
                .collect { emit(it) }
        }
    }

    fun observeFaceDevicesForAdmin(email: String): Flow<List<FaceDevice>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        val cleanEmail = email.trim().lowercase()
        return flow {
            val uid = requireUserId()
            val query = if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                db.collection("face_devices")
            } else {
                db.collection("face_devices").whereArrayContains("adminEmails", cleanEmail)
            }
            query.snapshots()
                .map { snap ->
                    snap.toObjects(FaceDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { err ->
                    if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "face_devices")
                    throw err
                }
                .collect { emit(it) }
        }
    }

    fun observeDeviceEventsForAdmin(email: String): Flow<List<DeviceFaceEvent>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        val cleanEmail = email.trim().lowercase()
        return flow {
            val uid = requireUserId()
            val baseQuery = if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                db.collection("device_scan_events")
            } else {
                db.collection("device_scan_events").whereArrayContains("adminEmails", cleanEmail)
            }
            val primaryQuery = baseQuery
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100L)
            snapshotsWithIndexFallback(primaryQuery, baseQuery)
                .map { snap ->
                    snap.toObjects(DeviceFaceEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending {
                            val sec = it.createdAt?.seconds ?: 0L
                            "%012d_%s_%s".format(sec, it.dateKey, it.eventTimeWib)
                        }
                        .take(100)
                }
                .catch { err ->
                    if (auth.currentUser?.uid == uid) unwrapAndLog(err, OperationType.LIST, "device_scan_events")
                    throw err
                }
                .collect { emit(it) }
        }
    }

    fun observeG7LogsForRole(
        role: UserRole,
        email: String,
        monthKey: String? = null
    ): Flow<List<G7KaihLog>> {
        if (role == UserRole.PERPUSTAKAAN) return flowOf(emptyList())
        val cleanMonth = monthKey?.trim()?.takeIf { it.isNotBlank() }
        val cleanEmail = email.trim().lowercase()
        val g7Dao = localDb?.g7KaihDao()
        if (g7Dao == null) {
            return flow {
                if (auth.currentUser == null) {
                    emit(emptyList())
                    return@flow
                }
                val uid = requireUserId()
                val primary = buildMonthScopedQuery("g7kaih_logs", role, cleanEmail, "studentEmail", cleanMonth)
                val fallback = buildRoleScopedQuery("g7kaih_logs", role, cleanEmail, "studentEmail")
                snapshotsWithIndexFallback(primary, fallback)
                    .map { snap ->
                        snap.toObjects(G7KaihLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { cleanMonth == null || it.monthKey == cleanMonth }
                    }
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, "g7kaih_logs")
                        throw error
                    }
                    .collect { emit(it) }
            }
        }
        if (auth.currentUser == null) {
            return g7Dao.observeAll().map { entities ->
                entities.filter {
                    (cleanMonth == null || it.monthKey == cleanMonth) &&
                        matchesRoleScope(
                            it.studentEmail,
                            it.waliKelasEmail,
                            it.bkEmails,
                            it.adminEmails,
                            role,
                            cleanEmail
                        )
                }.map { it.toDomain() }
            }
        }
        return channelFlow {
            val uid = requireUserId()
            val syncJob = launch {
                val primary = buildMonthScopedQuery("g7kaih_logs", role, cleanEmail, "studentEmail", cleanMonth)
                val fallback = buildRoleScopedQuery("g7kaih_logs", role, cleanEmail, "studentEmail")
                snapshotsWithIndexFallback(primary, fallback)
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) {
                            runCatching { unwrapAndLog(error, OperationType.LIST, "g7kaih_logs") }
                        }
                    }
                    .collect { snapshot ->
                        val remote = snapshot.toObjects(
                            G7KaihLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        val pendingIds = g7Dao.getPendingIds().toSet()
                        val toUpsert = remote
                            .filter { it.id !in pendingIds }
                            .map { it.toEntity(pendingSync = false) }
                        if (toUpsert.isNotEmpty()) {
                            g7Dao.upsertAll(toUpsert)
                        }
                        if (!snapshot.metadata.isFromCache) {
                            val remoteIds = remote.map { it.id }.toSet()
                            g7Dao.getSyncedSnapshots()
                                .filter {
                                    (cleanMonth == null || it.monthKey == cleanMonth) &&
                                        matchesRoleScope(
                                            it.studentEmail,
                                            it.waliKelasEmail,
                                            it.bkEmails,
                                            it.adminEmails,
                                            role,
                                            cleanEmail
                                        )
                                }
                                .filter { it.id !in remoteIds }
                                .forEach { stale -> g7Dao.deleteSyncedById(stale.id) }
                        }
                    }
            }
            g7Dao.observeAll()
                .map { entities ->
                    entities.filter {
                        (cleanMonth == null || it.monthKey == cleanMonth) &&
                            matchesRoleScope(
                                it.studentEmail,
                                it.waliKelasEmail,
                                it.bkEmails,
                                it.adminEmails,
                                role,
                                cleanEmail
                            )
                    }.map { it.toDomain() }
                }
                .collect { send(it) }
            syncJob.cancel()
        }
    }

    fun observeTodayG7LogsForLibrary(email: String, dateKey: String): Flow<List<G7KaihLog>> {
        val cleanEmail = email.trim().lowercase()
        val g7Dao = localDb?.g7KaihDao()
        if (g7Dao == null) {
            return flow {
                if (auth.currentUser == null) {
                    emit(emptyList())
                    return@flow
                }
                val uid = requireUserId()
                val primary = db.collection("g7kaih_logs")
                    .whereArrayContains("libraryEmails", cleanEmail)
                    .whereEqualTo("dateKey", dateKey)
                val fallback = db.collection("g7kaih_logs")
                    .whereArrayContains("libraryEmails", cleanEmail)
                snapshotsWithIndexFallback(primary, fallback)
                    .map { snap ->
                        snap.toObjects(G7KaihLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { it.dateKey == dateKey }
                    }
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, "g7kaih_logs")
                        throw error
                    }
                    .collect { emit(it) }
            }
        }
        if (auth.currentUser == null) {
            return g7Dao.observeAll().map { entities ->
                entities.filter {
                    it.dateKey == dateKey &&
                        it.libraryEmails.any { e -> e.equals(cleanEmail, ignoreCase = true) }
                }.map { it.toDomain() }
            }
        }
        return channelFlow {
            val uid = requireUserId()
            val syncJob = launch {
                val primary = db.collection("g7kaih_logs")
                    .whereArrayContains("libraryEmails", cleanEmail)
                    .whereEqualTo("dateKey", dateKey)
                val fallback = db.collection("g7kaih_logs")
                    .whereArrayContains("libraryEmails", cleanEmail)
                snapshotsWithIndexFallback(primary, fallback)
                    .catch { error ->
                        if (auth.currentUser?.uid == uid) {
                            runCatching { unwrapAndLog(error, OperationType.LIST, "g7kaih_logs") }
                        }
                    }
                    .collect { snapshot ->
                        val remote = snapshot.toObjects(
                            G7KaihLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).filter { it.dateKey == dateKey }
                        val pendingIds = g7Dao.getPendingIds().toSet()
                        val toUpsert = remote
                            .filter { it.id !in pendingIds }
                            .map { it.toEntity(pendingSync = false) }
                        if (toUpsert.isNotEmpty()) {
                            g7Dao.upsertAll(toUpsert)
                        }
                    }
            }
            g7Dao.observeAll()
                .map { entities ->
                    entities.filter {
                        it.dateKey == dateKey &&
                            it.libraryEmails.any { e -> e.equals(cleanEmail, ignoreCase = true) }
                    }.map { it.toDomain() }
                }
                .collect { send(it) }
            syncJob.cancel()
        }
    }

    fun observePendingSyncCount(): Flow<Int> {
        val dbLocal = localDb ?: return flowOf(0)
        return combine(
            dbLocal.attendanceDao().observePendingCount(),
            dbLocal.g7KaihDao().observePendingCount()
        ) { attPending, g7Pending -> attPending + g7Pending }
    }

    private fun buildRoleScopedQuery(
        collection: String,
        role: UserRole,
        cleanEmail: String,
        studentEmailField: String
    ): Query = when (role) {
        UserRole.ADMIN -> {
            if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                db.collection(collection)
            } else {
                db.collection(collection).whereArrayContains("adminEmails", cleanEmail)
            }
        }
        UserRole.GURU_BK -> db.collection(collection).whereArrayContains("bkEmails", cleanEmail)
        UserRole.WALI_KELAS -> db.collection(collection).whereEqualTo("waliKelasEmail", cleanEmail)
        UserRole.PERPUSTAKAAN -> db.collection(collection).whereArrayContains("libraryEmails", cleanEmail)
        UserRole.SISWA -> db.collection(collection).whereEqualTo(studentEmailField, cleanEmail)
    }

    private fun buildMonthScopedQuery(
        collection: String,
        role: UserRole,
        cleanEmail: String,
        studentEmailField: String,
        monthKey: String?
    ): Query {
        val base = buildRoleScopedQuery(collection, role, cleanEmail, studentEmailField)
        val cleanMonth = monthKey?.trim().orEmpty()
        return if (cleanMonth.isNotBlank()) {
            base.whereEqualTo("monthKey", cleanMonth)
        } else {
            base
        }
    }

    private fun snapshotsWithIndexFallback(
        primaryQuery: Query,
        fallbackQuery: Query
    ): Flow<com.google.firebase.firestore.QuerySnapshot> = primaryQuery.snapshots().catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            emitAll(fallbackQuery.snapshots())
        } else {
            throw error
        }
    }

    private fun matchesRoleScope(
        recordStudentEmail: String,
        waliKelasEmail: String,
        bkEmails: List<String>,
        adminEmails: List<String>,
        role: UserRole,
        cleanEmail: String,
        libraryEmails: List<String> = emptyList()
    ): Boolean = when (role) {
        UserRole.ADMIN -> cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL ||
            adminEmails.any { it.equals(cleanEmail, ignoreCase = true) }
        UserRole.GURU_BK -> bkEmails.any { it.equals(cleanEmail, ignoreCase = true) }
        UserRole.WALI_KELAS -> waliKelasEmail.equals(cleanEmail, ignoreCase = true)
        UserRole.PERPUSTAKAAN -> recordStudentEmail.equals(cleanEmail, ignoreCase = true) ||
            libraryEmails.any { it.equals(cleanEmail, ignoreCase = true) }
        UserRole.SISWA -> recordStudentEmail.equals(cleanEmail, ignoreCase = true)
    }

    private fun <T> observeRoleScopedQuery(
        collection: String,
        role: UserRole,
        email: String,
        studentEmailField: String,
        clazz: Class<T>,
        limitCount: Long? = null
    ): Flow<List<T>> = flow {
        if (auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        val cleanEmail = email.trim().lowercase()
        val baseQuery = buildRoleScopedQuery(collection, role, cleanEmail, studentEmailField)
        val queryFlow = if (limitCount != null && limitCount > 0L) {
            val primaryQuery = baseQuery
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
            snapshotsWithIndexFallback(primaryQuery, baseQuery)
        } else {
            baseQuery.snapshots()
        }
        queryFlow
            .map { snapshot ->
                snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                if (auth.currentUser?.uid == uid) unwrapAndLog(error, OperationType.LIST, collection)
                throw error
            }
            .collect { emit(it) }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, op, path, auth)
        }
    }

    private fun isTransientNetworkFailure(error: Throwable): Boolean {
        if (error is TimeoutCancellationException || error is IOException) return true
        val firestoreErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull() ?: return false
        return firestoreErr.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
            firestoreErr.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
            firestoreErr.code == FirebaseFirestoreException.Code.ABORTED
    }

    suspend fun initializeSchoolConfig(
        schoolName: String = "SMP Negeri 3 Ponggok",
        latitude: Double = -8.0219,
        longitude: Double = 112.1489
    ): Result<Unit> {
        val path = "school_config/main"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            val docRef = db.collection("school_config").document("main")
            val existing = docRef.get().await()
            if (existing.exists()) return Result.success(Unit)

            val adminList = listOf(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, email).distinct()
            val payload = mapOf(
                "schoolName" to schoolName.trim().ifBlank { "SMP Negeri 3 Ponggok" }.take(120),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "radiusMeters" to 150L,
                "geofenceEnabled" to true,
                "regionName" to "Kab. Blitar (WIB)",
                "subuhTime" to "04:05",
                "dzuhurTime" to "11:32",
                "asharTime" to "14:54",
                "maghribTime" to "17:38",
                "isyaTime" to "18:50",
                "wakeUpStartTime" to "04:00",
                "wakeUpEndTime" to "05:30",
                "wakeUpTimeLocked" to true,
                "exerciseFreeTime" to true,
                "exerciseStartTime" to "05:30",
                "exerciseEndTime" to "07:00",
                "mealTimeLocked" to true,
                "breakfastStartTime" to "06:00",
                "breakfastEndTime" to "10:00",
                "lunchStartTime" to "11:00",
                "lunchEndTime" to "15:00",
                "dinnerStartTime" to "17:00",
                "dinnerEndTime" to "19:00",
                "studyTimeLocked" to false,
                "studyStartTime" to "19:00",
                "studyEndTime" to "21:00",
                "communityPhotoRequired" to true,
                "sleepStartTime" to "20:00",
                "sleepEndTime" to "22:00",
                "sleepTimeLocked" to true,
                "attendanceCheckInStartTime" to "06:00",
                "attendanceCheckInEndTime" to "07:15",
                "attendanceCheckOutStartTime" to "13:30",
                "attendanceCheckOutEndTime" to "16:30",
                "attendanceTimeLocked" to false,
                "g7NotificationsEnabled" to true,
                "dzuhurAttendanceEnabled" to true,
                "healthyMenuSelectionEnabled" to true,
                "healthyMealMenuOptions" to emptyList<String>(),
                "ownerUid" to uid,
                "ownerEmail" to email,
                "adminEmails" to adminList,
                "bkEmails" to emptyList<String>(),
                "waliEmails" to emptyList<String>(),
                "libraryEmails" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            val existingPrimaryAcc = db.collection("accounts")
                .whereEqualTo("email", email)
                .limit(1)
                .get()
                .await()
            if (existingPrimaryAcc.isEmpty) {
                val adminPayload = mapOf(
                    "fullName" to (auth.currentUser?.displayName?.trim()?.takeIf { it.length >= 2 } ?: "Admin Utama Sekolah").take(100),
                    "username" to "admin",
                    "webPasswordHash" to "",
                    "email" to email.take(150),
                    "role" to UserRole.ADMIN.name,
                    "identityNumber" to "",
                    "className" to "",
                    "religion" to "Islam",
                    "gender" to "Laki-laki",
                    "faceEnrolled" to false,
                    "barcodeValue" to "",
                    "studentCardEnabled" to false,
                    "active" to true,
                    "waliKelasEmail" to "",
                    "bkEmails" to emptyList<String>(),
                    "adminEmails" to adminList,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("accounts").document("admin_utama").set(adminPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateSchoolConfig(config: SchoolConfig): Result<Unit> {
        val path = "school_config/main"
        return try {
            val uid = requireUserId()
            val email = requireUserEmail()
            require(config.schoolName.trim().length in 2..120) { "Nama sekolah harus 2-120 karakter." }
            require(config.latitude in -90.0..90.0) { "Latitude harus antara -90.0 hingga 90.0." }
            require(config.longitude in -180.0..180.0) { "Longitude harus antara -180.0 hingga 180.0." }
            require(config.radiusMeters in 20L..5000L) { "Radius lokasi harus antara 20 - 5000 meter." }
            val cleanRegion = config.regionName.trim().take(80)
            require(cleanRegion.length >= 2) { "Nama daerah jadwal shalat minimal 2 karakter." }
            val subuh = requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(config.subuhTime)) {
                "Format jam Subuh harus JJ:MM (contoh 04:05)."
            }
            val dzuhur = requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(config.dzuhurTime)) {
                "Format jam Dzuhur harus JJ:MM (contoh 11:32)."
            }
            val ashar = requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(config.asharTime)) {
                "Format jam Ashar harus JJ:MM (contoh 14:54)."
            }
            val maghrib = requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(config.maghribTime)) {
                "Format jam Maghrib harus JJ:MM (contoh 17:38)."
            }
            val isya = requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(config.isyaTime)) {
                "Format jam Isya harus JJ:MM (contoh 18:50)."
            }

            fun reqHhMm(raw: String, label: String): String {
                return requireNotNull(TimeAndPrayerUtils.normalizeTimeHhMm(raw)) {
                    "Format jam $label harus JJ:MM (contoh 05:30)."
                }
            }
            fun reqRange(startRaw: String, endRaw: String, label: String): Pair<String, String> {
                val s = reqHhMm(startRaw, "$label mulai")
                val e = reqHhMm(endRaw, "$label selesai")
                val sMin = TimeAndPrayerUtils.toMinutesOfDay(s) ?: 0
                val eMin = TimeAndPrayerUtils.toMinutesOfDay(e) ?: 0
                require(eMin >= sMin) { "Jam selesai $label tidak boleh lebih awal dari jam mulai." }
                return s to e
            }

            val (wakeStart, wakeEnd) = reqRange(config.wakeUpStartTime, config.wakeUpEndTime, "Bangun Pagi")
            val (exStart, exEnd) = reqRange(config.exerciseStartTime, config.exerciseEndTime, "Berolahraga")
            val (bfStart, bfEnd) = reqRange(config.breakfastStartTime, config.breakfastEndTime, "Makan Pagi")
            val (lunchStart, lunchEnd) = reqRange(config.lunchStartTime, config.lunchEndTime, "Makan Siang")
            val (dinnerStart, dinnerEnd) = reqRange(config.dinnerStartTime, config.dinnerEndTime, "Makan Malam")
            val (studyStart, studyEnd) = reqRange(config.studyStartTime, config.studyEndTime, "Gemar Belajar")
            val (sleepStart, sleepEnd) = reqRange(config.sleepStartTime, config.sleepEndTime, "Tidur Cepat")
            val (attInStart, attInEnd) = reqRange(
                config.attendanceCheckInStartTime,
                config.attendanceCheckInEndTime,
                "Presensi Datang"
            )
            val (attOutStart, attOutEnd) = reqRange(
                config.attendanceCheckOutStartTime,
                config.attendanceCheckOutEndTime,
                "Presensi Pulang"
            )

            val admins = (config.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + email)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val bks = config.bkEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            val walis = config.waliEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)
            val libraries = config.libraryEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            val healthyMenus = config.healthyMealMenuOptions
                .map { it.trim().take(120) }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(40)

            val commonFields = mapOf(
                "schoolName" to config.schoolName.trim().take(120),
                "latitude" to config.latitude.coerceIn(-90.0, 90.0),
                "longitude" to config.longitude.coerceIn(-180.0, 180.0),
                "radiusMeters" to config.radiusMeters.coerceIn(20L, 5000L),
                "geofenceEnabled" to config.geofenceEnabled,
                "regionName" to cleanRegion,
                "subuhTime" to subuh,
                "dzuhurTime" to dzuhur,
                "asharTime" to ashar,
                "maghribTime" to maghrib,
                "isyaTime" to isya,
                "wakeUpStartTime" to wakeStart,
                "wakeUpEndTime" to wakeEnd,
                "wakeUpTimeLocked" to config.wakeUpTimeLocked,
                "exerciseFreeTime" to config.exerciseFreeTime,
                "exerciseStartTime" to exStart,
                "exerciseEndTime" to exEnd,
                "mealTimeLocked" to config.mealTimeLocked,
                "breakfastStartTime" to bfStart,
                "breakfastEndTime" to bfEnd,
                "lunchStartTime" to lunchStart,
                "lunchEndTime" to lunchEnd,
                "dinnerStartTime" to dinnerStart,
                "dinnerEndTime" to dinnerEnd,
                "studyTimeLocked" to config.studyTimeLocked,
                "studyStartTime" to studyStart,
                "studyEndTime" to studyEnd,
                "communityPhotoRequired" to config.communityPhotoRequired,
                "sleepStartTime" to sleepStart,
                "sleepEndTime" to sleepEnd,
                "sleepTimeLocked" to config.sleepTimeLocked,
                "attendanceCheckInStartTime" to attInStart,
                "attendanceCheckInEndTime" to attInEnd,
                "attendanceCheckOutStartTime" to attOutStart,
                "attendanceCheckOutEndTime" to attOutEnd,
                "attendanceTimeLocked" to config.attendanceTimeLocked,
                "g7NotificationsEnabled" to config.g7NotificationsEnabled,
                "dzuhurAttendanceEnabled" to config.dzuhurAttendanceEnabled,
                "healthyMenuSelectionEnabled" to config.healthyMenuSelectionEnabled,
                "healthyMealMenuOptions" to healthyMenus,
                "adminEmails" to admins,
                "bkEmails" to bks,
                "waliEmails" to walis,
                "libraryEmails" to libraries,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val docRef = db.collection("school_config").document("main")
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = commonFields + mapOf(
                    "ownerUid" to uid,
                    "ownerEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(commonFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setG7KaihNotificationsEnabled(enabled: Boolean): Result<Unit> {
        val path = "school_config/main"
        return try {
            requireUserId()
            db.collection("school_config").document("main").update(
                mapOf(
                    "g7NotificationsEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setDzuhurAttendanceEnabled(enabled: Boolean): Result<Unit> {
        val path = "school_config/main"
        return try {
            requireUserId()
            db.collection("school_config").document("main").update(
                mapOf(
                    "dzuhurAttendanceEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setHealthyMenuSelectionEnabled(enabled: Boolean): Result<Unit> {
        val path = "school_config/main"
        return try {
            requireUserId()
            db.collection("school_config").document("main").update(
                mapOf(
                    "healthyMenuSelectionEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun saveUserAccount(
        existingAccount: UserAccount?,
        fullName: String,
        username: String,
        email: String,
        role: UserRole,
        identityNumber: String,
        className: String,
        religion: String,
        gender: String,
        schoolConfig: SchoolConfig?,
        allAccounts: List<UserAccount>,
        webPassword: String = ""
    ): Result<Unit> {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim().lowercase().replace("\\s+".toRegex(), "").take(50)
        val cleanEmail = email.trim().lowercase()
        val cleanClass = className.trim().uppercase()
        val cleanIdentity = identityNumber.trim()
        val docId = existingAccount?.id?.takeIf { it.isNotBlank() }
            ?: "${role.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "accounts/$docId"

        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(cleanName.length in 2..100) { "Nama lengkap harus 2-100 karakter." }
            require(cleanEmail.contains("@") && cleanEmail.length in 5..150) { "Format email Google tidak valid." }
            if (cleanUsername.isNotBlank()) {
                require(cleanUsername.length >= 3) { "Username login minimal 3 karakter." }
                require(cleanUsername.matches(Regex("^[a-z0-9._-]+$"))) {
                    "Username hanya boleh berisi huruf kecil, angka, titik, garis bawah, atau tanda hubung."
                }
            }
            val duplicate = allAccounts.firstOrNull {
                it.email.equals(cleanEmail, ignoreCase = true) && it.id != existingAccount?.id
            }
            require(duplicate == null) {
                "Email $cleanEmail sudah terdaftar sebagai ${duplicate?.roleEnum()?.label} (${duplicate?.fullName})."
            }
            if (cleanUsername.isNotBlank()) {
                val duplicateUsername = allAccounts.firstOrNull {
                    it.username.equals(cleanUsername, ignoreCase = true) && it.id != existingAccount?.id
                }
                require(duplicateUsername == null) {
                    "Username @$cleanUsername sudah digunakan oleh ${duplicateUsername?.fullName} (${duplicateUsername?.roleEnum()?.label})."
                }
            }
            val isBootstrappedExisting = existingAccount?.email
                ?.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) == true
            if (isBootstrappedExisting) {
                require(role == UserRole.ADMIN && cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    "Email dan peran Admin utama tidak dapat diubah."
                }
            }
            if (role == UserRole.SISWA || role == UserRole.WALI_KELAS) {
                require(cleanClass.isNotBlank()) { "Kelas wajib diisi untuk Siswa dan Wali Kelas." }
            }
            val cleanWebPassword = webPassword
            if (cleanWebPassword.isNotBlank()) {
                require(cleanWebPassword.length >= 6) { "Kata sandi login minimal 6 karakter." }
            }
            val resolvedPasswordHash = when {
                cleanWebPassword.isNotBlank() -> withContext(Dispatchers.Default) {
                    PasswordHasher.hashWebPassword(cleanWebPassword)
                }
                else -> existingAccount?.webPasswordHash ?: ""
            }

            val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                .get().await().toObject(SchoolConfig::class.java)

            val previousEmail = existingAccount?.email?.trim()?.lowercase()
            val removePrevFromAdmins = previousEmail != null &&
                previousEmail != AppConstants.BOOTSTRAPPED_ADMIN_EMAIL &&
                previousEmail != callerEmail &&
                (role != UserRole.ADMIN || previousEmail != cleanEmail)
            val removePrevFromBks = previousEmail != null &&
                (role != UserRole.GURU_BK || previousEmail != cleanEmail)
            val removePrevFromWalis = previousEmail != null &&
                (role != UserRole.WALI_KELAS || previousEmail != cleanEmail)
            val removePrevFromLibraries = previousEmail != null &&
                (role != UserRole.PERPUSTAKAAN || previousEmail != cleanEmail)

            val baseAdminsList = ((effectiveConfig?.adminEmails ?: emptyList())
                .filterNot { removePrevFromAdmins && it.equals(previousEmail, ignoreCase = true) } +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail +
                allAccounts.filter { it.id != existingAccount?.id && it.role == UserRole.ADMIN.name && it.active }
                    .map { it.email } +
                if (role == UserRole.ADMIN && (existingAccount?.active != false)) listOf(cleanEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            require(baseAdminsList.size <= 20) { "Maksimal 20 akun Admin aktif yang dapat didaftarkan." }
            val baseAdmins = baseAdminsList.take(20)

            val baseBksList = ((effectiveConfig?.bkEmails ?: emptyList())
                .filterNot { removePrevFromBks && it.equals(previousEmail, ignoreCase = true) } +
                allAccounts.filter { it.id != existingAccount?.id && it.role == UserRole.GURU_BK.name && it.active }
                    .map { it.email } +
                if (role == UserRole.GURU_BK && (existingAccount?.active != false)) listOf(cleanEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            require(baseBksList.size <= 30) { "Maksimal 30 akun Guru BK aktif yang dapat didaftarkan." }
            val baseBks = baseBksList.take(30)

            val baseWalis = ((effectiveConfig?.waliEmails ?: emptyList())
                .filterNot { removePrevFromWalis && it.equals(previousEmail, ignoreCase = true) } +
                allAccounts.filter { it.id != existingAccount?.id && it.role == UserRole.WALI_KELAS.name && it.active }
                    .map { it.email } +
                if (role == UserRole.WALI_KELAS && (existingAccount?.active != false)) listOf(cleanEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)

            val baseLibrariesList = ((effectiveConfig?.libraryEmails ?: emptyList())
                .filterNot { removePrevFromLibraries && it.equals(previousEmail, ignoreCase = true) } +
                allAccounts.filter { it.id != existingAccount?.id && it.role == UserRole.PERPUSTAKAAN.name && it.active }
                    .map { it.email } +
                if (role == UserRole.PERPUSTAKAAN && (existingAccount?.active != false)) listOf(cleanEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            require(baseLibrariesList.size <= 30) { "Maksimal 30 akun Perpustakaan aktif yang dapat didaftarkan." }
            val baseLibraries = baseLibrariesList.take(30)

            val waliEmail = when (role) {
                UserRole.WALI_KELAS -> cleanEmail
                UserRole.SISWA -> allAccounts.firstOrNull {
                    it.role == UserRole.WALI_KELAS.name && it.className.equals(cleanClass, ignoreCase = true)
                }?.email?.lowercase() ?: ""
                else -> ""
            }

            val studentLibraries = if (role == UserRole.SISWA) baseLibraries else emptyList()
            val cleanReligion = religion.trim().ifBlank { "Islam" }.take(30)
            val cleanGender = gender.trim().ifBlank { "Laki-laki" }.take(20)
            val mustChangeCredentialsFlag = when {
                cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL -> false
                existingAccount == null -> true
                cleanWebPassword.isNotBlank() && !cleanEmail.equals(callerEmail, ignoreCase = true) -> true
                else -> existingAccount.mustChangeCredentials
            }

            if (existingAccount == null) {
                val payload = mapOf(
                    "fullName" to cleanName.take(100),
                    "username" to cleanUsername,
                    "webPasswordHash" to resolvedPasswordHash,
                    "mustChangeCredentials" to mustChangeCredentialsFlag,
                    "email" to cleanEmail.take(150),
                    "role" to role.name,
                    "identityNumber" to cleanIdentity.take(40),
                    "className" to cleanClass.take(30),
                    "religion" to cleanReligion,
                    "gender" to cleanGender,
                    "faceEnrolled" to false,
                    "active" to true,
                    "waliKelasEmail" to waliEmail.take(150),
                    "bkEmails" to baseBks,
                    "adminEmails" to baseAdmins,
                    "libraryEmails" to studentLibraries,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("accounts").document(docId).set(payload).await()
            } else {
                val updates = mapOf(
                    "fullName" to cleanName.take(100),
                    "username" to cleanUsername,
                    "webPasswordHash" to resolvedPasswordHash,
                    "mustChangeCredentials" to mustChangeCredentialsFlag,
                    "email" to cleanEmail.take(150),
                    "role" to role.name,
                    "identityNumber" to cleanIdentity.take(40),
                    "className" to cleanClass.take(30),
                    "religion" to cleanReligion,
                    "gender" to cleanGender,
                    "waliKelasEmail" to waliEmail.take(150),
                    "bkEmails" to baseBks,
                    "adminEmails" to baseAdmins,
                    "libraryEmails" to studentLibraries,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("accounts").document(docId).update(updates).await()
            }
            val cachedAccount = (existingAccount ?: UserAccount()).copy(
                id = docId,
                fullName = cleanName.take(100),
                username = cleanUsername,
                webPasswordHash = resolvedPasswordHash,
                mustChangeCredentials = mustChangeCredentialsFlag,
                email = cleanEmail.take(150),
                role = role.name,
                identityNumber = cleanIdentity.take(40),
                className = cleanClass.take(30),
                religion = cleanReligion,
                gender = cleanGender,
                active = existingAccount?.active ?: true,
                waliKelasEmail = waliEmail.take(150),
                bkEmails = baseBks,
                adminEmails = baseAdmins,
                libraryEmails = studentLibraries
            )
            localDb?.sessionDao()?.upsertLoginAccounts(listOf(cachedAccount.toLoginAccountEntity()))

            // Propagate staff metadata so Admin, Wali Kelas, Guru BK & Perpustakaan immediately get synced permissions
            val affectsAdminOrBk = role == UserRole.GURU_BK ||
                role == UserRole.ADMIN ||
                existingAccount?.roleEnum() == UserRole.GURU_BK ||
                existingAccount?.roleEnum() == UserRole.ADMIN
            val affectsWali = role == UserRole.WALI_KELAS ||
                existingAccount?.roleEnum() == UserRole.WALI_KELAS
            val affectsLibrary = role == UserRole.PERPUSTAKAAN ||
                existingAccount?.roleEnum() == UserRole.PERPUSTAKAAN
            if ((affectsAdminOrBk || affectsWali || affectsLibrary) && effectiveConfig != null) {
                updateSchoolConfig(
                    effectiveConfig.copy(
                        bkEmails = baseBks,
                        adminEmails = baseAdmins,
                        waliEmails = baseWalis,
                        libraryEmails = baseLibraries
                    )
                )
            }
            if (affectsAdminOrBk || affectsLibrary) {
                syncStaffEmailsAcrossCollections(baseAdmins, baseBks, baseLibraries)
            } else if (role == UserRole.WALI_KELAS) {
                syncWaliKelasForClass(cleanClass, cleanEmail, allAccounts)
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingAccount == null) OperationType.CREATE else OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun importAccountsBulk(
        rows: List<ParsedAccountRow>,
        schoolConfig: SchoolConfig?,
        allAccounts: List<UserAccount>
    ): Result<BulkImportSummary> {
        val path = "accounts"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(rows.isNotEmpty()) { "Tidak ada baris akun valid untuk diimpor." }

            // Deduplicate by email (latest row wins) and protect bootstrapped admin role
            val normalizedRows = linkedMapOf<String, ParsedAccountRow>()
            for (row in rows) {
                val cleanEmail = row.email.trim().lowercase()
                val safeRole = if (cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL.lowercase()) {
                    UserRole.ADMIN
                } else {
                    row.role
                }
                normalizedRows[cleanEmail] = row.copy(email = cleanEmail, role = safeRole)
            }
            val uniqueRows = normalizedRows.values.toList()
            val existingByEmail = allAccounts.associateBy { it.email.trim().lowercase() }

            val baseAdmins = ((schoolConfig?.adminEmails ?: emptyList()) +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail +
                allAccounts.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email } +
                uniqueRows.filter { it.role == UserRole.ADMIN && (existingByEmail[it.email]?.active != false) }.map { it.email })
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

            val baseBks = ((schoolConfig?.bkEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email } +
                uniqueRows.filter { it.role == UserRole.GURU_BK && (existingByEmail[it.email]?.active != false) }.map { it.email })
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            val baseWalis = ((schoolConfig?.waliEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.WALI_KELAS.name && it.active }.map { it.email } +
                uniqueRows.filter { it.role == UserRole.WALI_KELAS && (existingByEmail[it.email]?.active != false) }.map { it.email })
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)

            val baseLibraries = ((schoolConfig?.libraryEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }.map { it.email } +
                uniqueRows.filter { it.role == UserRole.PERPUSTAKAAN && (existingByEmail[it.email]?.active != false) }.map { it.email })
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            val waliByClass = mutableMapOf<String, String>()
            allAccounts.filter { it.role == UserRole.WALI_KELAS.name && it.className.isNotBlank() }
                .forEach { waliByClass[it.className.trim().uppercase()] = it.email.trim().lowercase() }
            uniqueRows.filter { it.role == UserRole.WALI_KELAS && it.className.isNotBlank() }
                .forEach { waliByClass[it.className.trim().uppercase()] = it.email }

            // Validate username uniqueness across all roles before hashing & writing
            val usedUsernames = mutableMapOf<String, String>()
            allAccounts.forEach { acc ->
                val u = acc.username.trim().lowercase()
                if (u.isNotBlank()) {
                    usedUsernames[u] = acc.email.trim().lowercase()
                }
            }
            for (row in uniqueRows) {
                val u = row.username.trim().lowercase().replace("\\s+".toRegex(), "").take(50)
                if (u.isNotBlank()) {
                    require(u.length >= 3 && u.matches(Regex("^[a-z0-9._-]+$"))) {
                        "Username '$u' untuk ${row.fullName} minimal 3 karakter dan hanya huruf/angka/./_/-."
                    }
                    val existingOwner = usedUsernames[u]
                    require(existingOwner == null || existingOwner == row.email) {
                        "Username @$u bentrok dengan akun lain ($existingOwner)."
                    }
                    usedUsernames[u] = row.email
                }
            }

            // Hash any provided login passwords off the main thread (all roles)
            val hashedPasswords = withContext(Dispatchers.Default) {
                uniqueRows.associate { row ->
                    val existing = existingByEmail[row.email]
                    val hash = when {
                        row.webPassword.isNotBlank() -> {
                            require(row.webPassword.length >= 6) { "Kata sandi untuk ${row.fullName} minimal 6 karakter." }
                            PasswordHasher.hashWebPassword(row.webPassword)
                        }
                        else -> existing?.webPasswordHash ?: ""
                    }
                    row.email to hash
                }
            }

            var createdCount = 0
            var updatedCount = 0
            val importedWaliClasses = mutableMapOf<String, String>()
            val importedCachedEntities = mutableListOf<CachedLoginAccountEntity>()

            for (chunk in uniqueRows.chunked(350)) {
                val batch = db.batch()
                for (row in chunk) {
                    val existing = existingByEmail[row.email]
                    val cleanUsername = row.username.trim().lowercase().replace("\\s+".toRegex(), "").take(50)
                    val cleanClass = row.className.trim().uppercase().take(30)
                    val cleanReligion = row.religion.trim().ifBlank { "Islam" }.take(30)
                    val cleanGender = row.gender.trim().ifBlank { "Laki-laki" }.take(20)
                    val waliEmail = when (row.role) {
                        UserRole.WALI_KELAS -> {
                            if (cleanClass.isNotBlank()) importedWaliClasses[cleanClass] = row.email
                            row.email
                        }
                        UserRole.SISWA -> waliByClass[cleanClass] ?: ""
                        else -> ""
                    }
                    val passwordHash = hashedPasswords[row.email].orEmpty()
                    val rowLibraries = if (row.role == UserRole.SISWA) baseLibraries else emptyList()
                    val mustChangeCreds = when {
                        row.email == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL -> false
                        existing == null -> true
                        row.webPassword.isNotBlank() && !row.email.equals(callerEmail, ignoreCase = true) -> true
                        else -> existing.mustChangeCredentials
                    }
                    val docId = if (existing == null) {
                        "${row.role.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    } else {
                        existing.id
                    }
                    if (existing == null) {
                        val payload = mapOf(
                            "fullName" to row.fullName.trim().take(100),
                            "username" to cleanUsername,
                            "webPasswordHash" to passwordHash,
                            "mustChangeCredentials" to mustChangeCreds,
                            "email" to row.email.take(150),
                            "role" to row.role.name,
                            "identityNumber" to row.identityNumber.trim().take(40),
                            "className" to cleanClass,
                            "religion" to cleanReligion,
                            "gender" to cleanGender,
                            "faceEnrolled" to false,
                            "active" to true,
                            "waliKelasEmail" to waliEmail.take(150),
                            "bkEmails" to baseBks,
                            "adminEmails" to baseAdmins,
                            "libraryEmails" to rowLibraries,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(db.collection("accounts").document(docId), payload)
                        createdCount++
                    } else {
                        val updates = mapOf(
                            "fullName" to row.fullName.trim().take(100),
                            "username" to cleanUsername,
                            "webPasswordHash" to passwordHash,
                            "mustChangeCredentials" to mustChangeCreds,
                            "email" to row.email.take(150),
                            "role" to row.role.name,
                            "identityNumber" to row.identityNumber.trim().take(40),
                            "className" to cleanClass,
                            "religion" to cleanReligion,
                            "gender" to cleanGender,
                            "waliKelasEmail" to waliEmail.take(150),
                            "bkEmails" to baseBks,
                            "adminEmails" to baseAdmins,
                            "libraryEmails" to rowLibraries,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.update(db.collection("accounts").document(docId), updates)
                        updatedCount++
                    }
                    importedCachedEntities.add(
                        (existing ?: UserAccount()).copy(
                            id = docId,
                            fullName = row.fullName.trim().take(100),
                            username = cleanUsername,
                            webPasswordHash = passwordHash,
                            mustChangeCredentials = mustChangeCreds,
                            email = row.email.take(150),
                            role = row.role.name,
                            identityNumber = row.identityNumber.trim().take(40),
                            className = cleanClass,
                            religion = cleanReligion,
                            gender = cleanGender,
                            active = existing?.active ?: true,
                            waliKelasEmail = waliEmail.take(150),
                            bkEmails = baseBks,
                            adminEmails = baseAdmins,
                            libraryEmails = rowLibraries
                        ).toLoginAccountEntity()
                    )
                }
                batch.commit().await()
            }
            if (importedCachedEntities.isNotEmpty()) {
                localDb?.sessionDao()?.upsertLoginAccounts(importedCachedEntities)
            }

            if (uniqueRows.any {
                    it.role == UserRole.GURU_BK ||
                        it.role == UserRole.ADMIN ||
                        it.role == UserRole.WALI_KELAS ||
                        it.role == UserRole.PERPUSTAKAAN
                } && schoolConfig != null
            ) {
                updateSchoolConfig(
                    schoolConfig.copy(
                        bkEmails = baseBks,
                        adminEmails = baseAdmins,
                        waliEmails = baseWalis,
                        libraryEmails = baseLibraries
                    )
                )
            }
            if (uniqueRows.any { it.role == UserRole.GURU_BK || it.role == UserRole.ADMIN || it.role == UserRole.PERPUSTAKAAN }) {
                syncStaffEmailsAcrossCollections(baseAdmins, baseBks, baseLibraries)
            }
            importedWaliClasses.forEach { (cls, waliEmail) ->
                syncWaliKelasForClass(cls, waliEmail, allAccounts)
            }

            Result.success(BulkImportSummary(created = createdCount, updated = updatedCount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    private suspend fun syncWaliKelasForClass(
        className: String,
        waliEmail: String,
        allAccounts: List<UserAccount>
    ) {
        val cleanClass = className.trim().uppercase()
        val cleanWali = waliEmail.trim().lowercase().take(150)
        if (cleanClass.isBlank()) return

        val targetStudents = allAccounts.filter {
            it.role == UserRole.SISWA.name &&
                it.className.equals(cleanClass, ignoreCase = true) &&
                !it.waliKelasEmail.equals(cleanWali, ignoreCase = true)
        }
        for (chunk in targetStudents.chunked(350)) {
            val batch = db.batch()
            chunk.forEach { stu ->
                batch.update(
                    db.collection("accounts").document(stu.id),
                    mapOf("waliKelasEmail" to cleanWali, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
        }

        val collections = listOf(
            "attendance_records",
            "leave_requests",
            "g7kaih_logs",
            "g7kaih_messages"
        )
        for (col in collections) {
            val snap = db.collection(col).get().await()
            val docsToUpdate = snap.documents.filter { doc ->
                val docClass = doc.getString("className").orEmpty().trim()
                val curWali = doc.getString("waliKelasEmail").orEmpty().trim().lowercase()
                docClass.equals(cleanClass, ignoreCase = true) && curWali != cleanWali
            }
            for (chunk in docsToUpdate.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "waliKelasEmail" to cleanWali,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    suspend fun syncLibraryPermissionsIfNeeded(
        schoolConfig: SchoolConfig,
        allAccounts: List<UserAccount>
    ): Result<Unit> {
        return try {
            requireUserId()
            val activeLibraries = (schoolConfig.libraryEmails +
                allAccounts.filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }.map { it.email })
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)
            val existingLibs = schoolConfig.libraryEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            if (activeLibraries != existingLibs) {
                updateSchoolConfig(schoolConfig.copy(libraryEmails = activeLibraries))
            }
            val admins = (schoolConfig.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val bks = schoolConfig.bkEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            syncStaffEmailsAcrossCollections(admins, bks, activeLibraries)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun syncStaffEmailsAcrossCollections(
        adminEmails: List<String>,
        bkEmails: List<String>,
        libraryEmails: List<String> = emptyList()
    ) {
        val collections = listOf(
            "accounts",
            "attendance_records",
            "leave_requests",
            "g7kaih_logs",
            "g7kaih_messages"
        )
        for (col in collections) {
            val snap = db.collection(col).get().await()
            val supportsLib = col == "accounts" || col == "g7kaih_logs"
            val docsToUpdate = snap.documents.filter { doc ->
                val curAdmins = (doc.get("adminEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val curBks = (doc.get("bkEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val targetLibs = when (col) {
                    "accounts" -> if (doc.getString("role") == UserRole.SISWA.name) libraryEmails else emptyList()
                    "g7kaih_logs" -> libraryEmails
                    else -> emptyList()
                }
                val curLibs = (doc.get("libraryEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                curAdmins != adminEmails || curBks != bkEmails || (supportsLib && curLibs != targetLibs)
            }
            for (chunk in docsToUpdate.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { doc ->
                    val updateMap = mutableMapOf<String, Any>(
                        "adminEmails" to adminEmails,
                        "bkEmails" to bkEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (col == "accounts") {
                        val targetLibs = if (doc.getString("role") == UserRole.SISWA.name) libraryEmails else emptyList()
                        updateMap["libraryEmails"] = targetLibs
                    } else if (col == "g7kaih_logs") {
                        updateMap["libraryEmails"] = libraryEmails
                    }
                    batch.update(doc.reference, updateMap)
                }
                batch.commit().await()
            }
        }
        val devSnap = db.collection("face_devices").get().await()
        val devToUpdate = devSnap.documents.filter { doc ->
            val curAdmins = (doc.get("adminEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            curAdmins != adminEmails
        }
        for (chunk in devToUpdate.chunked(350)) {
            val batch = db.batch()
            chunk.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf(
                        "adminEmails" to adminEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
        val libraryCollections = listOf("library_books", "book_loans")
        for (col in libraryCollections) {
            val snap = db.collection(col).get().await()
            val docsToUpdate = snap.documents.filter { doc ->
                val curAdmins = (doc.get("adminEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val curLibs = (doc.get("libraryEmails") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                curAdmins != adminEmails || curLibs != libraryEmails
            }
            for (chunk in docsToUpdate.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "adminEmails" to adminEmails,
                            "libraryEmails" to libraryEmails,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    suspend fun setAccountActive(
        account: UserAccount,
        active: Boolean,
        schoolConfig: SchoolConfig?,
        allAccounts: List<UserAccount>
    ): Result<Unit> {
        val path = "accounts/${account.id}"
        return try {
            requireUserId()
            val callerEmail = requireUserEmail()
            require(!account.email.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) || active) {
                "Akun Admin utama tidak dapat dinonaktifkan."
            }
            require(!account.email.equals(callerEmail, ignoreCase = true) || active) {
                "Anda tidak dapat menonaktifkan akun Anda sendiri yang sedang digunakan."
            }
            db.collection("accounts").document(account.id).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                .get().await().toObject(SchoolConfig::class.java)
            val staffRole = account.roleEnum()
            if ((staffRole == UserRole.ADMIN || staffRole == UserRole.GURU_BK || staffRole == UserRole.WALI_KELAS || staffRole == UserRole.PERPUSTAKAAN) && effectiveConfig != null) {
                val updatedAccounts = allAccounts.map { if (it.id == account.id) it.copy(active = active) else it }
                val targetEmail = account.email.trim().lowercase()
                val activeAdmins = (listOf(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, callerEmail) +
                    effectiveConfig.adminEmails.filterNot { !active && it.equals(targetEmail, ignoreCase = true) } +
                    updatedAccounts.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                val activeBks = (effectiveConfig.bkEmails.filterNot { !active && it.equals(targetEmail, ignoreCase = true) } +
                    updatedAccounts.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val activeWalis = (effectiveConfig.waliEmails.filterNot { !active && it.equals(targetEmail, ignoreCase = true) } +
                    updatedAccounts.filter { it.role == UserRole.WALI_KELAS.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)
                val activeLibraries = (effectiveConfig.libraryEmails.filterNot { !active && it.equals(targetEmail, ignoreCase = true) } +
                    updatedAccounts.filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                updateSchoolConfig(
                    effectiveConfig.copy(
                        adminEmails = activeAdmins,
                        bkEmails = activeBks,
                        waliEmails = activeWalis,
                        libraryEmails = activeLibraries
                    )
                )
                if (staffRole == UserRole.ADMIN || staffRole == UserRole.GURU_BK || staffRole == UserRole.PERPUSTAKAAN) {
                    syncStaffEmailsAcrossCollections(activeAdmins, activeBks, activeLibraries)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(
        account: UserAccount,
        schoolConfig: SchoolConfig?,
        allAccounts: List<UserAccount>
    ): Result<Unit> {
        val path = "accounts/${account.id}"
        return try {
            requireUserId()
            val callerEmail = requireUserEmail()
            require(account.id.isNotBlank()) { "ID akun tidak valid." }
            require(!account.email.equals(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
                "Akun Admin utama tidak dapat dihapus."
            }
            require(!account.email.equals(callerEmail, ignoreCase = true)) {
                "Anda tidak dapat menghapus akun Anda sendiri yang sedang digunakan."
            }
            db.collection("accounts").document(account.id).delete().await()
            localDb?.sessionDao()?.deleteLoginAccountById(account.id)

            val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                .get().await().toObject(SchoolConfig::class.java)
            val staffRole = account.roleEnum()
            if ((staffRole == UserRole.ADMIN || staffRole == UserRole.GURU_BK || staffRole == UserRole.WALI_KELAS || staffRole == UserRole.PERPUSTAKAAN) && effectiveConfig != null) {
                val remaining = allAccounts.filter { it.id != account.id }
                val deletedEmail = account.email.trim().lowercase()
                val activeAdmins = (listOf(AppConstants.BOOTSTRAPPED_ADMIN_EMAIL, callerEmail) +
                    effectiveConfig.adminEmails.filterNot { it.equals(deletedEmail, ignoreCase = true) } +
                    remaining.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                val activeBks = (effectiveConfig.bkEmails.filterNot { it.equals(deletedEmail, ignoreCase = true) } +
                    remaining.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val activeWalis = (effectiveConfig.waliEmails.filterNot { it.equals(deletedEmail, ignoreCase = true) } +
                    remaining.filter { it.role == UserRole.WALI_KELAS.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)
                val activeLibraries = (effectiveConfig.libraryEmails.filterNot { it.equals(deletedEmail, ignoreCase = true) } +
                    remaining.filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }.map { it.email.lowercase() })
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                updateSchoolConfig(
                    effectiveConfig.copy(
                        adminEmails = activeAdmins,
                        bkEmails = activeBks,
                        waliEmails = activeWalis,
                        libraryEmails = activeLibraries
                    )
                )
                if (staffRole == UserRole.ADMIN || staffRole == UserRole.GURU_BK || staffRole == UserRole.PERPUSTAKAAN) {
                    syncStaffEmailsAcrossCollections(activeAdmins, activeBks, activeLibraries)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun enrollStudentFace(
        studentId: String,
        embedding: List<Double>,
        facePhotoBase64: String
    ): Result<Unit> {
        val path = "accounts/$studentId"
        return try {
            requireUserId()
            require(studentId.isNotBlank()) { "ID siswa wajib diisi." }
            require(embedding.isNotEmpty() && embedding.size <= 128) { "Vektor wajah tidak valid." }
            require(facePhotoBase64.length <= 60000) { "Ukuran foto wajah terlalu besar." }

            db.collection("accounts").document(studentId).update(
                mapOf(
                    "faceEnrolled" to true,
                    "faceEmbedding" to embedding,
                    "facePhotoBase64" to facePhotoBase64,
                    "faceUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun clearStudentFace(studentId: String): Result<Unit> {
        val path = "accounts/$studentId"
        return try {
            requireUserId()
            db.collection("accounts").document(studentId).update(
                mapOf(
                    "faceEnrolled" to false,
                    "faceEmbedding" to emptyList<Double>(),
                    "facePhotoBase64" to "",
                    "faceUpdatedAt" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    private fun combineAttendanceNotes(
        existingNotes: String,
        newNotes: String,
        direction: AttendanceDirection? = null,
        replacePrefix: String? = direction?.let { "${it.label} (" }
    ): String {
        val existingParts = existingNotes.split(" | ").map { it.trim() }.filter { it.isNotBlank() }
        val newParts = newNotes.split(" | ").map { it.trim() }.filter { it.isNotBlank() }
        val filteredExisting = if (!replacePrefix.isNullOrBlank()) {
            existingParts.filterNot { it.startsWith(replacePrefix, ignoreCase = true) || newParts.contains(it) }
        } else {
            existingParts.filterNot { newParts.contains(it) }
        }
        return (filteredExisting + newParts).distinct().joinToString(" | ").take(300)
    }

    suspend fun recordFaceAttendance(
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        checkInTimeWib: String,
        faceMatchScore: Double,
        latitude: Double,
        longitude: Double,
        distanceMeters: Double,
        withinRadius: Boolean,
        recordedByName: String,
        notes: String = "Presensi pengenalan wajah terverifikasi",
        status: AttendanceStatus = AttendanceStatus.HADIR,
        direction: AttendanceDirection = AttendanceDirection.DATANG,
        resolvedWaliKelasEmail: String = student.waliKelasEmail,
        resolvedBkEmails: List<String> = student.bkEmails,
        resolvedAdminEmails: List<String> = student.adminEmails
    ): Result<OfflineWriteResult> {
        val recordId = "att_${student.id}_$dateKey"
        val path = "attendance_records/$recordId"
        return try {
            val attDao = localDb?.attendanceDao()
            val hasCloudAuth = auth.currentUser != null
            val uid = if (hasCloudAuth) {
                requireUserId()
            } else {
                checkNotNull(attDao) { "Pengguna harus masuk dengan Google terlebih dahulu." }
                "local_${student.id}"
            }
            val callerEmail = if (hasCloudAuth) {
                requireUserEmail()
            } else {
                student.waliKelasEmail.ifBlank { AppConstants.BOOTSTRAPPED_ADMIN_EMAIL }.trim().lowercase()
            }
            val admins = (resolvedAdminEmails + student.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val bks = (resolvedBkEmails + student.bkEmails)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            val waliEmail = resolvedWaliKelasEmail.ifBlank { student.waliKelasEmail }
                .trim().lowercase().take(150)

            val existingLocal = attDao?.getById(recordId)
            val cleanTime = checkInTimeWib.take(10)
            val resolvedCheckIn = if (direction == AttendanceDirection.DATANG) {
                cleanTime
            } else {
                existingLocal?.checkInTimeWib.orEmpty().take(10)
            }
            val resolvedCheckOut = if (direction == AttendanceDirection.PULANG) {
                cleanTime
            } else {
                existingLocal?.checkOutTimeWib.orEmpty().take(10)
            }
            val resolvedNotes = combineAttendanceNotes(
                existingNotes = existingLocal?.notes.orEmpty(),
                newNotes = notes,
                direction = direction
            )

            val localRecord = AttendanceRecord(
                id = recordId,
                studentAccountId = student.id,
                studentName = student.fullName.take(100),
                studentEmail = student.email.lowercase().take(150),
                studentNisn = student.identityNumber.take(40),
                className = student.className.ifBlank { "-" }.take(30),
                dateKey = dateKey,
                monthKey = monthKey,
                status = status.name,
                checkInTimeWib = resolvedCheckIn,
                checkOutTimeWib = resolvedCheckOut,
                dzuhurTimeWib = existingLocal?.dzuhurTimeWib.orEmpty().take(10),
                dzuhurOnTime = existingLocal?.dzuhurOnTime ?: false,
                faceMatchScore = faceMatchScore.coerceIn(0.0, 1.0),
                latitude = latitude.coerceIn(-90.0, 90.0),
                longitude = longitude.coerceIn(-180.0, 180.0),
                distanceMeters = distanceMeters.coerceIn(0.0, 1000000.0),
                withinRadius = withinRadius,
                recordedByUid = uid,
                recordedByName = recordedByName.ifBlank { "Admin" }.take(100),
                notes = resolvedNotes,
                waliKelasEmail = waliEmail,
                bkEmails = bks,
                adminEmails = admins
            )

            // Persist locally in Room immediately so UI reacts even with poor/no signal
            attDao?.upsert(localRecord.toEntity(pendingSync = true, fallbackId = recordId))

            if (!hasCloudAuth) {
                return Result.success(OfflineWriteResult(syncedToCloud = false))
            }

            return try {
                withTimeout(5000L) {
                    pushAttendanceRecordToFirestore(localRecord)
                }
                attDao?.markSynced(recordId)
                Result.success(OfflineWriteResult(syncedToCloud = true))
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException && attDao != null) {
                    Result.success(OfflineWriteResult(syncedToCloud = false))
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (attDao != null && isTransientNetworkFailure(e)) {
                    Result.success(OfflineWriteResult(syncedToCloud = false))
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    private suspend fun pushAttendanceRecordToFirestore(record: AttendanceRecord) {
        val docRef = db.collection("attendance_records").document(record.id)
        val existing = docRef.get().await()
        if (!existing.exists()) {
            val payload = mapOf(
                "studentAccountId" to record.studentAccountId,
                "studentName" to record.studentName.take(100),
                "studentEmail" to record.studentEmail.lowercase().take(150),
                "studentNisn" to record.studentNisn.take(40),
                "className" to record.className.ifBlank { "-" }.take(30),
                "dateKey" to record.dateKey,
                "monthKey" to record.monthKey,
                "status" to record.status,
                "checkInTimeWib" to record.checkInTimeWib.take(10),
                "checkOutTimeWib" to record.checkOutTimeWib.take(10),
                "dzuhurTimeWib" to record.dzuhurTimeWib.take(10),
                "dzuhurOnTime" to record.dzuhurOnTime,
                "faceMatchScore" to record.faceMatchScore.coerceIn(0.0, 1.0),
                "latitude" to record.latitude.coerceIn(-90.0, 90.0),
                "longitude" to record.longitude.coerceIn(-180.0, 180.0),
                "distanceMeters" to record.distanceMeters.coerceIn(0.0, 1000000.0),
                "withinRadius" to record.withinRadius,
                "recordedByUid" to record.recordedByUid,
                "recordedByName" to record.recordedByName.ifBlank { "Admin" }.take(100),
                "notes" to record.notes.take(300),
                "waliKelasEmail" to record.waliKelasEmail.lowercase().take(150),
                "bkEmails" to record.bkEmails.take(30),
                "adminEmails" to record.adminEmails.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
        } else {
            val existingCheckIn = existing.getString("checkInTimeWib").orEmpty()
            val existingCheckOut = existing.getString("checkOutTimeWib").orEmpty()
            val existingDzuhur = existing.getString("dzuhurTimeWib").orEmpty()
            val existingDzuhurOnTime = existing.getBoolean("dzuhurOnTime") ?: false
            val existingNotes = existing.getString("notes").orEmpty()
            val finalCheckIn = if (record.checkInTimeWib.isNotBlank()) {
                record.checkInTimeWib.take(10)
            } else {
                existingCheckIn.take(10)
            }
            val finalCheckOut = if (record.checkOutTimeWib.isNotBlank()) {
                record.checkOutTimeWib.take(10)
            } else {
                existingCheckOut.take(10)
            }
            val finalDzuhur = if (record.dzuhurTimeWib.isNotBlank()) {
                record.dzuhurTimeWib.take(10)
            } else {
                existingDzuhur.take(10)
            }
            val finalDzuhurOnTime = if (record.dzuhurTimeWib.isNotBlank()) {
                record.dzuhurOnTime
            } else {
                existingDzuhurOnTime
            }
            val replacePrefix = when {
                record.notes.startsWith("Shalat Dzuhur (", ignoreCase = true) -> "Shalat Dzuhur ("
                record.notes.startsWith("Pulang (", ignoreCase = true) -> "Pulang ("
                record.notes.startsWith("Datang (", ignoreCase = true) -> "Datang ("
                else -> null
            }
            val finalNotes = combineAttendanceNotes(existingNotes, record.notes, replacePrefix = replacePrefix)
            docRef.update(
                mapOf(
                    "status" to record.status,
                    "checkInTimeWib" to finalCheckIn,
                    "checkOutTimeWib" to finalCheckOut,
                    "dzuhurTimeWib" to finalDzuhur,
                    "dzuhurOnTime" to finalDzuhurOnTime,
                    "faceMatchScore" to record.faceMatchScore.coerceIn(0.0, 1.0),
                    "latitude" to record.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to record.longitude.coerceIn(-180.0, 180.0),
                    "distanceMeters" to record.distanceMeters.coerceIn(0.0, 1000000.0),
                    "withinRadius" to record.withinRadius,
                    "recordedByUid" to record.recordedByUid,
                    "recordedByName" to record.recordedByName.ifBlank { "Admin" }.take(100),
                    "notes" to finalNotes,
                    "waliKelasEmail" to record.waliKelasEmail.lowercase().take(150),
                    "bkEmails" to record.bkEmails.take(30),
                    "adminEmails" to record.adminEmails.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    data class DzuhurAttendanceWriteResult(
        val syncedToCloud: Boolean,
        val onTime: Boolean,
        val g7CompletedCount: Long
    )

    suspend fun recordDzuhurAttendance(
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        prayerTimeWib: String,
        faceMatchScore: Double,
        latitude: Double,
        longitude: Double,
        distanceMeters: Double,
        withinRadius: Boolean,
        recordedByName: String,
        schoolConfig: SchoolConfig?,
        methodNote: String = "Presensi wajah Shalat Dzuhur di sekolah",
        resolvedWaliKelasEmail: String = student.waliKelasEmail,
        resolvedBkEmails: List<String> = student.bkEmails,
        resolvedAdminEmails: List<String> = student.adminEmails
    ): Result<DzuhurAttendanceWriteResult> {
        val attId = "att_${student.id}_$dateKey"
        val g7Id = "g7_${student.id}_$dateKey"
        val path = "attendance_records/$attId"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(schoolConfig?.dzuhurAttendanceEnabled != false) {
                "Presensi Shalat Dzuhur di sekolah sedang dinonaktifkan Admin."
            }
            require(TimeAndPrayerUtils.isSchoolDzuhurDayWib(dateKey)) {
                "Presensi Shalat Dzuhur sekolah hanya untuk hari Senin–Jumat. Hari Sabtu & Minggu siswa mencatat manual di G7KAIH."
            }
            require(student.religion.equals("Islam", ignoreCase = true)) {
                "${student.fullName} beragama ${student.religion}, tidak mengikuti presensi Shalat Dzuhur."
            }

            val cleanTime = (TimeAndPrayerUtils.normalizeTimeHhMm(prayerTimeWib) ?: prayerTimeWib.trim()).take(10)
            require(cleanTime.isNotBlank()) { "Waktu Shalat Dzuhur tidak valid." }

            val schedDzuhur = schoolConfig?.dzuhurTime?.ifBlank { "11:32" } ?: "11:32"
            val onTime = TimeAndPrayerUtils.isPrayerOnTime(cleanTime, schedDzuhur)
            val statusLabel = if (onTime) "Tepat Waktu" else "Terlambat"
            val dzuhurNote = "Shalat Dzuhur ($cleanTime WIB • $statusLabel): $methodNote".take(300)

            val admins = (resolvedAdminEmails + student.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val bks = (resolvedBkEmails + student.bkEmails)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            val waliEmail = resolvedWaliKelasEmail.ifBlank { student.waliKelasEmail }
                .trim().lowercase().take(150)

            val attDao = localDb?.attendanceDao()
            val g7Dao = localDb?.g7KaihDao()
            val existingAttLocal = attDao?.getById(attId)?.toDomain()

            val localAttRecord = AttendanceRecord(
                id = attId,
                studentAccountId = student.id,
                studentName = student.fullName.take(100),
                studentEmail = student.email.lowercase().take(150),
                studentNisn = student.identityNumber.take(40),
                className = student.className.ifBlank { "-" }.take(30),
                dateKey = dateKey,
                monthKey = monthKey,
                status = existingAttLocal?.status?.takeIf { it.isNotBlank() } ?: AttendanceStatus.HADIR.name,
                checkInTimeWib = existingAttLocal?.checkInTimeWib.orEmpty().take(10),
                checkOutTimeWib = existingAttLocal?.checkOutTimeWib.orEmpty().take(10),
                dzuhurTimeWib = cleanTime,
                dzuhurOnTime = onTime,
                faceMatchScore = faceMatchScore.coerceIn(0.0, 1.0),
                latitude = latitude.coerceIn(-90.0, 90.0),
                longitude = longitude.coerceIn(-180.0, 180.0),
                distanceMeters = distanceMeters.coerceIn(0.0, 1000000.0),
                withinRadius = withinRadius,
                recordedByUid = uid,
                recordedByName = recordedByName.ifBlank { "Admin" }.take(100),
                notes = combineAttendanceNotes(
                    existingNotes = existingAttLocal?.notes.orEmpty(),
                    newNotes = dzuhurNote,
                    replacePrefix = "Shalat Dzuhur ("
                ),
                waliKelasEmail = waliEmail,
                bkEmails = bks,
                adminEmails = admins
            )

            val remoteG7 = runCatching {
                withTimeout(2500L) {
                    val snap = db.collection("g7kaih_logs").document(g7Id).get().await()
                    if (snap.exists()) snap.toObject(G7KaihLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
                }
            }.getOrNull()
            val existingG7 = remoteG7 ?: g7Dao?.getById(g7Id)?.toDomain() ?: G7KaihLog(
                id = g7Id,
                studentAccountId = student.id,
                studentName = student.fullName.take(100),
                studentEmail = student.email.lowercase().take(150),
                className = student.className.ifBlank { "-" }.take(30),
                religion = student.religion.ifBlank { "Islam" }.take(30),
                dateKey = dateKey,
                monthKey = monthKey,
                waliKelasEmail = waliEmail,
                bkEmails = bks,
                adminEmails = admins
            )

            val worshipDoneNow = existingG7.worshipSubuhTime.isNotBlank() &&
                cleanTime.isNotBlank() &&
                existingG7.worshipAsharTime.isNotBlank() &&
                existingG7.worshipMaghribTime.isNotBlank() &&
                existingG7.worshipIsyaTime.isNotBlank()
            val completedNow = TimeAndPrayerUtils.computeG7CompletedCount(
                wakeUpDone = existingG7.wakeUpDone,
                worshipDone = worshipDoneNow,
                exerciseDone = existingG7.exerciseDone,
                mealBreakfastDone = existingG7.mealBreakfastDone,
                mealLunchDone = existingG7.mealLunchDone,
                mealDinnerDone = existingG7.mealDinnerDone,
                studyDone = existingG7.studyDone,
                communityDone = existingG7.communityDone,
                sleepDone = existingG7.sleepDone
            )

            val updatedG7 = existingG7.copy(
                id = g7Id,
                studentAccountId = student.id,
                studentName = student.fullName.take(100),
                studentEmail = student.email.lowercase().take(150),
                className = student.className.ifBlank { "-" }.take(30),
                religion = student.religion.ifBlank { "Islam" }.take(30),
                dateKey = dateKey,
                monthKey = monthKey,
                worshipDone = worshipDoneNow,
                worshipDzuhurTime = cleanTime,
                worshipDzuhurOnTime = onTime,
                worshipDzuhurSource = "PRESENSI_SEKOLAH",
                completedCount = completedNow,
                waliKelasEmail = waliEmail,
                bkEmails = bks,
                adminEmails = admins,
                libraryEmails = (existingG7.libraryEmails + student.libraryEmails + (schoolConfig?.libraryEmails ?: emptyList()))
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            )

            // Persist both AttendanceRecord and G7KaihLog locally immediately
            attDao?.upsert(localAttRecord.toEntity(pendingSync = true, fallbackId = attId))
            g7Dao?.upsert(updatedG7.toEntity(pendingSync = true, fallbackId = g7Id))

            return try {
                withTimeout(5000L) {
                    pushAttendanceRecordToFirestore(localAttRecord)
                    pushG7LogToFirestore(updatedG7)
                }
                attDao?.markSynced(attId)
                g7Dao?.markSynced(g7Id)
                Result.success(
                    DzuhurAttendanceWriteResult(
                        syncedToCloud = true,
                        onTime = onTime,
                        g7CompletedCount = completedNow
                    )
                )
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException && (attDao != null || g7Dao != null)) {
                    Result.success(
                        DzuhurAttendanceWriteResult(
                            syncedToCloud = false,
                            onTime = onTime,
                            g7CompletedCount = completedNow
                        )
                    )
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if ((attDao != null || g7Dao != null) && isTransientNetworkFailure(e)) {
                    Result.success(
                        DzuhurAttendanceWriteResult(
                            syncedToCloud = false,
                            onTime = onTime,
                            g7CompletedCount = completedNow
                        )
                    )
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun submitLeaveRequest(
        student: UserAccount,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentBase64: String?
    ): Result<Unit> {
        val requestId = "req_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "leave_requests/$requestId"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim()
            require(cleanReason.length in 3..500) { "Alasan izin minimal 3 karakter (maks 500)." }
            require(startDate.length == 10 && endDate.length == 10) { "Format tanggal harus yyyy-MM-dd." }
            val cleanAttachment = attachmentBase64?.trim().orEmpty()
            require(cleanAttachment.isNotBlank()) { "Bukti foto surat izin wajib dilampirkan." }
            require(cleanAttachment.length <= 200000) { "Ukuran foto lampiran terlalu besar." }

            val admins = (student.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

            val payload = mapOf(
                "studentAccountId" to student.id,
                "studentName" to student.fullName.take(100),
                "studentEmail" to student.email.lowercase().take(150),
                "className" to student.className.ifBlank { "-" }.take(30),
                "leaveType" to leaveType.name,
                "startDate" to startDate,
                "endDate" to endDate,
                "reason" to cleanReason,
                "attachmentBase64" to cleanAttachment,
                "status" to LeaveStatus.MENUNGGU.name,
                "reviewedByName" to "",
                "reviewNote" to "",
                "waliKelasEmail" to student.waliKelasEmail.lowercase().take(150),
                "bkEmails" to student.bkEmails.take(30),
                "adminEmails" to admins,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("leave_requests").document(requestId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun reviewLeaveRequest(
        request: LeaveRequest,
        newStatus: LeaveStatus,
        reviewerName: String,
        reviewNote: String,
        reviewerRole: UserRole
    ): Result<Unit> {
        val path = "leave_requests/${request.id}"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(newStatus == LeaveStatus.DISETUJUI || newStatus == LeaveStatus.DITOLAK) {
                "Status tinjauan harus DISETUJUI atau DITOLAK."
            }
            val baseReviewer = reviewerName.ifBlank { reviewerRole.label }
            val cleanReviewer = if (baseReviewer.contains(reviewerRole.label, ignoreCase = true)) {
                baseReviewer
            } else {
                "$baseReviewer (${reviewerRole.label})"
            }.take(100)
            db.collection("leave_requests").document(request.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "reviewedByName" to cleanReviewer,
                    "reviewNote" to reviewNote.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val canSyncAttendance = reviewerRole == UserRole.ADMIN ||
                reviewerRole == UserRole.GURU_BK ||
                (reviewerRole == UserRole.WALI_KELAS && request.waliKelasEmail.equals(callerEmail, ignoreCase = true))

            if (newStatus == LeaveStatus.DISETUJUI && canSyncAttendance) {
                val mappedStatus = if (request.typeEnum() == LeaveType.SAKIT) {
                    AttendanceStatus.SAKIT
                } else {
                    AttendanceStatus.IZIN
                }
                val noteText = "${request.typeEnum().label} disetujui ($cleanReviewer): ${request.reason}".take(300)
                val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)
                val admins = (request.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                val dates = TimeAndPrayerUtils.expandDateRange(request.startDate, request.endDate, maxDays = 7)

                for (dateKey in dates) {
                    if (dateKey.length != 10) continue
                    val recordId = "att_${request.studentAccountId}_$dateKey"
                    val attRef = db.collection("attendance_records").document(recordId)
                    val existingAtt = attRef.get().await()
                    if (!existingAtt.exists()) {
                        attRef.set(
                            mapOf(
                                "studentAccountId" to request.studentAccountId,
                                "studentName" to request.studentName.take(100),
                                "studentEmail" to request.studentEmail.lowercase().take(150),
                                "studentNisn" to "",
                                "className" to request.className.ifBlank { "-" }.take(30),
                                "dateKey" to dateKey,
                                "monthKey" to dateKey.take(7),
                                "status" to mappedStatus.name,
                                "checkInTimeWib" to timeWib,
                                "checkOutTimeWib" to "",
                                "faceMatchScore" to 0.0,
                                "latitude" to 0.0,
                                "longitude" to 0.0,
                                "distanceMeters" to 0.0,
                                "withinRadius" to true,
                                "recordedByUid" to uid,
                                "recordedByName" to cleanReviewer,
                                "notes" to noteText,
                                "waliKelasEmail" to request.waliKelasEmail.lowercase().take(150),
                                "bkEmails" to request.bkEmails.take(30),
                                "adminEmails" to admins,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        attRef.update(
                            mapOf(
                                "status" to mappedStatus.name,
                                "notes" to noteText,
                                "recordedByUid" to uid,
                                "recordedByName" to cleanReviewer,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun upsertG7KaihLog(log: G7KaihLog): Result<OfflineWriteResult> {
        val logId = "g7_${log.studentAccountId}_${log.dateKey}"
        val path = "g7kaih_logs/$logId"
        return try {
            val g7Dao = localDb?.g7KaihDao()
            val hasCloudAuth = auth.currentUser != null
            if (!hasCloudAuth && g7Dao == null) {
                requireUserId()
            }
            require(log.communityPhotoBase64.length <= 102400) {
                "Ukuran foto kegiatan bermasyarakat maksimal 100 KB."
            }
            val admins = (log.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val normalizedLog = log.copy(
                id = logId,
                studentEmail = log.studentEmail.lowercase(),
                adminEmails = admins,
                completedCount = log.completedCount.coerceIn(0L, 7L)
            )

            // Save immediately in Room so students can log G7KAIH even offline or in local username mode
            g7Dao?.upsert(normalizedLog.toEntity(pendingSync = true, fallbackId = logId))

            if (!hasCloudAuth) {
                return Result.success(OfflineWriteResult(syncedToCloud = false))
            }

            return try {
                withTimeout(5000L) {
                    pushG7LogToFirestore(normalizedLog)
                }
                g7Dao?.markSynced(logId)
                Result.success(OfflineWriteResult(syncedToCloud = true))
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException && g7Dao != null) {
                    Result.success(OfflineWriteResult(syncedToCloud = false))
                } else {
                    throw e
                }
            } catch (e: Exception) {
                if (g7Dao != null && isTransientNetworkFailure(e)) {
                    Result.success(OfflineWriteResult(syncedToCloud = false))
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    private suspend fun pushG7LogToFirestore(log: G7KaihLog) {
        val logId = log.id.ifBlank { "g7_${log.studentAccountId}_${log.dateKey}" }
        val docRef = db.collection("g7kaih_logs").document(logId)
        val existing = docRef.get().await()

        val admins = (log.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
            .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

        val existingDzuhurTime = if (existing.exists()) existing.getString("worshipDzuhurTime").orEmpty() else ""
        val existingDzuhurOnTime = if (existing.exists()) existing.getBoolean("worshipDzuhurOnTime") ?: false else false
        val existingDzuhurSource = if (existing.exists()) existing.getString("worshipDzuhurSource").orEmpty() else ""
        val existingVisitDone = if (existing.exists()) existing.getBoolean("libraryVisitDone") ?: false else false
        val existingVisitTime = if (existing.exists()) existing.getString("libraryVisitTimeWib").orEmpty() else ""
        val existingVisitBy = if (existing.exists()) existing.getString("libraryVisitRecordedBy").orEmpty() else ""
        val existingBorrowedTitle = if (existing.exists()) existing.getString("libraryBorrowedBookTitle").orEmpty() else ""
        val existingBorrowedTime = if (existing.exists()) existing.getString("libraryBorrowedTimeWib").orEmpty() else ""
        val existingStudySubject = if (existing.exists()) existing.getString("studySubject").orEmpty() else ""
        val existingStudyTime = if (existing.exists()) existing.getString("studyTimeWib").orEmpty() else ""
        val existingStudyOnTime = if (existing.exists()) existing.getBoolean("studyOnTime") ?: false else false
        val existingLibraries = if (existing.exists()) {
            (existing.get("libraryEmails") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        } else {
            emptyList()
        }

        val preserveSchoolDzuhur = log.worshipDzuhurTime.isBlank() &&
            existingDzuhurTime.isNotBlank() &&
            existingDzuhurSource == "PRESENSI_SEKOLAH"

        val finalDzuhurTime = if (preserveSchoolDzuhur) existingDzuhurTime.take(10) else log.worshipDzuhurTime.take(10)
        val finalDzuhurOnTime = if (preserveSchoolDzuhur) existingDzuhurOnTime else log.worshipDzuhurOnTime
        val finalDzuhurSource = when {
            preserveSchoolDzuhur -> "PRESENSI_SEKOLAH"
            log.worshipDzuhurSource.isNotBlank() -> log.worshipDzuhurSource.take(40)
            finalDzuhurTime.isNotBlank() -> "MANUAL"
            else -> ""
        }
        val finalWorshipDone = if (log.religion.equals("Islam", ignoreCase = true)) {
            log.worshipSubuhTime.isNotBlank() &&
                finalDzuhurTime.isNotBlank() &&
                log.worshipAsharTime.isNotBlank() &&
                log.worshipMaghribTime.isNotBlank() &&
                log.worshipIsyaTime.isNotBlank()
        } else {
            log.worshipDone
        }

        val finalLibraryVisitDone = log.libraryVisitDone || existingVisitDone
        val finalLibraryVisitTime = log.libraryVisitTimeWib.ifBlank { existingVisitTime }.take(10)
        val finalLibraryVisitBy = log.libraryVisitRecordedBy.ifBlank { existingVisitBy }.take(100)
        val finalBorrowedTitle = log.libraryBorrowedBookTitle.ifBlank { existingBorrowedTitle }.take(150)
        val finalBorrowedTime = log.libraryBorrowedTimeWib.ifBlank { existingBorrowedTime }.take(10)
        val finalStudyDone = log.studyDone || finalLibraryVisitDone || finalBorrowedTitle.isNotBlank()
        val finalStudyTime = log.studyTimeWib
            .ifBlank { existingStudyTime }
            .ifBlank { finalLibraryVisitTime.ifBlank { finalBorrowedTime } }
            .take(10)
        val finalStudySubject = log.studySubject
            .ifBlank { existingStudySubject }
            .ifBlank {
                when {
                    finalBorrowedTitle.isNotBlank() -> "Pinjam Buku: $finalBorrowedTitle"
                    finalLibraryVisitDone -> "Kunjungan Perpustakaan Sekolah"
                    else -> ""
                }
            }
            .take(100)
        val finalStudyOnTime = log.studyOnTime || existingStudyOnTime || finalLibraryVisitDone || finalBorrowedTitle.isNotBlank()
        val mergedLibraries = (log.libraryEmails + existingLibraries)
            .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

        val finalCompletedCount = TimeAndPrayerUtils.computeG7CompletedCount(
            wakeUpDone = log.wakeUpDone,
            worshipDone = finalWorshipDone,
            exerciseDone = log.exerciseDone,
            mealBreakfastDone = log.mealBreakfastDone,
            mealLunchDone = log.mealLunchDone,
            mealDinnerDone = log.mealDinnerDone,
            studyDone = finalStudyDone,
            communityDone = log.communityDone,
            sleepDone = log.sleepDone
        )

        val mutableFields = mutableMapOf<String, Any>(
            "studentAccountId" to log.studentAccountId,
            "studentName" to log.studentName.take(100),
            "studentEmail" to log.studentEmail.lowercase().take(150),
            "className" to log.className.ifBlank { "-" }.take(30),
            "religion" to log.religion.ifBlank { "Islam" }.take(30),
            "dateKey" to log.dateKey,
            "monthKey" to log.monthKey,
            "wakeUpDone" to log.wakeUpDone,
            "wakeUpTimeWib" to log.wakeUpTimeWib.take(10),
            "wakeUpOnTime" to log.wakeUpOnTime,
            "worshipDone" to finalWorshipDone,
            "worshipSubuhTime" to log.worshipSubuhTime.take(10),
            "worshipSubuhOnTime" to log.worshipSubuhOnTime,
            "worshipDzuhurTime" to finalDzuhurTime,
            "worshipDzuhurOnTime" to finalDzuhurOnTime,
            "worshipDzuhurSource" to finalDzuhurSource,
            "worshipAsharTime" to log.worshipAsharTime.take(10),
            "worshipAsharOnTime" to log.worshipAsharOnTime,
            "worshipMaghribTime" to log.worshipMaghribTime.take(10),
            "worshipMaghribOnTime" to log.worshipMaghribOnTime,
            "worshipIsyaTime" to log.worshipIsyaTime.take(10),
            "worshipIsyaOnTime" to log.worshipIsyaOnTime,
            "worshipGeneralTime" to log.worshipGeneralTime.take(10),
            "worshipGeneralNote" to log.worshipGeneralNote.take(150),
            "exerciseDone" to log.exerciseDone,
            "exerciseType" to log.exerciseType.take(80),
            "exerciseTimeWib" to log.exerciseTimeWib.take(10),
            "mealBreakfastDone" to log.mealBreakfastDone,
            "mealLunchDone" to log.mealLunchDone,
            "mealDinnerDone" to log.mealDinnerDone,
            "mealMenuNote" to log.mealMenuNote.take(150),
            "studyDone" to finalStudyDone,
            "studyTimeWib" to finalStudyTime,
            "studySubject" to finalStudySubject,
            "studyOnTime" to finalStudyOnTime,
            "libraryVisitDone" to finalLibraryVisitDone,
            "libraryVisitTimeWib" to finalLibraryVisitTime,
            "libraryVisitRecordedBy" to finalLibraryVisitBy,
            "libraryBorrowedBookTitle" to finalBorrowedTitle,
            "libraryBorrowedTimeWib" to finalBorrowedTime,
            "communityDone" to log.communityDone,
            "communityActivity" to log.communityActivity.take(200),
            "communityPhotoBase64" to log.communityPhotoBase64,
            "communityTimeWib" to log.communityTimeWib.take(10),
            "sleepDone" to log.sleepDone,
            "sleepTimeWib" to log.sleepTimeWib.take(10),
            "sleepOnTime" to log.sleepOnTime,
            "completedCount" to finalCompletedCount.coerceIn(0L, 7L),
            "waliKelasEmail" to log.waliKelasEmail.lowercase().take(150),
            "bkEmails" to log.bkEmails.take(30),
            "adminEmails" to admins,
            "libraryEmails" to mergedLibraries,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        if (!existing.exists()) {
            mutableFields["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(mutableFields).await()
        } else {
            docRef.update(mutableFields).await()
        }
    }

    suspend fun syncPendingOfflineData(callerEmail: String, role: UserRole): Result<OfflineSyncSummary> {
        val dbLocal = localDb ?: return Result.success(OfflineSyncSummary(0, 0))
        return try {
            requireUserId()
            val cleanCaller = callerEmail.trim().lowercase()
            var syncedCount = 0

            val pendingG7 = dbLocal.g7KaihDao().getPendingSync()
            for (entity in pendingG7) {
                val canPush = role == UserRole.ADMIN || entity.studentEmail.equals(cleanCaller, ignoreCase = true)
                if (!canPush) continue
                try {
                    withTimeout(6000L) {
                        pushG7LogToFirestore(entity.toDomain())
                    }
                    dbLocal.g7KaihDao().markSynced(entity.id)
                    syncedCount++
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                } catch (_: Exception) {
                    // Keep pendingSync = true for next online retry
                }
            }

            if (role == UserRole.ADMIN || role == UserRole.WALI_KELAS) {
                val activeUid = auth.currentUser?.uid
                val pendingAtt = dbLocal.attendanceDao().getPendingSync()
                for (entity in pendingAtt) {
                    val canPush = role == UserRole.ADMIN || entity.waliKelasEmail.equals(cleanCaller, ignoreCase = true)
                    if (!canPush) continue
                    try {
                        withTimeout(6000L) {
                            val freshDomain = entity.toDomain().let { dom ->
                                if (!activeUid.isNullOrBlank()) dom.copy(recordedByUid = activeUid) else dom
                            }
                            pushAttendanceRecordToFirestore(freshDomain)
                        }
                        dbLocal.attendanceDao().markSynced(entity.id)
                        syncedCount++
                    } catch (e: CancellationException) {
                        if (e !is TimeoutCancellationException) throw e
                    } catch (_: Exception) {
                        // Keep pendingSync = true for next online retry
                    }
                }
            }

            val remaining = dbLocal.g7KaihDao().getPendingSync().size +
                dbLocal.attendanceDao().getPendingSync().size
            Result.success(OfflineSyncSummary(syncedCount = syncedCount, remainingCount = remaining))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendG7ReminderMessages(
        targets: List<UserAccount>,
        senderName: String,
        senderRole: UserRole,
        title: String,
        bodyTemplate: String,
        pendingHabitsByEmail: Map<String, List<String>>,
        schoolConfig: SchoolConfig?
    ): Result<Int> {
        val path = "g7kaih_messages"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(senderRole == UserRole.ADMIN || senderRole == UserRole.WALI_KELAS || senderRole == UserRole.GURU_BK) {
                "Hanya Admin, Wali Kelas, atau Guru BK yang dapat mengirim pesan pengingat."
            }
            val cleanTitle = title.trim().take(120)
            val cleanBodyTemplate = bodyTemplate.trim().take(520)
            require(cleanTitle.length >= 2) { "Judul pesan minimal 2 karakter." }
            require(cleanBodyTemplate.length >= 3) { "Isi pesan pengingat minimal 3 karakter." }
            val validTargets = targets.filter { it.email.isNotBlank() && it.role == UserRole.SISWA.name }
            require(validTargets.isNotEmpty()) { "Pilih minimal satu siswa tujuan." }

            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
            val cleanSenderName = senderName.trim().ifBlank { callerEmail }.take(100)
            val isBroadcast = validTargets.size > 1
            var sentCount = 0

            for (chunk in validTargets.chunked(350)) {
                val batch = db.batch()
                for (stu in chunk) {
                    val cleanStudentEmail = stu.email.trim().lowercase().take(150)
                    val habits = pendingHabitsByEmail[cleanStudentEmail]
                        .orEmpty()
                        .map { it.trim().take(60) }
                        .filter { it.isNotBlank() }
                        .take(10)

                    val finalBody = if (isBroadcast && !cleanBodyTemplate.startsWith("Halo ", ignoreCase = true)) {
                        val habitNote = if (habits.isNotEmpty()) {
                            " Kegiatan belum lengkap: ${habits.take(4).joinToString(", ")}."
                        } else {
                            ""
                        }
                        "Halo ${stu.fullName.trim()}, $cleanBodyTemplate$habitNote".take(600)
                    } else {
                        cleanBodyTemplate.take(600)
                    }

                    val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                        stu.adminEmails +
                        AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(20)
                    val bks = ((schoolConfig?.bkEmails ?: emptyList()) + stu.bkEmails)
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(30)
                    val waliEmail = stu.waliKelasEmail
                        .ifBlank { if (senderRole == UserRole.WALI_KELAS) callerEmail else "" }
                        .trim()
                        .lowercase()
                        .take(150)

                    val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    val payload = mapOf(
                        "studentAccountId" to stu.id.ifBlank { cleanStudentEmail }.take(128),
                        "studentName" to stu.fullName.trim().ifBlank { cleanStudentEmail }.take(100),
                        "studentEmail" to cleanStudentEmail,
                        "className" to stu.className.ifBlank { "-" }.take(30),
                        "dateKey" to dateKey,
                        "senderUid" to uid,
                        "senderName" to cleanSenderName,
                        "senderEmail" to callerEmail.take(150),
                        "senderRole" to senderRole.name,
                        "title" to cleanTitle,
                        "body" to finalBody,
                        "pendingHabits" to habits,
                        "readByStudent" to false,
                        "readAtTimeWib" to "",
                        "waliKelasEmail" to waliEmail,
                        "bkEmails" to bks,
                        "adminEmails" to admins,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(db.collection(path).document(msgId), payload)
                    sentCount++
                }
                batch.commit().await()
            }
            Result.success(sentCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun markG7MessageRead(message: G7KaihMessage): Result<Unit> {
        val path = "g7kaih_messages/${message.id}"
        return try {
            requireUserId()
            require(message.id.isNotBlank()) { "ID pesan tidak valid." }
            if (message.readByStudent) return Result.success(Unit)
            db.collection("g7kaih_messages").document(message.id).update(
                mapOf(
                    "readByStudent" to true,
                    "readAtTimeWib" to TimeAndPrayerUtils.currentTimeWib().take(10),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        account: UserAccount?,
        fallbackEmail: String,
        role: UserRole,
        fullName: String,
        identityNumber: String,
        facePhotoBase64: String,
        schoolConfig: SchoolConfig?
    ): Result<Unit> {
        val cleanName = fullName.trim()
        val cleanIdentity = identityNumber.trim()
        val cleanPhoto = facePhotoBase64.trim()
        val path = "accounts/${account?.id ?: "self"}"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail().ifBlank { fallbackEmail.trim().lowercase() }
            require(cleanName.length in 2..100) { "Nama lengkap harus 2-100 karakter." }
            require(cleanIdentity.length <= 40) { "NIP maksimal 40 karakter." }
            require(cleanPhoto.length <= 60000) { "Ukuran foto profil terlalu besar." }

            if (account != null && account.id.isNotBlank()) {
                db.collection("accounts").document(account.id).update(
                    mapOf(
                        "fullName" to cleanName,
                        "identityNumber" to cleanIdentity,
                        "facePhotoBase64" to cleanPhoto,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val updated = account.copy(
                    fullName = cleanName,
                    identityNumber = cleanIdentity,
                    facePhotoBase64 = cleanPhoto
                )
                localDb?.sessionDao()?.upsertProfile(updated.toProfileEntity())
            } else {
                require(role == UserRole.ADMIN) {
                    "Profil belum terdaftar di akun sekolah. Hubungi Admin sekolah."
                }
                val docId = if (callerEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    "admin_utama"
                } else {
                    "admin_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                }
                val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                    AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                val bks = (schoolConfig?.bkEmails ?: emptyList())
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val payload = mapOf(
                    "fullName" to cleanName,
                    "username" to "",
                    "webPasswordHash" to "",
                    "email" to callerEmail.take(150),
                    "role" to UserRole.ADMIN.name,
                    "identityNumber" to cleanIdentity,
                    "className" to "",
                    "religion" to "Islam",
                    "gender" to "Laki-laki",
                    "faceEnrolled" to false,
                    "facePhotoBase64" to cleanPhoto,
                    "barcodeValue" to "",
                    "studentCardEnabled" to false,
                    "active" to true,
                    "waliKelasEmail" to "",
                    "bkEmails" to bks,
                    "adminEmails" to admins,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("accounts").document(docId).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateOwnCredentials(
        account: UserAccount?,
        fallbackEmail: String,
        fallbackDisplayName: String,
        role: UserRole,
        newUsername: String,
        newPassword: String,
        newEmail: String,
        schoolConfig: SchoolConfig?,
        allAccounts: List<UserAccount>
    ): Result<CredentialUpdateResult> {
        val oldEmail = (account?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail).trim().lowercase()
        val cleanUsername = newUsername.trim().lowercase().replace("\\s+".toRegex(), "").take(50)
        val cleanNewEmail = newEmail.trim().lowercase().take(150)
        val path = "accounts/${account?.id ?: "self"}"
        return try {
            require(cleanNewEmail.contains("@") && cleanNewEmail.length in 5..150) {
                "Format alamat email login tidak valid."
            }
            if (cleanUsername.isNotBlank()) {
                require(cleanUsername.length >= 3) { "Username login minimal 3 karakter." }
                require(cleanUsername.matches(Regex("^[a-z0-9._-]+$"))) {
                    "Username hanya boleh huruf kecil, angka, titik, garis bawah, atau tanda hubung."
                }
            }
            val isBootstrapped = oldEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL
            val emailChanged = !cleanNewEmail.equals(oldEmail, ignoreCase = true)
            if (isBootstrapped && emailChanged) {
                throw IllegalArgumentException(
                    "Alamat email Admin utama (${AppConstants.BOOTSTRAPPED_ADMIN_EMAIL}) tidak dapat diubah."
                )
            }
            if (newPassword.isNotBlank()) {
                require(newPassword.length >= 6) { "Kata sandi minimal 6 karakter." }
            }

            val cachedLoginAccounts = localDb?.sessionDao()?.getAllLoginAccounts().orEmpty()
            val selfId = account?.id?.takeIf { it.isNotBlank() }
            if (cleanUsername.isNotBlank()) {
                val conflictRemote = allAccounts.firstOrNull {
                    it.username.equals(cleanUsername, ignoreCase = true) &&
                        it.id != selfId &&
                        !it.email.equals(oldEmail, ignoreCase = true)
                }
                require(conflictRemote == null) {
                    "Username @$cleanUsername sudah digunakan oleh ${conflictRemote?.fullName}."
                }
                val conflictLocal = cachedLoginAccounts.firstOrNull {
                    it.username.equals(cleanUsername, ignoreCase = true) &&
                        it.id != selfId &&
                        !it.email.equals(oldEmail, ignoreCase = true)
                }
                require(conflictLocal == null) {
                    "Username @$cleanUsername sudah digunakan oleh ${conflictLocal?.fullName}."
                }
            }
            if (emailChanged) {
                val dupEmail = allAccounts.firstOrNull {
                    it.email.equals(cleanNewEmail, ignoreCase = true) &&
                        it.id != selfId
                }
                require(dupEmail == null) {
                    "Email $cleanNewEmail sudah digunakan oleh ${dupEmail?.fullName} (${dupEmail?.roleEnum()?.label})."
                }
            }

            val resolvedPasswordHash = when {
                newPassword.isNotBlank() -> withContext(Dispatchers.Default) {
                    PasswordHasher.hashWebPassword(newPassword)
                }
                account != null && account.webPasswordHash.isNotBlank() -> account.webPasswordHash
                else -> cachedLoginAccounts.firstOrNull {
                    it.id == selfId || it.email.equals(oldEmail, ignoreCase = true)
                }?.webPasswordHash.orEmpty()
            }

            val hasCloudAuth = auth.currentUser != null
            if (!hasCloudAuth) {
                if (emailChanged) {
                    throw IllegalArgumentException(
                        "Untuk mengubah alamat email login agar tersinkron ke server, silakan masuk menggunakan Google terlebih dahulu."
                    )
                }
                val baseAccount = account ?: cachedLoginAccounts.firstOrNull {
                    it.email.equals(oldEmail, ignoreCase = true)
                }?.toDomain() ?: UserAccount(
                    id = selfId ?: "${role.name.lowercase()}_${oldEmail.hashCode().toUInt()}",
                    fullName = fallbackDisplayName.ifBlank { role.label },
                    email = oldEmail,
                    role = role.name,
                    active = true
                )
                val updated = baseAccount.copy(
                    username = cleanUsername,
                    webPasswordHash = resolvedPasswordHash,
                    mustChangeCredentials = false,
                    email = cleanNewEmail
                )
                localDb?.sessionDao()?.upsertLoginAccounts(listOf(updated.toLoginAccountEntity()))
                localDb?.sessionDao()?.upsertProfile(updated.toProfileEntity())
                return Result.success(
                    CredentialUpdateResult(
                        updatedAccount = updated,
                        emailChanged = false,
                        syncedToCloud = false
                    )
                )
            }

            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            val targetDocId = account?.id?.takeIf { it.isNotBlank() } ?: run {
                val snap = db.collection("accounts")
                    .whereEqualTo("email", oldEmail)
                    .limit(1)
                    .get()
                    .await()
                snap.documents.firstOrNull()?.id.orEmpty()
            }

            val finalAccount: UserAccount
            if (targetDocId.isNotBlank()) {
                val baseAcc = account ?: db.collection("accounts").document(targetDocId).get().await()
                    .toObject(UserAccount::class.java) ?: UserAccount(
                    id = targetDocId,
                    fullName = fallbackDisplayName.ifBlank { role.label },
                    email = oldEmail,
                    role = role.name
                )
                db.collection("accounts").document(targetDocId).update(
                    mapOf(
                        "username" to cleanUsername,
                        "webPasswordHash" to resolvedPasswordHash,
                        "mustChangeCredentials" to false,
                        "email" to cleanNewEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                finalAccount = baseAcc.copy(
                    id = targetDocId,
                    username = cleanUsername,
                    webPasswordHash = resolvedPasswordHash,
                    mustChangeCredentials = false,
                    email = cleanNewEmail
                )
            } else {
                require(role == UserRole.ADMIN) {
                    "Data akun belum terdaftar di server. Hubungi Admin sekolah."
                }
                val docId = if (oldEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL) {
                    "admin_utama"
                } else {
                    "admin_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                }
                val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                    AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail + cleanNewEmail)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                val bks = (schoolConfig?.bkEmails ?: emptyList())
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val payload = mapOf(
                    "fullName" to fallbackDisplayName.trim().ifBlank { "Admin Sekolah" }.take(100),
                    "username" to cleanUsername,
                    "webPasswordHash" to resolvedPasswordHash,
                    "mustChangeCredentials" to false,
                    "email" to cleanNewEmail,
                    "role" to UserRole.ADMIN.name,
                    "identityNumber" to "",
                    "className" to "",
                    "religion" to "Islam",
                    "gender" to "Laki-laki",
                    "faceEnrolled" to false,
                    "active" to true,
                    "waliKelasEmail" to "",
                    "bkEmails" to bks,
                    "adminEmails" to admins,
                    "libraryEmails" to emptyList<String>(),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("accounts").document(docId).set(payload).await()
                finalAccount = UserAccount(
                    id = docId,
                    fullName = fallbackDisplayName.trim().ifBlank { "Admin Sekolah" }.take(100),
                    username = cleanUsername,
                    webPasswordHash = resolvedPasswordHash,
                    mustChangeCredentials = false,
                    email = cleanNewEmail,
                    role = UserRole.ADMIN.name,
                    active = true,
                    bkEmails = bks,
                    adminEmails = admins
                )
            }

            if (emailChanged) {
                val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                    .get().await().toObject(SchoolConfig::class.java)
                if (effectiveConfig != null) {
                    when (role) {
                        UserRole.GURU_BK -> {
                            val nextBks = (effectiveConfig.bkEmails.filterNot { it.equals(oldEmail, ignoreCase = true) } + cleanNewEmail)
                                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                            db.collection("school_config").document("main").update(
                                mapOf(
                                    "bkEmails" to nextBks,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        UserRole.WALI_KELAS -> {
                            val nextWalis = (effectiveConfig.waliEmails.filterNot { it.equals(oldEmail, ignoreCase = true) } + cleanNewEmail)
                                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(50)
                            db.collection("school_config").document("main").update(
                                mapOf(
                                    "waliEmails" to nextWalis,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        UserRole.PERPUSTAKAAN -> {
                            val nextLibs = (effectiveConfig.libraryEmails.filterNot { it.equals(oldEmail, ignoreCase = true) } + cleanNewEmail)
                                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                            db.collection("school_config").document("main").update(
                                mapOf(
                                    "libraryEmails" to nextLibs,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        UserRole.ADMIN -> {
                            val nextAdmins = (effectiveConfig.adminEmails.filterNot { it.equals(oldEmail, ignoreCase = true) } +
                                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + cleanNewEmail)
                                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
                            db.collection("school_config").document("main").update(
                                mapOf(
                                    "adminEmails" to nextAdmins,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            syncStaffEmailsAcrossCollections(
                                adminEmails = nextAdmins,
                                bkEmails = effectiveConfig.bkEmails,
                                libraryEmails = effectiveConfig.libraryEmails
                            )
                        }
                        UserRole.SISWA -> Unit
                    }
                }
            }

            localDb?.sessionDao()?.upsertLoginAccounts(listOf(finalAccount.toLoginAccountEntity()))
            localDb?.sessionDao()?.upsertProfile(finalAccount.toProfileEntity())

            Result.success(
                CredentialUpdateResult(
                    updatedAccount = finalAccount,
                    emailChanged = emailChanged,
                    syncedToCloud = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun generateStudentBarcodes(students: List<UserAccount>): Result<Int> {
        val path = "accounts"
        return try {
            requireUserId()
            val targets = students.filter {
                it.role == UserRole.SISWA.name && it.id.isNotBlank() && it.identityNumber.trim().isNotBlank()
            }
            require(targets.isNotEmpty()) {
                "Siswa belum memiliki NISN. Lengkapi NISN terlebih dahulu untuk membuat Kode Balok."
            }
            var updated = 0
            for (chunk in targets.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { stu ->
                    val code = stu.identityNumber.trim().take(64)
                    batch.update(
                        db.collection("accounts").document(stu.id),
                        mapOf(
                            "barcodeValue" to code,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    updated++
                }
                batch.commit().await()
            }
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun generateStudentCards(students: List<UserAccount>): Result<Int> {
        val path = "accounts"
        return try {
            requireUserId()
            val targets = students.filter {
                it.role == UserRole.SISWA.name && it.id.isNotBlank() && it.identityNumber.trim().isNotBlank()
            }
            require(targets.isNotEmpty()) {
                "Siswa belum memiliki NISN. Lengkapi NISN terlebih dahulu agar Kartu Siswa & Kode Balok dapat dibuat."
            }
            var updated = 0
            for (chunk in targets.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { stu ->
                    val code = stu.identityNumber.trim().take(64)
                    batch.update(
                        db.collection("accounts").document(stu.id),
                        mapOf(
                            "barcodeValue" to code,
                            "studentCardEnabled" to true,
                            "studentCardUpdatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    updated++
                }
                batch.commit().await()
            }
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun submitNameCorrectionRequest(
        student: UserAccount,
        requestedFullName: String,
        documentType: String,
        documentPhotoBase64: String
    ): Result<Unit> {
        val requestId = "nc_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "name_correction_requests/$requestId"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            val cleanRequested = requestedFullName.trim()
            val cleanDocType = documentType.trim()
            val cleanDocPhoto = documentPhotoBase64.trim()
            require(cleanRequested.length in 2..100) { "Nama perbaikan harus 2-100 karakter." }
            require(cleanDocType.length in 2..60) { "Jenis dokumen wajib dipilih (KK / Akte)." }
            require(cleanDocPhoto.length >= 20) { "Foto/scan KK atau Akte wajib dilampirkan." }
            require(cleanDocPhoto.length <= 220000) { "Ukuran foto dokumen terlalu besar." }

            val admins = (student.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val studentEmail = student.email.trim().lowercase().ifBlank { callerEmail }

            val payload = mapOf(
                "studentAccountId" to student.id.ifBlank { studentEmail }.take(128),
                "currentFullName" to student.fullName.trim().ifBlank { "Siswa" }.take(100),
                "requestedFullName" to cleanRequested.take(100),
                "studentEmail" to studentEmail.take(150),
                "studentNisn" to student.identityNumber.trim().take(40),
                "className" to student.className.trim().take(30),
                "documentType" to cleanDocType.take(60),
                "documentPhotoBase64" to cleanDocPhoto,
                "status" to NameCorrectionStatus.MENUNGGU.name,
                "reviewedByName" to "",
                "reviewNote" to "",
                "adminEmails" to admins,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("name_correction_requests").document(requestId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun reviewNameCorrectionRequest(
        request: NameCorrectionRequest,
        approved: Boolean,
        reviewerName: String,
        reviewNote: String
    ): Result<Unit> {
        val path = "name_correction_requests/${request.id}"
        return try {
            requireUserId()
            require(request.id.isNotBlank()) { "ID pengajuan perbaikan nama tidak valid." }
            val nextStatus = if (approved) NameCorrectionStatus.DISETUJUI else NameCorrectionStatus.DITOLAK
            val cleanReviewer = reviewerName.trim().ifBlank { "Admin Sekolah" }.take(100)
            val cleanNote = reviewNote.trim().take(300)

            db.collection("name_correction_requests").document(request.id).update(
                mapOf(
                    "status" to nextStatus.name,
                    "reviewedByName" to cleanReviewer,
                    "reviewNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (approved && request.studentAccountId.isNotBlank()) {
                db.collection("accounts").document(request.studentAccountId).update(
                    mapOf(
                        "fullName" to request.requestedFullName.trim().take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun saveFaceDevice(
        existing: FaceDevice?,
        name: String,
        deviceCode: String,
        protocol: FaceDeviceProtocol,
        locationLabel: String,
        endpointUrl: String,
        authTokenHash: String,
        tokenHint: String,
        directionMode: DeviceDirectionMode,
        autoRecordAttendance: Boolean,
        autoEnrollFace: Boolean,
        schoolConfig: SchoolConfig?
    ): Result<FaceDevice> {
        val cleanName = name.trim().take(80)
        val cleanCode = deviceCode.trim().uppercase().replace("\\s+".toRegex(), "_").take(64)
        val cleanLocation = locationLabel.trim().take(100)
        val cleanUrl = endpointUrl.trim().trimEnd('/').take(240)
        val cleanHash = authTokenHash.trim().take(128)
        val cleanHint = tokenHint.trim().take(24)
        val docId = existing?.id?.takeIf { it.isNotBlank() }
            ?: "dev_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "face_devices/$docId"

        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(cleanName.length in 2..80) { "Nama perangkat harus 2-80 karakter." }
            require(cleanCode.length in 2..64) { "Kode perangkat harus 2-64 karakter." }
            require(cleanHash.length in 16..128) { "Token perangkat tidak valid." }

            val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)

            val initialStatus = existing?.onlineStatus?.takeIf { it.isNotBlank() }
                ?: DeviceConnectionStatus.READY.name
            val initialHeartbeat = existing?.lastHeartbeatWib.orEmpty().take(25)
            val initialSummary = existing?.lastEventSummary?.takeIf { it.isNotBlank() }
                ?: "Perangkat siap menerima integrasi real-time (${protocol.label})"

            if (existing == null || existing.id.isBlank()) {
                val payload = mapOf(
                    "name" to cleanName,
                    "deviceCode" to cleanCode,
                    "protocol" to protocol.name,
                    "locationLabel" to cleanLocation,
                    "endpointUrl" to cleanUrl,
                    "authTokenHash" to cleanHash,
                    "tokenHint" to cleanHint,
                    "directionMode" to directionMode.name,
                    "autoRecordAttendance" to autoRecordAttendance,
                    "autoEnrollFace" to autoEnrollFace,
                    "active" to true,
                    "onlineStatus" to initialStatus,
                    "lastHeartbeatWib" to initialHeartbeat,
                    "lastEventSummary" to initialSummary.take(240),
                    "adminEmails" to admins,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("face_devices").document(docId).set(payload).await()
            } else {
                val updates = mapOf(
                    "name" to cleanName,
                    "deviceCode" to cleanCode,
                    "protocol" to protocol.name,
                    "locationLabel" to cleanLocation,
                    "endpointUrl" to cleanUrl,
                    "authTokenHash" to cleanHash,
                    "tokenHint" to cleanHint,
                    "directionMode" to directionMode.name,
                    "autoRecordAttendance" to autoRecordAttendance,
                    "autoEnrollFace" to autoEnrollFace,
                    "active" to existing.active,
                    "onlineStatus" to initialStatus,
                    "lastHeartbeatWib" to initialHeartbeat,
                    "lastEventSummary" to initialSummary.take(240),
                    "adminEmails" to admins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("face_devices").document(docId).update(updates).await()
            }

            Result.success(
                FaceDevice(
                    id = docId,
                    name = cleanName,
                    deviceCode = cleanCode,
                    protocol = protocol.name,
                    locationLabel = cleanLocation,
                    endpointUrl = cleanUrl,
                    authTokenHash = cleanHash,
                    tokenHint = cleanHint,
                    directionMode = directionMode.name,
                    autoRecordAttendance = autoRecordAttendance,
                    autoEnrollFace = autoEnrollFace,
                    active = existing?.active ?: true,
                    onlineStatus = initialStatus,
                    lastHeartbeatWib = initialHeartbeat,
                    lastEventSummary = initialSummary.take(240),
                    adminEmails = admins,
                    createdByUid = existing?.createdByUid?.ifBlank { uid } ?: uid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setFaceDeviceActive(device: FaceDevice, active: Boolean): Result<Unit> {
        val path = "face_devices/${device.id}"
        return try {
            requireUserId()
            require(device.id.isNotBlank()) { "ID perangkat tidak valid." }
            val nextOnlineStatus = if (active) DeviceConnectionStatus.READY.name else DeviceConnectionStatus.OFFLINE.name
            db.collection("face_devices").document(device.id).update(
                mapOf(
                    "active" to active,
                    "onlineStatus" to nextOnlineStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateFaceDeviceRuntimeStatus(
        deviceId: String,
        onlineStatus: DeviceConnectionStatus,
        lastHeartbeatWib: String,
        lastEventSummary: String
    ): Result<Unit> {
        val path = "face_devices/$deviceId"
        return try {
            requireUserId()
            require(deviceId.isNotBlank()) { "ID perangkat tidak valid." }
            db.collection("face_devices").document(deviceId).update(
                mapOf(
                    "onlineStatus" to onlineStatus.name,
                    "lastHeartbeatWib" to lastHeartbeatWib.take(25),
                    "lastEventSummary" to lastEventSummary.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteFaceDevice(device: FaceDevice): Result<Unit> {
        val path = "face_devices/${device.id}"
        return try {
            requireUserId()
            require(device.id.isNotBlank()) { "ID perangkat tidak valid." }
            db.collection("face_devices").document(device.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordDeviceFaceEvent(
        device: FaceDevice,
        eventType: DeviceEventType,
        studentNisn: String,
        studentAccountId: String,
        studentName: String,
        className: String,
        direction: AttendanceDirection,
        confidenceScore: Double,
        facePhotoBase64: String,
        faceEmbedding: List<Double>,
        eventTimeWib: String,
        dateKey: String,
        processStatus: DeviceEventProcessStatus,
        processMessage: String,
        sourceProtocol: String,
        schoolConfig: SchoolConfig?
    ): Result<Unit> {
        val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "device_scan_events/$eventId"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                device.adminEmails + AppConstants.BOOTSTRAPPED_ADMIN_EMAIL + callerEmail)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val safeDateKey = dateKey.take(10).let { if (it.length == 10) it else TimeAndPrayerUtils.todayDateKeyWib() }

            val payload = mapOf(
                "deviceId" to device.id.ifBlank { device.deviceCode }.take(128),
                "deviceName" to device.name.ifBlank { "Alat Face Recognition" }.take(80),
                "eventType" to eventType.name,
                "studentNisn" to studentNisn.trim().take(40),
                "studentAccountId" to studentAccountId.trim().take(128),
                "studentName" to studentName.trim().take(100),
                "className" to className.trim().take(30),
                "direction" to direction.name,
                "confidenceScore" to confidenceScore.coerceIn(0.0, 1.0),
                "facePhotoBase64" to facePhotoBase64.take(60000),
                "faceEmbedding" to faceEmbedding.take(128),
                "eventTimeWib" to eventTimeWib.trim().take(20),
                "dateKey" to safeDateKey,
                "processStatus" to processStatus.name,
                "processMessage" to processMessage.trim().take(300),
                "sourceProtocol" to sourceProtocol.trim().take(40),
                "adminEmails" to admins,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("device_scan_events").document(eventId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun markDeviceEventProcessed(
        eventId: String,
        studentAccountId: String,
        studentName: String,
        className: String,
        processStatus: DeviceEventProcessStatus,
        processMessage: String
    ): Result<Unit> {
        val path = "device_scan_events/$eventId"
        return try {
            requireUserId()
            require(eventId.isNotBlank()) { "ID event perangkat tidak valid." }
            db.collection("device_scan_events").document(eventId).update(
                mapOf(
                    "studentAccountId" to studentAccountId.trim().take(128),
                    "studentName" to studentName.trim().take(100),
                    "className" to className.trim().take(30),
                    "processStatus" to processStatus.name,
                    "processMessage" to processMessage.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    // =====================================================
    // PERPUSTAKAAN & PEMINJAMAN BUKU SISWA
    // =====================================================

    suspend fun saveLibraryBook(
        existingBook: LibraryBook?,
        title: String,
        publisher: String,
        bookCode: String,
        stock: Long,
        active: Boolean,
        schoolConfig: SchoolConfig?,
        existingBooks: List<LibraryBook>
    ): Result<Unit> {
        val cleanTitle = title.trim().take(150)
        val cleanPublisher = publisher.trim().take(120)
        val cleanCode = bookCode.trim().uppercase().take(50)
        val docId = existingBook?.id?.takeIf { it.isNotBlank() }
            ?: "book_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "library_books/$docId"

        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(cleanTitle.length in 2..150) { "Nama buku harus 2-150 karakter." }
            require(cleanPublisher.length in 1..120) { "Penerbit wajib diisi (maks 120 karakter)." }
            require(cleanCode.length in 1..50) { "Kode buku wajib diisi (maks 50 karakter)." }
            require(stock in 0L..10000L) { "Stok buku harus antara 0 hingga 10.000." }

            val duplicate = existingBooks.firstOrNull {
                it.bookCode.equals(cleanCode, ignoreCase = true) && it.id != existingBook?.id
            }
            require(duplicate == null) {
                "Kode buku '$cleanCode' sudah digunakan oleh \"${duplicate?.title}\"."
            }

            val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                .get().await().toObject(SchoolConfig::class.java)
            val admins = ((effectiveConfig?.adminEmails ?: emptyList()) +
                (existingBook?.adminEmails ?: emptyList()) +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL +
                if (effectiveConfig?.adminEmails?.any { it.equals(callerEmail, ignoreCase = true) } == true) listOf(callerEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val libraries = ((effectiveConfig?.libraryEmails ?: emptyList()) +
                (existingBook?.libraryEmails ?: emptyList()) +
                if (callerEmail !in admins || effectiveConfig?.libraryEmails?.any { it.equals(callerEmail, ignoreCase = true) } == true) listOf(callerEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            if (existingBook == null || existingBook.id.isBlank()) {
                val payload = mapOf(
                    "bookCode" to cleanCode,
                    "title" to cleanTitle,
                    "publisher" to cleanPublisher,
                    "stock" to stock,
                    "active" to active,
                    "schoolId" to "main",
                    "libraryEmails" to libraries,
                    "adminEmails" to admins,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("library_books").document(docId).set(payload).await()
            } else {
                val updates = mapOf(
                    "bookCode" to cleanCode,
                    "title" to cleanTitle,
                    "publisher" to cleanPublisher,
                    "stock" to stock,
                    "active" to active,
                    "libraryEmails" to libraries,
                    "adminEmails" to admins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("library_books").document(docId).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingBook == null) OperationType.CREATE else OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun importLibraryBooksBulk(
        rows: List<ParsedLibraryBookRow>,
        schoolConfig: SchoolConfig?,
        existingBooks: List<LibraryBook>
    ): Result<BulkImportSummary> {
        val path = "library_books"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(rows.isNotEmpty()) { "Tidak ada baris buku valid untuk diimpor." }

            val normalizedRows = linkedMapOf<String, ParsedLibraryBookRow>()
            for (row in rows) {
                val cleanCode = row.bookCode.trim().uppercase().take(50)
                normalizedRows[cleanCode] = row.copy(bookCode = cleanCode)
            }
            val uniqueRows = normalizedRows.values.toList()
            val existingByCode = existingBooks.associateBy { it.bookCode.trim().uppercase() }

            val effectiveConfig = schoolConfig ?: db.collection("school_config").document("main")
                .get().await().toObject(SchoolConfig::class.java)
            val admins = ((effectiveConfig?.adminEmails ?: emptyList()) +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val libraries = ((effectiveConfig?.libraryEmails ?: emptyList()) +
                if (callerEmail !in admins) listOf(callerEmail) else emptyList())
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            var createdCount = 0
            var updatedCount = 0

            for (chunk in uniqueRows.chunked(350)) {
                val batch = db.batch()
                for (row in chunk) {
                    val existing = existingByCode[row.bookCode]
                    if (existing == null) {
                        val docId = "book_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                        val payload = mapOf(
                            "bookCode" to row.bookCode,
                            "title" to row.title.trim().take(150),
                            "publisher" to row.publisher.trim().take(120),
                            "stock" to row.stock.coerceIn(1L, 10000L),
                            "active" to true,
                            "schoolId" to "main",
                            "libraryEmails" to libraries,
                            "adminEmails" to admins,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(db.collection(path).document(docId), payload)
                        createdCount++
                    } else {
                        val updates = mapOf(
                            "bookCode" to row.bookCode,
                            "title" to row.title.trim().take(150),
                            "publisher" to row.publisher.trim().take(120),
                            "stock" to row.stock.coerceIn(1L, 10000L),
                            "active" to true,
                            "libraryEmails" to libraries,
                            "adminEmails" to admins,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.update(db.collection(path).document(existing.id), updates)
                        updatedCount++
                    }
                }
                batch.commit().await()
            }
            Result.success(BulkImportSummary(created = createdCount, updated = updatedCount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun setLibraryBookActive(book: LibraryBook, active: Boolean): Result<Unit> {
        val path = "library_books/${book.id}"
        return try {
            requireUserId()
            require(book.id.isNotBlank()) { "ID buku tidak valid." }
            db.collection("library_books").document(book.id).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteLibraryBook(book: LibraryBook): Result<Unit> {
        val path = "library_books/${book.id}"
        return try {
            requireUserId()
            require(book.id.isNotBlank()) { "ID buku tidak valid." }
            db.collection("library_books").document(book.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun submitBookLoanRequest(
        student: UserAccount,
        book: LibraryBook,
        borrowNote: String,
        schoolConfig: SchoolConfig?,
        existingLoans: List<BookLoan>
    ): Result<Unit> {
        val loanId = "loan_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "book_loans/$loanId"
        return try {
            val uid = requireUserId()
            val callerEmail = requireUserEmail()
            require(book.id.isNotBlank()) { "Data buku tidak valid." }
            require(book.active) { "Buku \"${book.title}\" sedang tidak tersedia untuk dipinjam." }

            val studentEmail = student.email.trim().lowercase().ifBlank { callerEmail }
            val alreadyActive = existingLoans.any {
                it.bookId == book.id &&
                    it.studentEmail.equals(studentEmail, ignoreCase = true) &&
                    (it.statusEnum() == BookLoanStatus.MENUNGGU ||
                        it.statusEnum() == BookLoanStatus.DISETUJUI ||
                        it.statusEnum() == BookLoanStatus.DIPINJAM)
            }
            require(!alreadyActive) {
                "Anda sudah memiliki pengajuan atau peminjaman aktif untuk buku \"${book.title}\"."
            }

            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
            val monthKey = dateKey.take(7)
            val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)

            val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                book.adminEmails +
                student.adminEmails +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val libraries = ((schoolConfig?.libraryEmails ?: emptyList()) + book.libraryEmails)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            val payload = mapOf(
                "bookId" to book.id,
                "bookCode" to book.bookCode.trim().take(50),
                "bookTitle" to book.title.trim().take(150),
                "bookPublisher" to book.publisher.trim().take(120),
                "studentAccountId" to student.id.ifBlank { studentEmail }.take(128),
                "studentName" to student.fullName.trim().ifBlank { "Siswa" }.take(100),
                "studentEmail" to studentEmail.take(150),
                "studentNisn" to student.identityNumber.trim().take(40),
                "className" to student.className.trim().ifBlank { "-" }.take(30),
                "loanDateKey" to dateKey,
                "loanTimeWib" to timeWib,
                "monthKey" to monthKey,
                "borrowNote" to borrowNote.trim().take(300),
                "status" to BookLoanStatus.MENUNGGU.name,
                "bookTaken" to false,
                "takenDateKey" to "",
                "takenTimeWib" to "",
                "bookReturned" to false,
                "returnedDateKey" to "",
                "returnedTimeWib" to "",
                "reviewedByName" to "",
                "reviewNote" to "",
                "returnedConfirmedByName" to "",
                "libraryEmails" to libraries,
                "adminEmails" to admins,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("book_loans").document(loanId).set(payload).await()

            // Immediately auto-record into G7KAIH Gemar Belajar for today
            val studentDocId = student.id.ifBlank { studentEmail }
            val g7Id = "g7_${studentDocId}_$dateKey"
            val g7Dao = localDb?.g7KaihDao()
            val remoteExisting = runCatching {
                val snap = db.collection("g7kaih_logs").document(g7Id).get().await()
                if (snap.exists()) snap.toObject(G7KaihLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
            }.getOrNull()
            val baseLog = remoteExisting ?: g7Dao?.getById(g7Id)?.toDomain() ?: G7KaihLog(
                id = g7Id,
                studentAccountId = studentDocId,
                studentName = student.fullName.trim().ifBlank { "Siswa" }.take(100),
                studentEmail = studentEmail.take(150),
                className = student.className.trim().ifBlank { "-" }.take(30),
                religion = student.religion.ifBlank { "Islam" }.take(30),
                dateKey = dateKey,
                monthKey = monthKey,
                waliKelasEmail = student.waliKelasEmail.trim().lowercase().take(150),
                bkEmails = (student.bkEmails + (schoolConfig?.bkEmails ?: emptyList()))
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30),
                adminEmails = admins,
                libraryEmails = libraries
            )
            val cleanTitle = book.title.trim().take(120)
            val mergedSubject = when {
                baseLog.studySubject.isBlank() ||
                    baseLog.studySubject.equals("Kunjungan Perpustakaan Sekolah", ignoreCase = true) ->
                    "Pinjam Buku: $cleanTitle".take(100)
                baseLog.studySubject.contains(cleanTitle, ignoreCase = true) ->
                    baseLog.studySubject.take(100)
                else -> "${baseLog.studySubject} • Pinjam: $cleanTitle".take(100)
            }
            val mergedCompleted = TimeAndPrayerUtils.computeG7CompletedCount(
                wakeUpDone = baseLog.wakeUpDone,
                worshipDone = baseLog.worshipDone,
                exerciseDone = baseLog.exerciseDone,
                mealBreakfastDone = baseLog.mealBreakfastDone,
                mealLunchDone = baseLog.mealLunchDone,
                mealDinnerDone = baseLog.mealDinnerDone,
                studyDone = true,
                communityDone = baseLog.communityDone,
                sleepDone = baseLog.sleepDone
            )
            val updatedG7 = baseLog.copy(
                id = g7Id,
                studyDone = true,
                studyTimeWib = baseLog.studyTimeWib.ifBlank { timeWib }.take(10),
                studySubject = mergedSubject,
                studyOnTime = true,
                libraryBorrowedBookTitle = cleanTitle.take(150),
                libraryBorrowedTimeWib = timeWib,
                completedCount = mergedCompleted,
                libraryEmails = (baseLog.libraryEmails + libraries)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30),
                adminEmails = admins
            )
            g7Dao?.upsert(updatedG7.toEntity(pendingSync = true, fallbackId = g7Id))
            runCatching {
                pushG7LogToFirestore(updatedG7)
                g7Dao?.markSynced(g7Id)
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordLibraryVisit(
        student: UserAccount,
        staffName: String,
        schoolConfig: SchoolConfig?
    ): Result<OfflineWriteResult> {
        val studentId = student.id.takeIf { it.isNotBlank() } ?: student.email.trim().lowercase()
        val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
        val monthKey = dateKey.take(7)
        val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)
        val g7Id = "g7_${studentId}_$dateKey"
        val path = "g7kaih_logs/$g7Id"
        return try {
            requireUserId()
            val callerEmail = requireUserEmail()
            require(student.roleEnum() == UserRole.SISWA && student.active) {
                "Hanya siswa aktif yang dapat dicatat kunjungannya."
            }
            val cleanStaff = staffName.trim().ifBlank { "Petugas Perpustakaan" }.take(100)
            val studentEmail = student.email.trim().lowercase().take(150)
            val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                student.adminEmails +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(20)
            val bks = ((schoolConfig?.bkEmails ?: emptyList()) + student.bkEmails)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
            val libraries = ((schoolConfig?.libraryEmails ?: emptyList()) +
                student.libraryEmails +
                callerEmail)
                .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)

            val docRef = db.collection("g7kaih_logs").document(g7Id)
            val existingSnap = docRef.get().await()
            val g7Dao = localDb?.g7KaihDao()

            if (!existingSnap.exists()) {
                val freshLog = G7KaihLog(
                    id = g7Id,
                    studentAccountId = studentId,
                    studentName = student.fullName.trim().ifBlank { "Siswa" }.take(100),
                    studentEmail = studentEmail,
                    className = student.className.trim().ifBlank { "-" }.take(30),
                    religion = student.religion.ifBlank { "Islam" }.take(30),
                    dateKey = dateKey,
                    monthKey = monthKey,
                    studyDone = true,
                    studyTimeWib = timeWib,
                    studySubject = "Kunjungan Perpustakaan Sekolah",
                    studyOnTime = true,
                    libraryVisitDone = true,
                    libraryVisitTimeWib = timeWib,
                    libraryVisitRecordedBy = cleanStaff,
                    completedCount = 1L,
                    waliKelasEmail = student.waliKelasEmail.trim().lowercase().take(150),
                    bkEmails = bks,
                    adminEmails = admins,
                    libraryEmails = libraries
                )
                val payload = mapOf(
                    "studentAccountId" to freshLog.studentAccountId,
                    "studentName" to freshLog.studentName,
                    "studentEmail" to freshLog.studentEmail,
                    "className" to freshLog.className,
                    "religion" to freshLog.religion,
                    "dateKey" to freshLog.dateKey,
                    "monthKey" to freshLog.monthKey,
                    "wakeUpDone" to false,
                    "wakeUpTimeWib" to "",
                    "wakeUpOnTime" to false,
                    "worshipDone" to false,
                    "worshipSubuhTime" to "",
                    "worshipSubuhOnTime" to false,
                    "worshipDzuhurTime" to "",
                    "worshipDzuhurOnTime" to false,
                    "worshipDzuhurSource" to "",
                    "worshipAsharTime" to "",
                    "worshipAsharOnTime" to false,
                    "worshipMaghribTime" to "",
                    "worshipMaghribOnTime" to false,
                    "worshipIsyaTime" to "",
                    "worshipIsyaOnTime" to false,
                    "worshipGeneralTime" to "",
                    "worshipGeneralNote" to "",
                    "exerciseDone" to false,
                    "exerciseType" to "",
                    "exerciseTimeWib" to "",
                    "mealBreakfastDone" to false,
                    "mealLunchDone" to false,
                    "mealDinnerDone" to false,
                    "mealMenuNote" to "",
                    "studyDone" to true,
                    "studyTimeWib" to timeWib,
                    "studySubject" to "Kunjungan Perpustakaan Sekolah",
                    "studyOnTime" to true,
                    "libraryVisitDone" to true,
                    "libraryVisitTimeWib" to timeWib,
                    "libraryVisitRecordedBy" to cleanStaff,
                    "libraryBorrowedBookTitle" to "",
                    "libraryBorrowedTimeWib" to "",
                    "communityDone" to false,
                    "communityActivity" to "",
                    "communityPhotoBase64" to "",
                    "communityTimeWib" to "",
                    "sleepDone" to false,
                    "sleepTimeWib" to "",
                    "sleepOnTime" to false,
                    "completedCount" to 1L,
                    "waliKelasEmail" to freshLog.waliKelasEmail,
                    "bkEmails" to bks,
                    "adminEmails" to admins,
                    "libraryEmails" to libraries,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                g7Dao?.upsert(freshLog.toEntity(pendingSync = false, fallbackId = g7Id))
            } else {
                val existing = existingSnap.toObject(G7KaihLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: G7KaihLog(id = g7Id, studentAccountId = studentId, studentEmail = studentEmail, dateKey = dateKey, monthKey = monthKey)
                val mergedSubject = when {
                    existing.studySubject.isBlank() -> "Kunjungan Perpustakaan Sekolah"
                    existing.studySubject.contains("Kunjungan Perpustakaan", ignoreCase = true) ->
                        existing.studySubject.take(100)
                    else -> "${existing.studySubject} • Kunjungan Perpus".take(100)
                }
                val mergedTime = existing.studyTimeWib.ifBlank { timeWib }.take(10)
                val mergedLibraries = (existing.libraryEmails + libraries)
                    .map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(30)
                val mergedCompleted = TimeAndPrayerUtils.computeG7CompletedCount(
                    wakeUpDone = existing.wakeUpDone,
                    worshipDone = existing.worshipDone,
                    exerciseDone = existing.exerciseDone,
                    mealBreakfastDone = existing.mealBreakfastDone,
                    mealLunchDone = existing.mealLunchDone,
                    mealDinnerDone = existing.mealDinnerDone,
                    studyDone = true,
                    communityDone = existing.communityDone,
                    sleepDone = existing.sleepDone
                ).coerceIn(0L, 7L)

                // Restricted to the exact keys allowed by firestore.rules for Perpustakaan update
                docRef.update(
                    mapOf(
                        "studyDone" to true,
                        "studyTimeWib" to mergedTime,
                        "studySubject" to mergedSubject,
                        "studyOnTime" to true,
                        "libraryVisitDone" to true,
                        "libraryVisitTimeWib" to timeWib,
                        "libraryVisitRecordedBy" to cleanStaff,
                        "libraryEmails" to mergedLibraries,
                        "completedCount" to mergedCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val updatedLog = existing.copy(
                    studyDone = true,
                    studyTimeWib = mergedTime,
                    studySubject = mergedSubject,
                    studyOnTime = true,
                    libraryVisitDone = true,
                    libraryVisitTimeWib = timeWib,
                    libraryVisitRecordedBy = cleanStaff,
                    libraryEmails = mergedLibraries,
                    completedCount = mergedCompleted
                )
                g7Dao?.upsert(updatedLog.toEntity(pendingSync = false, fallbackId = g7Id))
            }

            Result.success(OfflineWriteResult(syncedToCloud = true))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun approveBookLoan(
        loan: BookLoan,
        reviewerName: String,
        reviewNote: String,
        markTakenNow: Boolean
    ): Result<Unit> {
        val path = "book_loans/${loan.id}"
        return try {
            requireUserId()
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            val current = loan.statusEnum()
            require(current == BookLoanStatus.MENUNGGU) {
                "Pengajuan ini sudah berstatus ${current.label}."
            }
            val cleanReviewer = reviewerName.trim().ifBlank { "Petugas Perpustakaan" }.take(100)
            val cleanNote = reviewNote.trim().take(300)
            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
            val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)

            val updates = if (markTakenNow) {
                mapOf(
                    "status" to BookLoanStatus.DIPINJAM.name,
                    "bookTaken" to true,
                    "takenDateKey" to dateKey,
                    "takenTimeWib" to timeWib,
                    "reviewedByName" to cleanReviewer,
                    "reviewNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "status" to BookLoanStatus.DISETUJUI.name,
                    "bookTaken" to false,
                    "takenDateKey" to "",
                    "takenTimeWib" to "",
                    "reviewedByName" to cleanReviewer,
                    "reviewNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("book_loans").document(loan.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun markBookLoanTaken(
        loan: BookLoan,
        staffName: String
    ): Result<Unit> {
        val path = "book_loans/${loan.id}"
        return try {
            requireUserId()
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            val current = loan.statusEnum()
            require(current == BookLoanStatus.MENUNGGU || current == BookLoanStatus.DISETUJUI) {
                "Status buku sudah ${current.label}."
            }
            val cleanStaff = staffName.trim().ifBlank { "Petugas Perpustakaan" }.take(100)
            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
            val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)

            db.collection("book_loans").document(loan.id).update(
                mapOf(
                    "status" to BookLoanStatus.DIPINJAM.name,
                    "bookTaken" to true,
                    "takenDateKey" to dateKey,
                    "takenTimeWib" to timeWib,
                    "reviewedByName" to loan.reviewedByName.ifBlank { cleanStaff }.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun markBookLoanReturned(
        loan: BookLoan,
        staffName: String,
        returnNote: String = ""
    ): Result<Unit> {
        val path = "book_loans/${loan.id}"
        return try {
            requireUserId()
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            val current = loan.statusEnum()
            require(current != BookLoanStatus.DIKEMBALIKAN && current != BookLoanStatus.DITOLAK) {
                "Peminjaman ini sudah berstatus ${current.label}."
            }
            val cleanStaff = staffName.trim().ifBlank { "Petugas Perpustakaan" }.take(100)
            val dateKey = TimeAndPrayerUtils.todayDateKeyWib()
            val timeWib = TimeAndPrayerUtils.currentTimeWib().take(10)
            val resolvedTakenDate = loan.takenDateKey.ifBlank { dateKey }
            val resolvedTakenTime = loan.takenTimeWib.ifBlank { timeWib }
            val resolvedNote = returnNote.trim().ifBlank { loan.reviewNote }.take(300)

            db.collection("book_loans").document(loan.id).update(
                mapOf(
                    "status" to BookLoanStatus.DIKEMBALIKAN.name,
                    "bookTaken" to true,
                    "takenDateKey" to resolvedTakenDate,
                    "takenTimeWib" to resolvedTakenTime,
                    "bookReturned" to true,
                    "returnedDateKey" to dateKey,
                    "returnedTimeWib" to timeWib,
                    "reviewedByName" to loan.reviewedByName.ifBlank { cleanStaff }.take(100),
                    "reviewNote" to resolvedNote,
                    "returnedConfirmedByName" to cleanStaff,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun rejectBookLoan(
        loan: BookLoan,
        reviewerName: String,
        reviewNote: String
    ): Result<Unit> {
        val path = "book_loans/${loan.id}"
        return try {
            requireUserId()
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            val current = loan.statusEnum()
            require(current == BookLoanStatus.MENUNGGU || current == BookLoanStatus.DISETUJUI) {
                "Peminjaman berstatus ${current.label} tidak dapat ditolak."
            }
            val cleanReviewer = reviewerName.trim().ifBlank { "Petugas Perpustakaan" }.take(100)
            db.collection("book_loans").document(loan.id).update(
                mapOf(
                    "status" to BookLoanStatus.DITOLAK.name,
                    "bookTaken" to false,
                    "bookReturned" to false,
                    "reviewedByName" to cleanReviewer,
                    "reviewNote" to reviewNote.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun cancelBookLoan(loan: BookLoan): Result<Unit> {
        val path = "book_loans/${loan.id}"
        return try {
            requireUserId()
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            require(loan.statusEnum() == BookLoanStatus.MENUNGGU) {
                "Hanya pengajuan yang masih menunggu persetujuan yang dapat dibatalkan."
            }
            db.collection("book_loans").document(loan.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }
}
