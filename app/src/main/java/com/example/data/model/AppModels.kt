package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class UserRole(val label: String) {
    ADMIN("Admin Sekolah"),
    WALI_KELAS("Wali Kelas"),
    GURU_BK("Guru BK"),
    PERPUSTAKAAN("Perpustakaan"),
    SISWA("Siswa");

    companion object {
        fun fromRaw(raw: String): UserRole =
            entries.firstOrNull { it.name == raw } ?: SISWA
    }
}

enum class AttendanceStatus(val label: String) {
    HADIR("Hadir"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    ALPHA("Alpha");

    companion object {
        fun fromRaw(raw: String): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: HADIR
    }
}

enum class AttendanceDirection(val label: String) {
    DATANG("Datang"),
    PULANG("Pulang");

    companion object {
        fun fromRaw(raw: String): AttendanceDirection =
            entries.firstOrNull { it.name == raw } ?: DATANG
    }
}

enum class LeaveType(val label: String) {
    IZIN("Izin"),
    SAKIT("Sakit"),
    DISPENSASI("Dispensasi"),
    LAINNYA("Lainnya");

    companion object {
        fun fromRaw(raw: String): LeaveType =
            entries.firstOrNull { it.name == raw } ?: IZIN
    }
}

enum class LeaveStatus(val label: String) {
    MENUNGGU("Menunggu"),
    DISETUJUI("Disetujui"),
    DITOLAK("Ditolak");

