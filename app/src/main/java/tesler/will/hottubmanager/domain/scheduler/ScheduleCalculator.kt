package tesler.will.hottubmanager.domain.scheduler

import tesler.will.hottubmanager.domain.model.IntervalUnit
import tesler.will.hottubmanager.domain.model.OverdueFrequency
import tesler.will.hottubmanager.domain.model.UrgencyLevel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class ScheduleCalculator(
    private val clock: Clock = Clock.systemDefaultZone()
) {
    fun today(): LocalDate = LocalDate.now(clock)

    fun nowInstant(): Instant = Instant.now(clock)

    fun computeNextDueDate(
        completedDate: LocalDate,
        intervalAmount: Int,
        intervalUnit: IntervalUnit
    ): LocalDate = when (intervalUnit) {
        IntervalUnit.DAYS -> completedDate.plusDays(intervalAmount.toLong())
        IntervalUnit.WEEKS -> completedDate.plusWeeks(intervalAmount.toLong())
        IntervalUnit.MONTHS -> completedDate.plusMonths(intervalAmount.toLong())
    }

    fun effectiveDueDate(
        nextDueDate: LocalDate,
        snoozedUntilDate: LocalDate?
    ): LocalDate {
        return if (snoozedUntilDate != null && snoozedUntilDate.isAfter(nextDueDate)) {
            snoozedUntilDate
        } else {
            nextDueDate
        }
    }

    fun daysUntilDue(effectiveDueDate: LocalDate, today: LocalDate = today()): Long {
        return ChronoUnit.DAYS.between(today, effectiveDueDate)
    }

    fun computeUrgency(
        daysUntilDue: Long
    ): UrgencyLevel = when {
        daysUntilDue < 0 -> UrgencyLevel.OVERDUE
        daysUntilDue == 0L -> UrgencyLevel.DUE_TODAY
        daysUntilDue == 1L -> UrgencyLevel.DUE_SOON
        else -> UrgencyLevel.UPCOMING
    }

    fun compute24HourFilterCleanTime(step6CompletedAt: Instant): Instant {
        return step6CompletedAt.plus(Duration.ofHours(24))
    }

    /**
     * Determines the next Instant when an alarm should fire for a task,
     * firing on the due date at [reminderTime] and repeating according to [overdueFrequency] if overdue.
     */
    fun computeNextReminderTrigger(
        effectiveDueDate: LocalDate,
        reminderTime: LocalTime,
        overdueFrequency: OverdueFrequency,
        lastOverdueNotifiedDate: LocalDate?
    ): Instant? {
        val nowZdt = ZonedDateTime.now(clock)
        val zone = nowZdt.zone
        val today = nowZdt.toLocalDate()

        val dueDateTrigger = ZonedDateTime.of(effectiveDueDate, reminderTime, zone)
        if (dueDateTrigger.isAfter(nowZdt) && lastOverdueNotifiedDate != effectiveDueDate) {
            return dueDateTrigger.toInstant()
        }

        // We are on or past effectiveDueDate and today's trigger window may have passed, or task is overdue.
        val intervalDays = overdueFrequency.intervalDays ?: return null

        val nextOverdueDate = when {
            today.isBefore(effectiveDueDate) -> effectiveDueDate
            lastOverdueNotifiedDate == null -> {
                val todayTrigger = ZonedDateTime.of(today, reminderTime, zone)
                if (todayTrigger.isAfter(nowZdt)) today else today.plusDays(intervalDays.toLong())
            }
            else -> {
                val candidate = lastOverdueNotifiedDate.plusDays(intervalDays.toLong())
                val candidateZdt = ZonedDateTime.of(candidate, reminderTime, zone)
                if (candidateZdt.isAfter(nowZdt)) candidate else today.plusDays(intervalDays.toLong())
            }
        }

        return ZonedDateTime.of(nextOverdueDate, reminderTime, zone).toInstant()
    }

    /**
     * Checks whether a task currently warrants a reconciliation notification (e.g. missed alarm).
     */
    fun shouldNotifyDuringReconcile(
        effectiveDueDate: LocalDate,
        reminderTime: LocalTime,
        overdueFrequency: OverdueFrequency,
        lastNotifiedDate: LocalDate?
    ): Boolean {
        val nowZdt = ZonedDateTime.now(clock)
        val today = nowZdt.toLocalDate()
        val todayTrigger = ZonedDateTime.of(today, reminderTime, nowZdt.zone)

        if (nowZdt.isBefore(todayTrigger)) return false
        if (lastNotifiedDate == today) return false

        val daysLeft = daysUntilDue(effectiveDueDate, today)
        if (daysLeft < 0) {
            val interval = overdueFrequency.intervalDays ?: return false
            if (lastNotifiedDate == null) return true
            val daysSinceLastNotif = ChronoUnit.DAYS.between(lastNotifiedDate, today)
            return daysSinceLastNotif >= interval
        }
        return daysLeft == 0L
    }
}
