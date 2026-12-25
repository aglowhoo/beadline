package com.aglowhoo.beadline.data

import com.aglowhoo.beadline.core.AmountUnit
import com.aglowhoo.beadline.core.Day
import com.aglowhoo.beadline.core.FocusSession
import com.aglowhoo.beadline.core.FocusStatus
import com.aglowhoo.beadline.core.Freq
import com.aglowhoo.beadline.core.Habit
import com.aglowhoo.beadline.core.Kind
import com.aglowhoo.beadline.core.Pause
import com.aglowhoo.beadline.core.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private val day = LocalDate.of(2026, 12, 25)

    private val data = AppData(
        habits = listOf(
            Habit(
                "a", "水を飲む", 0, step = 1, goalDays = 30, goalReachedOn = day, sortOrder = 1, createdOn = day,
                rules = listOf(Rule(day, Kind.AMOUNT, 8, AmountUnit.CUP, Freq.WEEKDAYS)),
                records = mapOf(day to Day(5, memo = "メモ \"引用\"\n改行"), day.minusDays(1) to Day(rest = true)),
                pauses = listOf(Pause(day.minusDays(10), day.minusDays(5))),
                reminders = listOf(450, 1260),
            ),
        ),
        sessions = listOf(FocusSession("s", "a", 25, 5, 4, day, FocusStatus.STOPPED, doneSets = 2, resultSeen = true)),
        settings = Settings(0, 50, 10, 2),
    )

    @Test fun roundTrip() = assertEquals(data, Backup.read(Backup.write(data)))

    @Test fun brokenFilesAreRejected() {
        val good = Backup.write(data)
        for (bad in listOf("", "{}", good.dropLast(5), good.replace("\"color\":0", "\"color\":9"), good.replace("beadline-backup", "other"))) {
            assertThrows(BackupException::class.java) { Backup.read(bad) }
        }
    }

    @Test fun newerVersionIsToldApart() {
        val newer = Backup.write(data).replace("\"formatVersion\":1", "\"formatVersion\":2")
        assertTrue(assertThrows(BackupException::class.java) { Backup.read(newer) }.newer)
    }
}
