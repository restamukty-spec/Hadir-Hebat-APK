package com.example

import com.example.data.model.G7KaihLog
import com.example.data.model.SchoolConfig
import com.example.data.model.UserAccount
import com.example.data.model.UserRole
import com.example.util.G7KaihMessageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class G7KaihMessageHelperTest {

    private fun makeStudent(
        id: String,
        name: String,
        email: String,
        className: String,
        active: Boolean = true
    ) = UserAccount(
        id = id,
        fullName = name,
        username = email.substringBefore("@"),
        email = email,
        role = UserRole.SISWA.name,
        className = className,
        religion = "Islam",
        active = active
    )

    @Test
    fun `computeIncompleteStudents detects missing, partial, excludes completed and inactive`() {
        val dateKey = "2026-11-30"
        val students = listOf(
            makeStudent("s1", "Budi Santoso", "budi@school.id", "7A"),
            makeStudent("s2", "Siti Rahma", "siti@school.id", "7A"),
            makeStudent("s3", "Andi Lengkap", "andi@school.id", "7A"),
            makeStudent("s4", "Dewi Kelas Lain", "dewi@school.id", "7B"),
            makeStudent("s5", "Nonaktif Siswa", "nonaktif@school.id", "7A", active = false),
            UserAccount(
                id = "w1",
                fullName = "Ibu Wali",
                email = "wali@school.id",
                role = UserRole.WALI_KELAS.name,
                className = "7A",
                active = true
            )
        )

        val logs = listOf(
            // Siti baru mengisi 3 kebiasaan
            G7KaihLog(
                id = "s2_$dateKey",
                studentAccountId = "s2",
                studentName = "Siti Rahma",
                studentEmail = "siti@school.id",
                className = "7A",
                religion = "Islam",
                dateKey = dateKey,
                wakeUpDone = true,
                worshipDone = true,
                exerciseDone = true,
                completedCount = 3
            ),
            // Andi sudah lengkap semua 7 kebiasaan & waktu shalat
            G7KaihLog(
                id = "s3_$dateKey",
                studentAccountId = "s3",
                studentName = "Andi Lengkap",
                studentEmail = "andi@school.id",
                className = "7A",
                religion = "Islam",
                dateKey = dateKey,
                wakeUpDone = true,
                worshipDone = true,
                worshipSubuhTime = "04:15",
                worshipDzuhurTime = "11:40",
                worshipAsharTime = "15:00",
                worshipMaghribTime = "17:45",
                worshipIsyaTime = "19:00",
                exerciseDone = true,
                mealBreakfastDone = true,
                mealLunchDone = true,
                mealDinnerDone = true,
                studyDone = true,
                communityDone = true,
                sleepDone = true,
                completedCount = 7
            )
        )

        val result = G7KaihMessageHelper.computeIncompleteStudents(
            students = students,
            logs = logs,
            config = SchoolConfig(),
            dateKey = dateKey,
            nowWib = "12:00",
            classFilter = "7A"
        )

        // Hanya Budi (0/7) dan Siti (3/7) di kelas 7A yang belum lengkap
        assertEquals(2, result.size)
        assertEquals("budi@school.id", result[0].student.email)
        assertTrue(result[0].hasNotLoggedAny)
        assertEquals(7, result[0].missingHabitNames.size)
        assertTrue(result[0].overdueHabitNames.isNotEmpty())

        assertEquals("siti@school.id", result[1].student.email)
        assertFalse(result[1].hasNotLoggedAny)
        assertEquals(3, result[1].completedCount)
        assertEquals(listOf("Makan Sehat", "Gemar Belajar", "Bermasyarakat", "Tidur Cepat"), result[1].missingHabitNames)
    }

    @Test
    fun `default reminder messages distinguish zero-logged vs partial progress`() {
        val dateKey = "2026-11-30"
        val stuZero = makeStudent("s1", "Budi", "budi@school.id", "7A")
        val stuPartial = makeStudent("s2", "Siti", "siti@school.id", "7A")
        val logs = listOf(
            G7KaihLog(
                id = "s2_$dateKey",
                studentAccountId = "s2",
                studentName = "Siti",
                studentEmail = "siti@school.id",
                className = "7A",
                dateKey = dateKey,
                wakeUpDone = true,
                worshipDone = true,
                completedCount = 2
            )
        )

        val summaries = G7KaihMessageHelper.computeIncompleteStudents(
            students = listOf(stuZero, stuPartial),
            logs = logs,
            config = null,
            dateKey = dateKey,
            nowWib = "09:00"
        )

        val zeroBody = G7KaihMessageHelper.buildDefaultReminderBody(summaries.first { it.student.id == "s1" })
        val partialBody = G7KaihMessageHelper.buildDefaultReminderBody(summaries.first { it.student.id == "s2" })

        assertTrue(zeroBody.contains("belum mengisi kegiatan G7KAIH hari ini"))
        assertTrue(partialBody.contains("baru 2/7"))
        assertEquals("Pengingat Harian G7KAIH", G7KaihMessageHelper.buildDefaultReminderTitle(isBroadcast = true))
        assertTrue(G7KaihMessageHelper.buildDefaultBroadcastBody().contains("G7KAIH"))
    }
}
