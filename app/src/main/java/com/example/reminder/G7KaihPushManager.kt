package com.example.reminder

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AppConstants
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object G7KaihPushManager {
    private const val TAG = "G7KaihPushManager"

    const val TOPIC_ALL_STUDENTS = "g7kaih_siswa_all"
    const val TOPIC_ISLAM = "g7kaih_islam"
    const val TOPIC_NON_ISLAM = "g7kaih_non_islam"

    fun buildTopicsForStudent(className: String, religion: String): List<String> {
        val topics = mutableListOf(TOPIC_ALL_STUDENTS)
        if (religion.equals("Islam", ignoreCase = true)) {
            topics += TOPIC_ISLAM
        } else {
            topics += TOPIC_NON_ISLAM
        }
        val cleanClass = className.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
        if (cleanClass.isNotBlank()) {
            topics += "g7kaih_kelas_$cleanClass".take(80)
        }
        return topics.distinct().take(10)
    }

    fun shouldEnableStudentNotifications(adminEnabled: Boolean, hasOsPermission: Boolean): Boolean =
        adminEnabled && hasOsPermission

    fun shouldShowHabitReminder(
        completedToday: Set<String>,
        habitKey: String,
        notificationsEnabledByStaff: Boolean = true
    ): Boolean {
        if (!notificationsEnabledByStaff) return false
        if (habitKey.isBlank()) return true
        return when (habitKey) {
            "daily_recap" -> "daily_all_done" !in completedToday
            "meals" -> !("meal_breakfast" in completedToday && "meal_lunch" in completedToday && "meal_dinner" in completedToday)
            else -> habitKey !in completedToday
        }
    }

    suspend fun syncStudentPushRegistration(
        context: Context,
        student: UserAccount,
        schoolConfig: SchoolConfig?,
        hasPermission: Boolean
    ) {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) return

        val currentUser = Firebase.auth.currentUser ?: return
        val authEmail = currentUser.email?.trim()?.lowercase().orEmpty()
        if (!currentUser.isEmailVerified || authEmail.isBlank()) return
        // Do not overwrite staff device registration when Admin previews Student role.
        if (!authEmail.equals(student.email.trim(), ignoreCase = true)) return

        val adminEnabled = schoolConfig?.g7NotificationsEnabled ?: true
        G7KaihReminderPrefs.setManagedNotificationsEnabled(appContext, adminEnabled)
        val effectivePushEnabled = shouldEnableStudentNotifications(adminEnabled, hasPermission)

        withContext(Dispatchers.IO) {
            try {
                if (effectivePushEnabled) {
                    G7KaihReminderScheduler.ensureNotificationChannel(appContext)
                }

                val messaging = FirebaseMessaging.getInstance()
                val desiredTopics = if (effectivePushEnabled) {
                    buildTopicsForStudent(student.className, student.religion)
                } else {
                    emptyList()
                }
                val previousTopics = G7KaihReminderPrefs.getSubscribedTopics(appContext)
                val staleTopics = (previousTopics + listOf(TOPIC_ALL_STUDENTS, TOPIC_ISLAM, TOPIC_NON_ISLAM))
                    .filter { it !in desiredTopics }
                    .distinct()

                staleTopics.forEach { topic ->
                    runCatching { messaging.unsubscribeFromTopic(topic).await() }
                }
                desiredTopics.forEach { topic ->
                    runCatching { messaging.subscribeToTopic(topic).await() }
                        .onFailure { Log.w(TAG, "Failed subscribing to topic $topic: ${it.message}") }
                }
                G7KaihReminderPrefs.setSubscribedTopics(appContext, desiredTopics.toSet())

                val token = runCatching { messaging.token.await() }.getOrElse { err ->
                    Log.w(TAG, "Unable to fetch FCM token: ${err.message}")
                    G7KaihReminderPrefs.getFcmToken(appContext)
                }
                if (token.length < 10) return@withContext
                G7KaihReminderPrefs.setFcmToken(appContext, token)

                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                val uid = currentUser.uid
                val docRef = db.collection("fcm_tokens").document(uid)
                val existing = docRef.get().await()

                val admins = ((schoolConfig?.adminEmails ?: emptyList()) +
                    student.adminEmails +
                    AppConstants.BOOTSTRAPPED_ADMIN_EMAIL)
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(20)
                val bks = ((schoolConfig?.bkEmails ?: emptyList()) + student.bkEmails)
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(30)

                val fields = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "userEmail" to authEmail.take(150),
                    "studentAccountId" to student.id.take(128),
                    "studentName" to student.fullName.ifBlank { authEmail }.take(100),
                    "role" to UserRole.SISWA.name,
                    "className" to student.className.trim().uppercase().take(30),
                    "religion" to student.religion.ifBlank { "Islam" }.take(30),
                    "fcmToken" to token.take(512),
                    "notificationsEnabled" to effectivePushEnabled,
                    "topics" to desiredTopics,
                    "subuhTime" to (schoolConfig?.subuhTime ?: "04:05").take(8),
                    "dzuhurTime" to (schoolConfig?.dzuhurTime ?: "11:32").take(8),
                    "asharTime" to (schoolConfig?.asharTime ?: "14:54").take(8),
                    "maghribTime" to (schoolConfig?.maghribTime ?: "17:38").take(8),
                    "isyaTime" to (schoolConfig?.isyaTime ?: "18:50").take(8),
                    "wakeWindowWib" to "${schoolConfig?.wakeUpStartTime ?: "04:00"}-${schoolConfig?.wakeUpEndTime ?: "05:30"}".take(20),
                    "breakfastWindowWib" to "${schoolConfig?.breakfastStartTime ?: "06:00"}-${schoolConfig?.breakfastEndTime ?: "10:00"}".take(20),
                    "lunchWindowWib" to "${schoolConfig?.lunchStartTime ?: "11:00"}-${schoolConfig?.lunchEndTime ?: "15:00"}".take(20),
                    "dinnerWindowWib" to "${schoolConfig?.dinnerStartTime ?: "17:00"}-${schoolConfig?.dinnerEndTime ?: "19:00"}".take(20),
                    "sleepWindowWib" to "${schoolConfig?.sleepStartTime ?: "20:00"}-${schoolConfig?.sleepEndTime ?: "22:00"}".take(20),
                    "waliKelasEmail" to student.waliKelasEmail.trim().lowercase().take(150),
                    "bkEmails" to bks,
                    "adminEmails" to admins,
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                if (!existing.exists()) {
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    docRef.set(fields).await()
                } else {
                    docRef.update(fields).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FCM registration sync skipped/failed: ${e.message}")
            }
        }
    }

    suspend fun refreshTokenIfRegistered(context: Context, token: String) {
        val appContext = context.applicationContext
        G7KaihReminderPrefs.setFcmToken(appContext, token)
        if (token.length < 10) return
        if (FirebaseApp.getApps(appContext).isEmpty()) return

        val currentUser = Firebase.auth.currentUser ?: return
        if (!currentUser.isEmailVerified) return

        withContext(Dispatchers.IO) {
            try {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                val docRef = db.collection("fcm_tokens").document(currentUser.uid)
                val snap = docRef.get().await()
                if (snap.exists()) {
                    docRef.update(
                        mapOf(
                            "fcmToken" to token.take(512),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Token refresh sync failed: ${e.message}")
            }
        }
    }

    suspend fun clearStudentPushSubscriptions(context: Context) {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) return
        withContext(Dispatchers.IO) {
            try {
                val messaging = FirebaseMessaging.getInstance()
                val topics = (G7KaihReminderPrefs.getSubscribedTopics(appContext) +
                    listOf(TOPIC_ALL_STUDENTS, TOPIC_ISLAM, TOPIC_NON_ISLAM)).distinct()
                topics.forEach { topic ->
                    runCatching { messaging.unsubscribeFromTopic(topic).await() }
                }
                G7KaihReminderPrefs.setSubscribedTopics(appContext, emptySet())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed clearing FCM subscriptions: ${e.message}")
            }
        }
    }
}
