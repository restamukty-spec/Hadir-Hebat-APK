package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppConstants
import com.example.data.model.AttendanceDirection
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.BookLoan
import com.example.data.model.DeviceDirectionMode
import com.example.data.model.DeviceEventType
import com.example.data.model.DeviceFaceEvent
import com.example.data.model.FaceDevice
import com.example.data.model.FaceDeviceProtocol
import com.example.data.model.G7KaihLog
import com.example.data.model.G7KaihMessage
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.LeaveType
import com.example.data.model.LibraryBook
import com.example.data.model.NameCorrectionRequest
import com.example.data.model.SchoolConfig
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.data.repository.HadirHebatRepository
import com.example.hardware.HardwareFaceCoordinator
import com.example.hardware.LanDiscoveredService
import com.example.util.ParsedAccountRow
import com.example.util.ParsedLibraryBookRow
import com.example.util.TimeAndPrayerUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SessionStatus {
    data object Loading : SessionStatus
    data object NeedsSchoolInit : SessionStatus
    data class Unregistered(val reason: String) : SessionStatus
    data class LoadError(val message: String) : SessionStatus
    data class Active(
        val realRole: UserRole,
        val effectiveRole: UserRole,
        val account: UserAccount?
    ) : SessionStatus
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: HadirHebatRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserDisplayName: String,
    isOnlineFlow: Flow<Boolean> = flowOf(true),
    initialOnline: Boolean = true,
    appContext: Context? = null,
    val initialLocalAccount: UserAccount? = null
) : ViewModel() {

    private val cleanEmail = currentUserEmail.trim().lowercase()

    val isOnline: StateFlow<Boolean> = isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialOnline)

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _previewRole = MutableStateFlow<UserRole?>(null)
    val previewRole: StateFlow<UserRole?> = _previewRole.asStateFlow()

    private val _previewClass = MutableStateFlow<String>("")
    val previewClass: StateFlow<String> = _previewClass.asStateFlow()

    private val _previewStudentEmail = MutableStateFlow<String>("")
    val previewStudentEmail: StateFlow<String> = _previewStudentEmail.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    val schoolConfigState: StateFlow<UiState<SchoolConfig?>> = repository.observeSchoolConfig()
        .toUiState("Gagal memuat konfigurasi sekolah")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myAccountState: StateFlow<UiState<UserAccount?>> = repository.observeMyAccount(cleanEmail)
        .map { it ?: initialLocalAccount }
        .toUiState("Gagal memuat profil akun")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val sessionStatus: StateFlow<SessionStatus> = combine(
        schoolConfigState,
        myAccountState,
        _previewRole
    ) { configUi, accountUi, preview ->
        if (configUi is UiState.Loading || accountUi is UiState.Loading) {
            return@combine SessionStatus.Loading
        }
        val isBootstrapped = cleanEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL
        if ((configUi is UiState.Error || accountUi is UiState.Error) && !isBootstrapped) {
            val errMsg = (configUi as? UiState.Error)?.message
                ?: (accountUi as? UiState.Error)?.message
                ?: "Gagal memverifikasi akses akun."
            return@combine SessionStatus.LoadError(errMsg)
        }
        val config = (configUi as? UiState.Success)?.data
        val myAcc = (accountUi as? UiState.Success)?.data

        if (myAcc != null && !myAcc.active && !isBootstrapped) {
            return@combine SessionStatus.Unregistered(
                "Akses login ditolak: akun $cleanEmail sedang dinonaktifkan oleh Admin sekolah."
            )
        }

        val isListedAdmin = config?.adminEmails?.any { it.equals(cleanEmail, ignoreCase = true) } == true
        val isListedBk = config?.bkEmails?.any { it.equals(cleanEmail, ignoreCase = true) } == true
        val isListedLibrary = config?.libraryEmails?.any { it.equals(cleanEmail, ignoreCase = true) } == true

        when {
            isBootstrapped || isListedAdmin -> {
                val eff = preview ?: UserRole.ADMIN
                SessionStatus.Active(UserRole.ADMIN, eff, myAcc)
            }
            myAcc != null && myAcc.active -> {
                val real = myAcc.roleEnum()
                val eff = if (real == UserRole.ADMIN) (preview ?: UserRole.ADMIN) else real
                SessionStatus.Active(real, eff, myAcc)
            }
            isListedBk -> {
                SessionStatus.Active(UserRole.GURU_BK, UserRole.GURU_BK, myAcc)
            }
            isListedLibrary -> {
                SessionStatus.Active(UserRole.PERPUSTAKAAN, UserRole.PERPUSTAKAAN, myAcc)
            }
            config == null && isBootstrapped -> SessionStatus.NeedsSchoolInit
            config == null -> SessionStatus.Unregistered(
                "Sekolah belum diinisialisasi. Hanya Admin utama (${AppConstants.BOOTSTRAPPED_ADMIN_EMAIL}) yang dapat masuk pertama kali."
            )
            else -> SessionStatus.Unregistered(
                "Akses login ditolak: email $cleanEmail belum terdaftar di akun Admin sekolah. Hubungi Admin untuk mendaftarkan email Anda."
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SessionStatus.Loading)

    private val activeQueryRoleFlow: Flow<UserRole?> = sessionStatus
        .map { status -> (status as? SessionStatus.Active)?.realRole }
        .distinctUntilChanged()

    private val roleContextFlow: Flow<Pair<UserRole?, UserRole?>> = sessionStatus
        .map { status ->
            val active = status as? SessionStatus.Active
            active?.realRole to active?.effectiveRole
        }
        .distinctUntilChanged()

    private val _attendanceMonthScope = MutableStateFlow<String?>(TimeAndPrayerUtils.currentMonthKeyWib())
    private val _g7MonthScope = MutableStateFlow<String?>(TimeAndPrayerUtils.currentMonthKeyWib())

    fun setAttendancePeriodScope(dateKey: String, monthKey: String) {
        val resolved: String? = when {
            dateKey.trim().length >= 7 -> dateKey.trim().take(7)
            monthKey.trim().isNotBlank() -> monthKey.trim()
            else -> null
        }
        if (_attendanceMonthScope.value != resolved) {
            _attendanceMonthScope.value = resolved
        }
    }

    fun resetAttendancePeriodScope() {
        val current = TimeAndPrayerUtils.currentMonthKeyWib()
        if (_attendanceMonthScope.value != current) {
            _attendanceMonthScope.value = current
        }
    }

    fun setG7PeriodScope(dateKey: String, monthKey: String) {
        val resolved: String? = when {
            dateKey.trim().length >= 7 -> dateKey.trim().take(7)
            monthKey.trim().isNotBlank() -> monthKey.trim()
            else -> null
        }
        if (_g7MonthScope.value != resolved) {
            _g7MonthScope.value = resolved
        }
    }

    fun resetG7PeriodScope() {
        val current = TimeAndPrayerUtils.currentMonthKeyWib()
        if (_g7MonthScope.value != current) {
            _g7MonthScope.value = current
        }
    }

    private val _studentLibraryBooksState = MutableStateFlow<UiState<List<LibraryBook>>>(UiState.Success(emptyList()))
    private var studentLibraryCatalogLoaded = false

    fun ensureStudentLibraryCatalogLoaded(forceRefresh: Boolean = false) {
        val active = sessionStatus.value as? SessionStatus.Active ?: return
        if (active.effectiveRole != UserRole.SISWA) return
        if (studentLibraryCatalogLoaded && !forceRefresh && _studentLibraryBooksState.value is UiState.Success) {
            return
        }
        viewModelScope.launch {
            if (_studentLibraryBooksState.value !is UiState.Success ||
                (_studentLibraryBooksState.value as UiState.Success).data.isEmpty()
            ) {
                _studentLibraryBooksState.value = UiState.Loading
            }
            val res = repository.fetchActiveLibraryBooksOnce(active.realRole, cleanEmail)
            res.onSuccess { books ->
                studentLibraryCatalogLoaded = true
                _studentLibraryBooksState.value = UiState.Success(books)
            }.onFailure { err ->
                _studentLibraryBooksState.value = UiState.Error(err.localizedMessage ?: "Gagal memuat katalog buku")
                emitMessage(err.localizedMessage ?: "Gagal memuat katalog buku perpustakaan.")
            }
        }
    }

    val accountsState: StateFlow<UiState<List<UserAccount>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            when (role) {
                null -> flowOf(UiState.Success(emptyList()))
                UserRole.SISWA -> myAccountState.map { accUi ->
                    when (accUi) {
                        is UiState.Loading -> UiState.Loading
                        is UiState.Error -> UiState.Error(accUi.message)
                        is UiState.Success -> UiState.Success(listOfNotNull(accUi.data))
                    }
                }
                UserRole.ADMIN, UserRole.WALI_KELAS, UserRole.GURU_BK, UserRole.PERPUSTAKAAN ->
                    repository.observeAccountsForRole(role, cleanEmail).toUiState("Gagal memuat daftar akun")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> = combine(
        activeQueryRoleFlow,
        _attendanceMonthScope
    ) { role, monthKey -> role to monthKey }
        .flatMapLatest { (role, monthKey) ->
            if (role == null || role == UserRole.PERPUSTAKAAN) flowOf(UiState.Success(emptyList()))
            else repository.observeAttendanceForRole(role, cleanEmail, monthKey).toUiState("Gagal memuat riwayat kehadiran")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val leaveRequestsState: StateFlow<UiState<List<LeaveRequest>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            if (role == null || role == UserRole.PERPUSTAKAAN) flowOf(UiState.Success(emptyList()))
            else repository.observeLeaveRequestsForRole(role, cleanEmail).toUiState("Gagal memuat pengajuan izin")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val g7LogsState: StateFlow<UiState<List<G7KaihLog>>> = combine(
        activeQueryRoleFlow,
        _g7MonthScope
    ) { role, monthKey -> role to monthKey }
        .flatMapLatest { (role, monthKey) ->
            when (role) {
                null -> flowOf(UiState.Success(emptyList()))
                UserRole.PERPUSTAKAAN ->
                    repository.observeTodayG7LogsForLibrary(cleanEmail, TimeAndPrayerUtils.todayDateKeyWib())
                        .toUiState("Gagal memuat data kunjungan G7KAIH perpustakaan")
                else ->
                    repository.observeG7LogsForRole(role, cleanEmail, monthKey)
                        .toUiState("Gagal memuat data G7KAIH")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val g7MessagesState: StateFlow<UiState<List<G7KaihMessage>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            if (role == null || role == UserRole.PERPUSTAKAAN) flowOf(UiState.Success(emptyList()))
            else repository.observeG7MessagesForRole(role, cleanEmail).toUiState("Gagal memuat pesan pengingat G7KAIH")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val nameCorrectionsState: StateFlow<UiState<List<NameCorrectionRequest>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            if (role == null || role == UserRole.PERPUSTAKAAN) flowOf(UiState.Success(emptyList()))
            else repository.observeNameCorrectionsForRole(role, cleanEmail).toUiState("Gagal memuat pengajuan perbaikan nama")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val libraryBooksState: StateFlow<UiState<List<LibraryBook>>> = roleContextFlow
        .flatMapLatest { (realRole, effectiveRole) ->
            when {
                realRole == null -> flowOf(UiState.Success(emptyList()))
                realRole == UserRole.PERPUSTAKAAN ||
                    (realRole == UserRole.ADMIN && effectiveRole == UserRole.PERPUSTAKAAN) ->
                    repository.observeLibraryBooksForRole(realRole, cleanEmail)
                        .toUiState("Gagal memuat katalog buku perpustakaan")
                effectiveRole == UserRole.SISWA -> _studentLibraryBooksState
                else -> flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val bookLoansState: StateFlow<UiState<List<BookLoan>>> = roleContextFlow
        .flatMapLatest { (realRole, effectiveRole) ->
            val needsLoans = realRole == UserRole.PERPUSTAKAAN ||
                realRole == UserRole.SISWA ||
                (realRole == UserRole.ADMIN && (effectiveRole == UserRole.PERPUSTAKAAN || effectiveRole == UserRole.SISWA))
            if (!needsLoans || realRole == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeBookLoansForRole(realRole, cleanEmail).toUiState("Gagal memuat riwayat peminjaman buku")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val faceDevicesState: StateFlow<UiState<List<FaceDevice>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            if (role != UserRole.ADMIN) flowOf(UiState.Success(emptyList()))
            else repository.observeFaceDevicesForAdmin(cleanEmail).toUiState("Gagal memuat daftar alat face recognition")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val deviceEventsState: StateFlow<UiState<List<DeviceFaceEvent>>> = activeQueryRoleFlow
        .flatMapLatest { role ->
            if (role != UserRole.ADMIN) flowOf(UiState.Success(emptyList()))
            else repository.observeDeviceEventsForAdmin(cleanEmail).toUiState("Gagal memuat riwayat sinkron alat")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    private val hardwareCoordinator = HardwareFaceCoordinator(
        scope = viewModelScope,
        repository = repository,
        appContext = appContext?.applicationContext,
        currentUserEmail = currentUserEmail,
        currentUserDisplayName = currentUserDisplayName,
        getAccounts = { (accountsState.value as? UiState.Success)?.data.orEmpty() },
        getSchoolConfig = { (schoolConfigState.value as? UiState.Success)?.data },
        getIsAdmin = { (sessionStatus.value as? SessionStatus.Active)?.realRole == UserRole.ADMIN },
        getDevices = { (faceDevicesState.value as? UiState.Success)?.data.orEmpty() },
        onMessage = { emitMessage(it) },
        onBusyChanged = { _isBusy.value = it }
    )

    val localServerRunning: StateFlow<Boolean> = hardwareCoordinator.localServerRunning
    val localServerPort: StateFlow<Int> = hardwareCoordinator.localServerPort
    val localServerError: StateFlow<String?> = hardwareCoordinator.localServerError
    val localWifiIps: StateFlow<List<String>> = hardwareCoordinator.localWifiIps
    val activeConnectedDeviceIds: StateFlow<Set<String>> = hardwareCoordinator.activeConnectedDeviceIds
    val lastGeneratedDeviceToken: StateFlow<Pair<String, String>?> = hardwareCoordinator.lastGeneratedDeviceToken
    val discoveredLanServices: StateFlow<List<LanDiscoveredService>> = hardwareCoordinator.discoveredServices
    val isDiscoveringLan: StateFlow<Boolean> = hardwareCoordinator.isDiscoveringLan

    private var syncedWaliEmailsOnce = false
    private var syncedLibraryEmailsOnce = false

    init {
        viewModelScope.launch {
            combine(isOnline, sessionStatus) { online, status ->
                online to (status as? SessionStatus.Active)?.realRole
            }.distinctUntilChanged().collect { (online, realRole) ->
                if (online && realRole != null) {
                    syncPendingOfflineData(manual = false)
                }
            }
        }
        viewModelScope.launch {
            combine(sessionStatus, schoolConfigState, accountsState) { session, configUi, accountsUi ->
                Triple(session, (configUi as? UiState.Success)?.data, (accountsUi as? UiState.Success)?.data)
            }.collect { (session, config, allAccounts) ->
                val active = session as? SessionStatus.Active ?: return@collect
                if (active.realRole == UserRole.ADMIN && config != null && allAccounts != null && !syncedWaliEmailsOnce) {
                    val activeWalis = allAccounts
                        .filter { it.role == UserRole.WALI_KELAS.name && it.active }
                        .map { it.email.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(50)
                    val existingWalis = config.waliEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                    if (activeWalis.any { it !in existingWalis }) {
                        syncedWaliEmailsOnce = true
                        repository.updateSchoolConfig(
                            config.copy(waliEmails = (existingWalis + activeWalis).distinct().take(50))
                        )
                    } else if (allAccounts.isNotEmpty()) {
                        syncedWaliEmailsOnce = true
                    }
                }
                if (active.realRole == UserRole.ADMIN && config != null && allAccounts != null && !syncedLibraryEmailsOnce) {
                    val activeLibs = allAccounts
                        .filter { it.role == UserRole.PERPUSTAKAAN.name && it.active }
                        .map { it.email.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(30)
                    val existingLibs = config.libraryEmails
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(30)
                    val mergedLibs = (existingLibs + activeLibs).distinct().take(30)
                    val needsConfigUpdate = mergedLibs.toSet() != existingLibs.toSet()
                    val needsStudentBackfill = mergedLibs.isNotEmpty() && allAccounts.any { acc ->
                        acc.role == UserRole.SISWA.name && acc.active &&
                            mergedLibs.any { libEmail ->
                                acc.libraryEmails.none { it.equals(libEmail, ignoreCase = true) }
                            }
                    }
                    if (needsConfigUpdate || needsStudentBackfill) {
                        syncedLibraryEmailsOnce = true
                        repository.syncLibraryPermissionsIfNeeded(
                            schoolConfig = config.copy(libraryEmails = mergedLibs),
                            allAccounts = allAccounts
                        )
                    } else if (allAccounts.isNotEmpty()) {
                        syncedLibraryEmailsOnce = true
                    }
                }
            }
        }
        viewModelScope.launch {
            faceDevicesState.collect { ui ->
                val list = (ui as? UiState.Success)?.data.orEmpty()
                hardwareCoordinator.onDevicesSnapshot(list)
            }
        }
        viewModelScope.launch {
            deviceEventsState.collect { ui ->
                val list = (ui as? UiState.Success)?.data.orEmpty()
                hardwareCoordinator.onCloudBridgeEventsSnapshot(list)
            }
        }
    }

    fun syncPendingOfflineData(manual: Boolean = true) {
        val realRole = (sessionStatus.value as? SessionStatus.Active)?.realRole ?: return
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val res = repository.syncPendingOfflineData(cleanEmail, realRole)
            _isSyncing.value = false
            res.onSuccess { summary ->
                when {
                    summary.syncedCount > 0 -> {
                        emitMessage("${summary.syncedCount} data offline berhasil disinkronkan ke server.")
                    }
                    manual && summary.remainingCount > 0 -> {
                        emitMessage("Masih ada ${summary.remainingCount} data menunggu koneksi stabil.")
                    }
                    manual -> {
                        emitMessage("Semua data sudah tersinkron dengan server.")
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    emitMessage(err.localizedMessage ?: "Gagal menyinkronkan data offline.")
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiState(defaultError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w("MainViewModel", defaultError, root)
                emit(UiState.Error(root.localizedMessage ?: defaultError))
            }

    fun setPreviewRole(role: UserRole?) {
        _previewRole.value = if (role == UserRole.ADMIN) null else role
    }

    fun setPreviewClass(className: String) {
        _previewClass.value = className
    }

    fun setPreviewStudentEmail(email: String) {
        _previewStudentEmail.value = email
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun initializeSchool(schoolName: String, lat: Double, lon: Double) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.initializeSchoolConfig(schoolName, lat, lon)
            _isBusy.value = false
            res.onSuccess { emitMessage("Sekolah berhasil diinisialisasi. Anda masuk sebagai Admin.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Gagal menginisialisasi sekolah.") }
        }
    }

    fun updateSchoolConfig(config: SchoolConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val allAccounts = (accountsState.value as? UiState.Success)?.data.orEmpty()
            val activeWalis = (config.waliEmails +
                allAccounts.filter { it.role == UserRole.WALI_KELAS.name && it.active }.map { it.email })
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(50)
            val res = repository.updateSchoolConfig(config.copy(waliEmails = activeWalis))
            _isBusy.value = false
            res.onSuccess { emitMessage("Pengaturan lokasi, jadwal shalat, presensi & G7KAIH disimpan.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Gagal menyimpan pengaturan.") }
        }
    }

    fun setG7KaihNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.setG7KaihNotificationsEnabled(enabled)
            _isBusy.value = false
            res.onSuccess {
                val msg = if (enabled) {
                    "Notifikasi & alarm kegiatan G7KAIH siswa diaktifkan."
                } else {
                    "Notifikasi & alarm kegiatan G7KAIH siswa dinonaktifkan."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengubah status notifikasi G7KAIH.")
            }
        }
    }

    fun setDzuhurAttendanceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.setDzuhurAttendanceEnabled(enabled)
            _isBusy.value = false
            res.onSuccess {
                val msg = if (enabled) {
                    "Presensi Shalat Dzuhur (Senin–Jumat) diaktifkan & terhubung otomatis ke G7KAIH Beribadah."
                } else {
                    "Presensi Shalat Dzuhur di sekolah dinonaktifkan. Pencatatan Shalat Dzuhur dilakukan manual oleh siswa."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengubah pengaturan presensi Shalat Dzuhur.")
            }
        }
    }

    fun setHealthyMenuSelectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.setHealthyMenuSelectionEnabled(enabled)
            _isBusy.value = false
            res.onSuccess {
                val msg = if (enabled) {
                    "Pilihan menu Makan Sehat & Bergizi untuk siswa diaktifkan."
                } else {
                    "Pilihan menu Makan Sehat & Bergizi untuk siswa dinonaktifkan."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengubah status pilihan menu Makan Sehat.")
            }
        }
    }

    fun saveAccount(
        existing: UserAccount?,
        fullName: String,
        username: String,
        email: String,
        role: UserRole,
        identityNumber: String,
        className: String,
        religion: String,
        gender: String,
        webPassword: String = "",
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val res = repository.saveUserAccount(
                existingAccount = existing,
                fullName = fullName,
                username = username,
                email = email,
                role = role,
                identityNumber = identityNumber,
                className = className,
                religion = religion,
                gender = gender,
                schoolConfig = config,
                allAccounts = allAccounts,
                webPassword = webPassword
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Akun ${role.label} \"$fullName\" berhasil disimpan.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menyimpan akun.")
            }
        }
    }

    fun importAccountsBulk(
        rows: List<ParsedAccountRow>,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val res = repository.importAccountsBulk(
                rows = rows,
                schoolConfig = config,
                allAccounts = allAccounts
            )
            _isBusy.value = false
            res.onSuccess { summary ->
                emitMessage(
                    "Impor Excel berhasil: ${summary.created} akun baru, ${summary.updated} akun diperbarui."
                )
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengimpor akun dari Excel.")
            }
        }
    }

    fun toggleAccountActive(account: UserAccount, active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val res = repository.setAccountActive(account, active, config, allAccounts)
            _isBusy.value = false
            res.onSuccess {
                val statusMsg = if (active) "diaktifkan" else "dinonaktifkan"
                emitMessage("Akses login ${account.fullName} $statusMsg.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengubah status akses login.")
            }
        }
    }

    fun deleteAccount(account: UserAccount) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val res = repository.deleteAccount(account, config, allAccounts)
            _isBusy.value = false
            res.onSuccess { emitMessage("Akun ${account.fullName} dihapus.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Gagal menghapus akun.") }
        }
    }

    fun enrollStudentFace(
        student: UserAccount,
        embedding: List<Double>,
        facePhotoBase64: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.enrollStudentFace(student.id, embedding, facePhotoBase64)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Data wajah biometrik ${student.fullName} berhasil direkam.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal merekam wajah.")
            }
        }
    }

    fun clearStudentFace(student: UserAccount) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.clearStudentFace(student.id)
            _isBusy.value = false
            res.onSuccess { emitMessage("Data wajah ${student.fullName} dihapus.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Gagal menghapus data wajah.") }
        }
    }

    fun recordFaceAttendance(
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        checkInTimeWib: String,
        faceMatchScore: Double,
        latitude: Double,
        longitude: Double,
        distanceMeters: Double,
        withinRadius: Boolean,
        notes: String = "Presensi wajah biometrik terverifikasi",
        status: AttendanceStatus = AttendanceStatus.HADIR,
        direction: AttendanceDirection = AttendanceDirection.DATANG,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val resolvedWaliEmail = allAccounts.firstOrNull {
                it.role == UserRole.WALI_KELAS.name &&
                    it.active &&
                    it.className.equals(student.className, ignoreCase = true)
            }?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                ?: student.waliKelasEmail.trim().lowercase()
            val resolvedBkEmails = ((config?.bkEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email } +
                student.bkEmails)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)
            val resolvedAdminEmails = ((config?.adminEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email } +
                student.adminEmails +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL +
                cleanEmail)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val res = repository.recordFaceAttendance(
                student = student,
                dateKey = dateKey,
                monthKey = monthKey,
                checkInTimeWib = checkInTimeWib,
                faceMatchScore = faceMatchScore,
                latitude = latitude,
                longitude = longitude,
                distanceMeters = distanceMeters,
                withinRadius = withinRadius,
                recordedByName = currentUserDisplayName.ifBlank { cleanEmail },
                notes = notes,
                status = status,
                direction = direction,
                resolvedWaliKelasEmail = resolvedWaliEmail,
                resolvedBkEmails = resolvedBkEmails,
                resolvedAdminEmails = resolvedAdminEmails
            )
            _isBusy.value = false
            res.onSuccess { writeRes ->
                val punctualityTag = if (status == AttendanceStatus.HADIR) {
                    val eval = if (direction == AttendanceDirection.DATANG) {
                        TimeAndPrayerUtils.evaluateCheckInPunctuality(checkInTimeWib, config)
                    } else {
                        TimeAndPrayerUtils.evaluateCheckOutPunctuality(checkInTimeWib, config)
                    }
                    eval?.let { " (${it.label})" }.orEmpty()
                } else {
                    ""
                }
                val msg = if (writeRes.syncedToCloud) {
                    "Kehadiran ${direction.label} ${student.fullName} (${student.className}) tercatat$punctualityTag!"
                } else {
                    "Kehadiran ${direction.label} ${student.fullName} tersimpan offline$punctualityTag & akan disinkronkan saat online."
                }
                emitMessage(msg)
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mencatat kehadiran ${direction.label.lowercase()}.")
            }
        }
    }

    fun recordDzuhurAttendance(
        student: UserAccount,
        dateKey: String,
        monthKey: String,
        prayerTimeWib: String,
        faceMatchScore: Double,
        latitude: Double,
        longitude: Double,
        distanceMeters: Double,
        withinRadius: Boolean,
        methodNote: String = "Presensi wajah Shalat Dzuhur di sekolah",
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val resolvedWaliEmail = allAccounts.firstOrNull {
                it.role == UserRole.WALI_KELAS.name &&
                    it.active &&
                    it.className.equals(student.className, ignoreCase = true)
            }?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                ?: student.waliKelasEmail.trim().lowercase()
            val resolvedBkEmails = ((config?.bkEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.GURU_BK.name && it.active }.map { it.email } +
                student.bkEmails)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)
            val resolvedAdminEmails = ((config?.adminEmails ?: emptyList()) +
                allAccounts.filter { it.role == UserRole.ADMIN.name && it.active }.map { it.email } +
                student.adminEmails +
                AppConstants.BOOTSTRAPPED_ADMIN_EMAIL +
                cleanEmail)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val res = repository.recordDzuhurAttendance(
                student = student,
                dateKey = dateKey,
                monthKey = monthKey,
                prayerTimeWib = prayerTimeWib,
                faceMatchScore = faceMatchScore,
                latitude = latitude,
                longitude = longitude,
                distanceMeters = distanceMeters,
                withinRadius = withinRadius,
                recordedByName = currentUserDisplayName.ifBlank { cleanEmail },
                schoolConfig = config,
                methodNote = methodNote,
                resolvedWaliKelasEmail = resolvedWaliEmail,
                resolvedBkEmails = resolvedBkEmails,
                resolvedAdminEmails = resolvedAdminEmails
            )
            _isBusy.value = false
            res.onSuccess { writeRes ->
                val punctualityTag = if (writeRes.onTime) "Tepat Waktu" else "Terlambat"
                val msg = if (writeRes.syncedToCloud) {
                    "Shalat Dzuhur ${student.fullName} (${student.className}) tercatat ($punctualityTag) & otomatis masuk ke G7KAIH Beribadah!"
                } else {
                    "Shalat Dzuhur ${student.fullName} tersimpan offline ($punctualityTag) & akan disinkronkan ke G7KAIH saat online."
                }
                emitMessage(msg)
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mencatat presensi Shalat Dzuhur.")
            }
        }
    }

    fun submitLeaveRequest(
        student: UserAccount,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentBase64: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitLeaveRequest(student, leaveType, startDate, endDate, reason, attachmentBase64)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengajuan ${leaveType.label} berhasil dikirim.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengirim pengajuan.")
            }
        }
    }

    fun reviewLeaveRequest(
        request: LeaveRequest,
        newStatus: LeaveStatus,
        reviewNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val realRole = (sessionStatus.value as? SessionStatus.Active)?.realRole ?: UserRole.WALI_KELAS
            val res = repository.reviewLeaveRequest(
                request = request,
                newStatus = newStatus,
                reviewerName = currentUserDisplayName.ifBlank { cleanEmail },
                reviewNote = reviewNote,
                reviewerRole = realRole
            )
            _isBusy.value = false
            res.onSuccess {
                val suffix = if (newStatus == LeaveStatus.DISETUJUI &&
                    (realRole == UserRole.ADMIN || realRole == UserRole.WALI_KELAS || realRole == UserRole.GURU_BK)
                ) " & otomatis tercatat di kehadiran" else ""
                emitMessage("Pengajuan ${request.studentName} ${newStatus.label.lowercase()}$suffix.")
            }.onFailure { emitMessage(it.localizedMessage ?: "Gagal memproses pengajuan.") }
        }
    }

    fun upsertG7KaihLog(log: G7KaihLog, successMessage: String = "Aktivitas G7KAIH berhasil disimpan.") {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.upsertG7KaihLog(log)
            _isBusy.value = false
            res.onSuccess { writeRes ->
                val msg = if (writeRes.syncedToCloud) {
                    successMessage
                } else {
                    "Tersimpan di perangkat (offline). Akan otomatis disinkronkan saat internet aktif."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menyimpan aktivitas G7KAIH.")
            }
        }
    }

    fun sendG7ReminderMessages(
        targets: List<UserAccount>,
        title: String,
        bodyTemplate: String,
        pendingHabitsByEmail: Map<String, List<String>>,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val realRole = (sessionStatus.value as? SessionStatus.Active)?.realRole ?: UserRole.WALI_KELAS
            val senderName = (sessionStatus.value as? SessionStatus.Active)?.account?.fullName
                ?.takeIf { it.isNotBlank() }
                ?: currentUserDisplayName.ifBlank { cleanEmail }
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val res = repository.sendG7ReminderMessages(
                targets = targets,
                senderName = senderName,
                senderRole = realRole,
                title = title,
                bodyTemplate = bodyTemplate,
                pendingHabitsByEmail = pendingHabitsByEmail,
                schoolConfig = config
            )
            _isBusy.value = false
            res.onSuccess { count ->
                emitMessage("Pesan pengingat G7KAIH terkirim ke $count siswa.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengirim pesan pengingat.")
            }
        }
    }

    fun markG7MessageRead(message: G7KaihMessage) {
        viewModelScope.launch {
            repository.markG7MessageRead(message)
                .onFailure { emitMessage(it.localizedMessage ?: "Gagal menandai pesan sudah dibaca.") }
        }
    }

    fun updateOwnProfile(
        fullName: String,
        identityNumber: String,
        facePhotoBase64: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val active = sessionStatus.value as? SessionStatus.Active
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val res = repository.updateOwnProfile(
                account = active?.account,
                fallbackEmail = cleanEmail,
                role = active?.realRole ?: UserRole.WALI_KELAS,
                fullName = fullName,
                identityNumber = identityNumber,
                facePhotoBase64 = facePhotoBase64,
                schoolConfig = config
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Profil berhasil diperbarui.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal memperbarui profil.")
            }
        }
    }

    fun updateOwnCredentials(
        newUsername: String,
        newPassword: String,
        newEmail: String,
        onLocalAccountUpdated: (UserAccount) -> Unit = {},
        onEmailChangedRequireRelogin: (String) -> Unit = {},
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val active = sessionStatus.value as? SessionStatus.Active
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val allAccounts = (accountsState.value as? UiState.Success)?.data ?: emptyList()
            val res = repository.updateOwnCredentials(
                account = active?.account,
                fallbackEmail = cleanEmail,
                fallbackDisplayName = currentUserDisplayName,
                role = active?.realRole ?: UserRole.SISWA,
                newUsername = newUsername,
                newPassword = newPassword,
                newEmail = newEmail,
                schoolConfig = config,
                allAccounts = allAccounts
            )
            _isBusy.value = false
            res.onSuccess { result ->
                if (!result.syncedToCloud) {
                    onLocalAccountUpdated(result.updatedAccount)
                }
                if (result.emailChanged) {
                    onDone()
                    onEmailChangedRequireRelogin(
                        "Email login diubah menjadi ${result.updatedAccount.email}. Silakan masuk kembali menggunakan akun Google baru atau username & sandi Anda."
                    )
                } else {
                    emitMessage(
                        if (result.syncedToCloud) "Username & kredensial login berhasil diperbarui."
                        else "Username & kata sandi diperbarui secara lokal."
                    )
                    onDone()
                }
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal memperbarui kredensial login.")
            }
        }
    }

    fun generateStudentBarcodes(students: List<UserAccount>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.generateStudentBarcodes(students)
            _isBusy.value = false
            res.onSuccess { count ->
                emitMessage("Kode Balok NISN berhasil dibuat untuk $count siswa.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal membuat Kode Balok siswa.")
            }
        }
    }

    fun generateStudentCards(students: List<UserAccount>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.generateStudentCards(students)
            _isBusy.value = false
            res.onSuccess { count ->
                emitMessage("Kartu Siswa & Kode Balok berhasil dibuat untuk $count siswa.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal membuat Kartu Siswa.")
            }
        }
    }

    fun submitNameCorrectionRequest(
        student: UserAccount,
        requestedFullName: String,
        documentType: String,
        documentPhotoBase64: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitNameCorrectionRequest(
                student = student,
                requestedFullName = requestedFullName,
                documentType = documentType,
                documentPhotoBase64 = documentPhotoBase64
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengajuan perbaikan nama telah dikirim ke Admin.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengirim pengajuan perbaikan nama.")
            }
        }
    }

    fun reviewNameCorrectionRequest(
        request: NameCorrectionRequest,
        approved: Boolean,
        reviewNote: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val reviewerName = (sessionStatus.value as? SessionStatus.Active)?.account?.fullName
                ?.takeIf { it.isNotBlank() }
                ?: currentUserDisplayName.ifBlank { cleanEmail }
            val res = repository.reviewNameCorrectionRequest(
                request = request,
                approved = approved,
                reviewerName = reviewerName,
                reviewNote = reviewNote
            )
            _isBusy.value = false
            res.onSuccess {
                val msg = if (approved) {
                    "Nama ${request.currentFullName} resmi diperbarui menjadi ${request.requestedFullName}."
                } else {
                    "Pengajuan perbaikan nama ${request.currentFullName} ditolak."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal memproses pengajuan perbaikan nama.")
            }
        }
    }

    fun startLocalDeviceServer(port: Int = hardwareCoordinator.localServerPort.value) =
        hardwareCoordinator.startLocalServer(port)

    fun stopLocalDeviceServer() = hardwareCoordinator.stopLocalServer()

    fun refreshLocalWifiIps() = hardwareCoordinator.refreshLocalWifiIps()

    fun clearLastGeneratedDeviceToken() = hardwareCoordinator.clearLastGeneratedToken()

    fun getFaceDevicePlainToken(deviceId: String): String =
        hardwareCoordinator.getPlainTokenLocally(deviceId)

    fun saveFaceDevice(
        existing: FaceDevice?,
        name: String,
        deviceCode: String,
        protocol: FaceDeviceProtocol,
        locationLabel: String,
        endpointUrl: String,
        plainTokenInput: String,
        directionMode: DeviceDirectionMode,
        autoRecordAttendance: Boolean,
        autoEnrollFace: Boolean,
        onDone: (FaceDevice) -> Unit = {}
    ) = hardwareCoordinator.saveFaceDevice(
        existing = existing,
        name = name,
        deviceCode = deviceCode,
        protocol = protocol,
        locationLabel = locationLabel,
        endpointUrl = endpointUrl,
        plainTokenInput = plainTokenInput,
        directionMode = directionMode,
        autoRecordAttendance = autoRecordAttendance,
        autoEnrollFace = autoEnrollFace,
        onDone = onDone
    )

    fun regenerateFaceDeviceToken(device: FaceDevice) =
        hardwareCoordinator.regenerateToken(device)

    fun toggleFaceDeviceActive(device: FaceDevice, active: Boolean) =
        hardwareCoordinator.toggleDeviceActive(device, active)

    fun deleteFaceDevice(device: FaceDevice) =
        hardwareCoordinator.deleteDevice(device)

    fun testFaceDeviceConnection(device: FaceDevice) =
        hardwareCoordinator.testDeviceConnection(device)

    fun syncStudentsToDevice(device: FaceDevice) =
        hardwareCoordinator.syncRosterToDevice(device)

    fun connectFaceDevice(device: FaceDevice) =
        hardwareCoordinator.connectDevice(device)

    fun disconnectFaceDevice(deviceId: String) =
        hardwareCoordinator.disconnectDevice(deviceId)

    fun startLanDeviceDiscovery() =
        hardwareCoordinator.startLanDiscovery()

    fun stopLanDeviceDiscovery() =
        hardwareCoordinator.stopLanDiscovery()

    fun submitUsbHidScan(
        device: FaceDevice?,
        rawInput: String,
        eventType: DeviceEventType = DeviceEventType.ATTENDANCE,
        directionOverride: AttendanceDirection? = null
    ) = hardwareCoordinator.submitUsbHidScan(device, rawInput, eventType, directionOverride)

    // =====================================================
    // PERPUSTAKAAN & PEMINJAMAN BUKU SISWA
    // =====================================================

    private fun currentStaffDisplayName(): String =
        (sessionStatus.value as? SessionStatus.Active)?.account?.fullName
            ?.takeIf { it.isNotBlank() }
            ?: currentUserDisplayName.ifBlank { cleanEmail }

    fun saveLibraryBook(
        existing: LibraryBook?,
        title: String,
        publisher: String,
        bookCode: String,
        stock: Long = 1L,
        active: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val books = (libraryBooksState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.saveLibraryBook(
                existingBook = existing,
                title = title,
                publisher = publisher,
                bookCode = bookCode,
                stock = stock,
                active = active,
                schoolConfig = config,
                existingBooks = books
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Buku \"${title.trim()}\" berhasil disimpan.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menyimpan buku perpustakaan.")
            }
        }
    }

    fun importLibraryBooksBulk(
        rows: List<ParsedLibraryBookRow>,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val books = (libraryBooksState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.importLibraryBooksBulk(
                rows = rows,
                schoolConfig = config,
                existingBooks = books
            )
            _isBusy.value = false
            res.onSuccess { summary ->
                emitMessage(
                    "Impor buku Excel berhasil: ${summary.created} buku baru, ${summary.updated} buku diperbarui."
                )
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengimpor data buku dari Excel.")
            }
        }
    }

    fun toggleLibraryBookActive(book: LibraryBook, active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.setLibraryBookActive(book, active)
            _isBusy.value = false
            res.onSuccess {
                val label = if (active) "diaktifkan" else "dinonaktifkan"
                emitMessage("Buku \"${book.title}\" $label.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengubah status buku.")
            }
        }
    }

    fun deleteLibraryBook(book: LibraryBook) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteLibraryBook(book)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Buku \"${book.title}\" dihapus dari katalog.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menghapus buku.")
            }
        }
    }

    fun submitBookLoanRequest(
        student: UserAccount,
        book: LibraryBook,
        borrowNote: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val existingLoans = (bookLoansState.value as? UiState.Success)?.data.orEmpty()
            val res = repository.submitBookLoanRequest(
                student = student,
                book = book,
                borrowNote = borrowNote,
                schoolConfig = config,
                existingLoans = existingLoans
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengajuan pinjam \"${book.title}\" dikirim ke Perpustakaan & langsung tercatat di Gemar Belajar G7KAIH.")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mengajukan peminjaman buku.")
            }
        }
    }

    fun recordLibraryVisit(student: UserAccount) {
        viewModelScope.launch {
            _isBusy.value = true
            val config = (schoolConfigState.value as? UiState.Success)?.data
            val res = repository.recordLibraryVisit(
                student = student,
                staffName = currentStaffDisplayName(),
                schoolConfig = config
            )
            _isBusy.value = false
            res.onSuccess { writeRes ->
                val msg = if (writeRes.syncedToCloud) {
                    "Kunjungan ${student.fullName} dicatat & langsung masuk ke G7KAIH Gemar Belajar."
                } else {
                    "Kunjungan ${student.fullName} tersimpan offline & akan disinkronkan."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal mencatat kunjungan perpustakaan.")
            }
        }
    }

    fun approveBookLoan(
        loan: BookLoan,
        reviewNote: String = "",
        markTakenNow: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.approveBookLoan(
                loan = loan,
                reviewerName = currentStaffDisplayName(),
                reviewNote = reviewNote,
                markTakenNow = markTakenNow
            )
            _isBusy.value = false
            res.onSuccess {
                val msg = if (markTakenNow) {
                    "Peminjaman \"${loan.bookTitle}\" oleh ${loan.studentName} disetujui & ditandai sudah diambil."
                } else {
                    "Peminjaman \"${loan.bookTitle}\" oleh ${loan.studentName} disetujui (menunggu diambil)."
                }
                emitMessage(msg)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menyetujui peminjaman buku.")
            }
        }
    }

    fun markBookLoanTaken(loan: BookLoan) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.markBookLoanTaken(
                loan = loan,
                staffName = currentStaffDisplayName()
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Buku \"${loan.bookTitle}\" ditandai sudah diambil oleh ${loan.studentName}.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menandai buku sudah diambil.")
            }
        }
    }

    fun markBookLoanReturned(loan: BookLoan, returnNote: String = "") {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.markBookLoanReturned(
                loan = loan,
                staffName = currentStaffDisplayName(),
                returnNote = returnNote
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Buku \"${loan.bookTitle}\" dari ${loan.studentName} ditandai sudah dikembalikan.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menandai pengembalian buku.")
            }
        }
    }

    fun rejectBookLoan(loan: BookLoan, reviewNote: String = "") {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.rejectBookLoan(
                loan = loan,
                reviewerName = currentStaffDisplayName(),
                reviewNote = reviewNote
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengajuan pinjam \"${loan.bookTitle}\" oleh ${loan.studentName} ditolak.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal menolak peminjaman buku.")
            }
        }
    }

    fun cancelBookLoan(loan: BookLoan) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.cancelBookLoan(loan)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengajuan peminjaman \"${loan.bookTitle}\" dibatalkan.")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Gagal membatalkan pengajuan.")
            }
        }
    }

    override fun onCleared() {
        hardwareCoordinator.dispose()
        super.onCleared()
    }
}