    companion object {
        fun fromRaw(raw: String): LeaveStatus =
            entries.firstOrNull { it.name == raw } ?: MENUNGGU
    }
}

@Keep
@IgnoreExtraProperties
data class SchoolConfig(
    @DocumentId val id: String = "",
    val schoolName: String = "SMP Negeri 3 Ponggok",
    val latitude: Double = -8.0219,
    val longitude: Double = 112.1489,
    val radiusMeters: Long = 150L,
    val geofenceEnabled: Boolean = true,
    val regionName: String = "Kab. Blitar (WIB)",
    val subuhTime: String = "04:05",
    val dzuhurTime: String = "11:32",
    val asharTime: String = "14:54",
    val maghribTime: String = "17:38",
    val isyaTime: String = "18:50",
    // Pengaturan Kegiatan G7KAIH (dikendalikan Admin untuk Siswa)
    val wakeUpStartTime: String = "04:00",
    val wakeUpEndTime: String = "05:30",
    val wakeUpTimeLocked: Boolean = true,
    val exerciseFreeTime: Boolean = true,
    val exerciseStartTime: String = "05:30",
    val exerciseEndTime: String = "07:00",
    val mealTimeLocked: Boolean = true,
    val breakfastStartTime: String = "06:00",
    val breakfastEndTime: String = "10:00",
    val lunchStartTime: String = "11:00",
    val lunchEndTime: String = "15:00",
    val dinnerStartTime: String = "17:00",
    val dinnerEndTime: String = "19:00",
    val studyTimeLocked: Boolean = false,
    val studyStartTime: String = "19:00",
    val studyEndTime: String = "21:00",
    val communityPhotoRequired: Boolean = true,
    val sleepStartTime: String = "20:00",
    val sleepEndTime: String = "22:00",
    val sleepTimeLocked: Boolean = true,
    // Pengaturan Waktu Presensi Kehadiran (Datang & Pulang)
    val attendanceCheckInStartTime: String = "06:00",
    val attendanceCheckInEndTime: String = "07:15",
    val attendanceCheckOutStartTime: String = "13:30",
    val attendanceCheckOutEndTime: String = "16:30",
    val attendanceTimeLocked: Boolean = false,
    // Pengaturan Notifikasi & Alarm G7KAIH (hanya dikendalikan Admin, Wali Kelas, dan Guru BK)
    val g7NotificationsEnabled: Boolean = true,
    // Pengaturan Presensi Shalat Dzuhur Senin–Jumat terintegrasi otomatis ke G7KAIH Beribadah
    val dzuhurAttendanceEnabled: Boolean = true,
    // Pengaturan Pilihan Menu Makan Sehat dan Bergizi G7KAIH (dikendalikan Admin)
    val healthyMenuSelectionEnabled: Boolean = true,
    val healthyMealMenuOptions: List<String> = emptyList(),
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val adminEmails: List<String> = emptyList(),
    val bkEmails: List<String> = emptyList(),
    val waliEmails: List<String> = emptyList(),
    val libraryEmails: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val fullName: String = "",
    val username: String = "",
    val webPasswordHash: String = "",
    val mustChangeCredentials: Boolean = false,
    val email: String = "",
    val role: String = UserRole.SISWA.name,
    val identityNumber: String = "",
    val className: String = "",
    val religion: String = "Islam",
    val gender: String = "Laki-laki",
    val faceEnrolled: Boolean = false,
    val faceEmbedding: List<Double> = emptyList(),
    val facePhotoBase64: String = "",
    val faceUpdatedAt: Timestamp? = null,
    val barcodeValue: String = "",
    val studentCardEnabled: Boolean = false,
    val studentCardUpdatedAt: Timestamp? = null,
    val active: Boolean = true,
    val waliKelasEmail: String = "",
    val bkEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val libraryEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val studentNisn: String = "",
    val className: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val status: String = AttendanceStatus.HADIR.name,
    val checkInTimeWib: String = "",
    val checkOutTimeWib: String = "",
    val dzuhurTimeWib: String = "",
    val dzuhurOnTime: Boolean = false,
    val faceMatchScore: Double = 0.0,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val distanceMeters: Double = 0.0,
    val withinRadius: Boolean = true,
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val notes: String = "",
    val waliKelasEmail: String = "",
    val bkEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AttendanceStatus = AttendanceStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val className: String = "",
    val leaveType: String = LeaveType.IZIN.name,
    val startDate: String = "",
    val endDate: String = "",
    val reason: String = "",
    val attachmentBase64: String = "",
    val status: String = LeaveStatus.MENUNGGU.name,
    val reviewedByName: String = "",
    val reviewNote: String = "",
    val waliKelasEmail: String = "",
    val bkEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun typeEnum(): LeaveType = LeaveType.fromRaw(leaveType)
    fun statusEnum(): LeaveStatus = LeaveStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class G7KaihLog(
    @DocumentId val id: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val className: String = "",
    val religion: String = "Islam",
    val dateKey: String = "",
    val monthKey: String = "",
    // 1. Bangun Pagi (mulai 04:00 WIB)
    val wakeUpDone: Boolean = false,
    val wakeUpTimeWib: String = "",
    val wakeUpOnTime: Boolean = false,
    // 2. Beribadah (Islam: 5 waktu sesuai jadwal daerah; lainnya: catatan ibadah)
    val worshipDone: Boolean = false,
    val worshipSubuhTime: String = "",
    val worshipSubuhOnTime: Boolean = false,
    val worshipDzuhurTime: String = "",
    val worshipDzuhurOnTime: Boolean = false,
    val worshipDzuhurSource: String = "",
    val worshipAsharTime: String = "",
    val worshipAsharOnTime: Boolean = false,
    val worshipMaghribTime: String = "",
    val worshipMaghribOnTime: Boolean = false,
    val worshipIsyaTime: String = "",
    val worshipIsyaOnTime: Boolean = false,
    val worshipGeneralTime: String = "",
    val worshipGeneralNote: String = "",
    // 3. Berolahraga
    val exerciseDone: Boolean = false,
    val exerciseType: String = "",
    val exerciseTimeWib: String = "",
    // 4. Makan Sehat dan Bergizi (3x sehari)
    val mealBreakfastDone: Boolean = false,
    val mealLunchDone: Boolean = false,
    val mealDinnerDone: Boolean = false,
    val mealMenuNote: String = "",
    // 5. Gemar Belajar (mulai 19:00 WIB atau otomatis dari aktivitas perpustakaan)
    val studyDone: Boolean = false,
    val studyTimeWib: String = "",
    val studySubject: String = "",
    val studyOnTime: Boolean = false,
    val libraryVisitDone: Boolean = false,
    val libraryVisitTimeWib: String = "",
    val libraryVisitRecordedBy: String = "",
    val libraryBorrowedBookTitle: String = "",
    val libraryBorrowedTimeWib: String = "",
    // 6. Bermasyarakat (wajib foto kegiatan maks. 100 KB)
    val communityDone: Boolean = false,
    val communityActivity: String = "",
    val communityPhotoBase64: String = "",
    val communityTimeWib: String = "",
    // 7. Tidur Cepat (20:00 - 22:00 WIB)
    val sleepDone: Boolean = false,
    val sleepTimeWib: String = "",
    val sleepOnTime: Boolean = false,
    val completedCount: Long = 0L,
    val waliKelasEmail: String = "",
    val bkEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val libraryEmails: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class G7KaihMessage(
    @DocumentId val id: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val className: String = "",
    val dateKey: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val senderRole: String = UserRole.WALI_KELAS.name,
    val title: String = "",
    val body: String = "",
    val pendingHabits: List<String> = emptyList(),
    val readByStudent: Boolean = false,
    val readAtTimeWib: String = "",
    val waliKelasEmail: String = "",
    val bkEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun senderRoleEnum(): UserRole = UserRole.fromRaw(senderRole)
}

enum class NameCorrectionStatus(val label: String) {
    MENUNGGU("Menunggu Verifikasi"),
    DISETUJUI("Disetujui"),
    DITOLAK("Ditolak");

    companion object {
        fun fromRaw(raw: String): NameCorrectionStatus =
            entries.firstOrNull { it.name == raw } ?: MENUNGGU
    }
}

@Keep
@IgnoreExtraProperties
data class NameCorrectionRequest(
    @DocumentId val id: String = "",
    val studentAccountId: String = "",
    val currentFullName: String = "",
    val requestedFullName: String = "",
    val studentEmail: String = "",
    val studentNisn: String = "",
    val className: String = "",
    val documentType: String = "KK / Akte",
    val documentPhotoBase64: String = "",
    val status: String = NameCorrectionStatus.MENUNGGU.name,
    val reviewedByName: String = "",
    val reviewNote: String = "",
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun statusEnum(): NameCorrectionStatus = NameCorrectionStatus.fromRaw(status)
}

enum class FaceDeviceProtocol(val label: String, val description: String) {
    LOCAL_WEBHOOK(
        label = "Webhook LAN (Push dari Alat)",
        description = "Alat atau gateway sekolah mengirim event wajah secara real-time ke server lokal aplikasi di jaringan Wi-Fi sekolah."
    ),
    LAN_HTTP_POLL(
        label = "HTTP API / Polling LAN",
        description = "Aplikasi menarik data scan & perekaman wajah secara berkala (real-time) dari IP/URL mesin di jaringan sekolah."
    ),
    WEBSOCKET(
        label = "WebSocket Real-Time",
        description = "Koneksi dua arah berkecepatan tinggi (ws:// LAN atau wss://) untuk menerima hasil pindai seketika."
    ),
    CLOUD_BRIDGE(
        label = "Cloud Bridge (Firestore)",
        description = "Terminal/kiosk atau bridge sekolah mengirim data langsung ke koleksi Firestore device_scan_events."
    ),
    USB_HID(
        label = "Terminal USB / HID / Bluetooth",
        description = "Alat face recognition / scanner eksternal yang terhubung langsung ke perangkat Android via kabel USB OTG atau Bluetooth."
    );

    companion object {
        fun fromRaw(raw: String): FaceDeviceProtocol =
            entries.firstOrNull { it.name == raw } ?: LOCAL_WEBHOOK
    }
}

enum class DeviceDirectionMode(val label: String) {
    AUTO_SCHEDULE("Otomatis Sesuai Jam Datang/Pulang"),
    DATANG("Selalu Presensi Datang"),
    PULANG("Selalu Presensi Pulang");

    companion object {
        fun fromRaw(raw: String): DeviceDirectionMode =
            entries.firstOrNull { it.name == raw } ?: AUTO_SCHEDULE
    }
}

enum class DeviceConnectionStatus(val label: String) {
    CONNECTED("Terhubung"),
    READY("Siap Menerima"),
    OFFLINE("Terputus"),
    ERROR("Gangguan");

    companion object {
        fun fromRaw(raw: String): DeviceConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: READY
    }
}

enum class DeviceEventType(val label: String) {
    ATTENDANCE("Presensi Wajah"),
    FACE_ENROLL("Perekaman Wajah"),
    HEARTBEAT("Heartbeat Alat");

    companion object {
        fun fromRaw(raw: String): DeviceEventType =
            entries.firstOrNull { it.name == raw } ?: ATTENDANCE
    }
}

enum class DeviceEventProcessStatus(val label: String) {
    PENDING("Menunggu"),
    PROCESSED("Terintegrasi"),
    FAILED("Gagal");

    companion object {
        fun fromRaw(raw: String): DeviceEventProcessStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class FaceDevice(
    @DocumentId val id: String = "",
    val name: String = "",
    val deviceCode: String = "",
    val protocol: String = FaceDeviceProtocol.LOCAL_WEBHOOK.name,
    val locationLabel: String = "",
    val endpointUrl: String = "",
    val authTokenHash: String = "",
    val tokenHint: String = "",
    val directionMode: String = DeviceDirectionMode.AUTO_SCHEDULE.name,
    val autoRecordAttendance: Boolean = true,
    val autoEnrollFace: Boolean = true,
    val active: Boolean = true,
    val onlineStatus: String = DeviceConnectionStatus.READY.name,
    val lastHeartbeatWib: String = "",
    val lastEventSummary: String = "",
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun protocolEnum(): FaceDeviceProtocol = FaceDeviceProtocol.fromRaw(protocol)
    fun directionModeEnum(): DeviceDirectionMode = DeviceDirectionMode.fromRaw(directionMode)
    fun statusEnum(): DeviceConnectionStatus = DeviceConnectionStatus.fromRaw(onlineStatus)
}

@Keep
@IgnoreExtraProperties
data class DeviceFaceEvent(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val eventType: String = DeviceEventType.ATTENDANCE.name,
    val studentNisn: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val className: String = "",
    val direction: String = AttendanceDirection.DATANG.name,
    val confidenceScore: Double = 0.0,
    val facePhotoBase64: String = "",
    val faceEmbedding: List<Double> = emptyList(),
    val eventTimeWib: String = "",
    val dateKey: String = "",
    val processStatus: String = DeviceEventProcessStatus.PROCESSED.name,
    val processMessage: String = "",
    val sourceProtocol: String = "",
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun eventTypeEnum(): DeviceEventType = DeviceEventType.fromRaw(eventType)
    fun directionEnum(): AttendanceDirection = AttendanceDirection.fromRaw(direction)
    fun processStatusEnum(): DeviceEventProcessStatus = DeviceEventProcessStatus.fromRaw(processStatus)
}

enum class BookLoanStatus(val label: String) {
    MENUNGGU("Menunggu Persetujuan"),
    DISETUJUI("Disetujui • Belum Diambil"),
    DIPINJAM("Sudah Diambil • Belum Dikembalikan"),
    DIKEMBALIKAN("Sudah Dikembalikan"),
    DITOLAK("Ditolak");

    companion object {
        fun fromRaw(raw: String): BookLoanStatus =
            entries.firstOrNull { it.name == raw } ?: MENUNGGU
    }
}

@Keep
@IgnoreExtraProperties
data class LibraryBook(
    @DocumentId val id: String = "",
    val bookCode: String = "",
    val title: String = "",
    val publisher: String = "",
    val stock: Long = 1L,
    val active: Boolean = true,
    val schoolId: String = "main",
    val libraryEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookLoan(
    @DocumentId val id: String = "",
    val bookId: String = "",
    val bookCode: String = "",
    val bookTitle: String = "",
    val bookPublisher: String = "",
    val studentAccountId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val studentNisn: String = "",
    val className: String = "",
    val loanDateKey: String = "",
    val loanTimeWib: String = "",
    val monthKey: String = "",
    val borrowNote: String = "",
    val status: String = BookLoanStatus.MENUNGGU.name,
    val bookTaken: Boolean = false,
    val takenDateKey: String = "",
    val takenTimeWib: String = "",
    val bookReturned: Boolean = false,
    val returnedDateKey: String = "",
    val returnedTimeWib: String = "",
    val reviewedByName: String = "",
    val reviewNote: String = "",
    val returnedConfirmedByName: String = "",
    val libraryEmails: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun statusEnum(): BookLoanStatus = BookLoanStatus.fromRaw(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RegionalPrayerPreset(
    val regionName: String,
    val subuh: String,
    val dzuhur: String,
    val ashar: String,
    val maghrib: String,
    val isya: String
)

object AppConstants {
    const val BOOTSTRAPPED_ADMIN_EMAIL = "smpnegeri3ponggok@gmail.com"
    val RELIGIONS = listOf("Islam", "Kristen", "Katolik", "Hindu", "Buddha", "Konghucu")
    val GENDERS = listOf("Laki-laki", "Perempuan")
    val DEFAULT_CLASSES = listOf("7A", "7B", "7C", "8A", "8B", "8C", "9A", "9B", "9C")
    val PRAYER_PRESETS = listOf(
        RegionalPrayerPreset("Kab. Blitar (WIB)", "04:05", "11:32", "14:54", "17:38", "18:50"),
        RegionalPrayerPreset("Kota Surabaya (WIB)", "04:01", "11:28", "14:50", "17:34", "18:46"),
        RegionalPrayerPreset("Kota Malang (WIB)", "04:02", "11:29", "14:51", "17:35", "18:47"),
        RegionalPrayerPreset("DI Yogyakarta (WIB)", "04:08", "11:37", "14:58", "17:43", "18:55"),
        RegionalPrayerPreset("Kota Bandung (WIB)", "04:19", "11:47", "15:08", "17:54", "19:05"),
        RegionalPrayerPreset("DKI Jakarta (WIB)", "04:22", "11:50", "15:11", "17:56", "19:08")
    )
}
