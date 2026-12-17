package tesler.will.hottubmanager.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tesler.will.hottubmanager.domain.ls450dx.Ls450dxSpecs
import tesler.will.hottubmanager.domain.model.IntervalUnit
import tesler.will.hottubmanager.domain.model.OverdueFrequency
import tesler.will.hottubmanager.domain.model.TaskInterval
import tesler.will.hottubmanager.domain.model.TaskType
import java.time.LocalDate
import java.time.LocalTime

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hot_tub_prefs")

@Serializable
data class ActiveTimerState(
    val timerId: String,
    val title: String,
    val instructions: String,
    val completionTitle: String,
    val completionBody: String,
    val endEpochMillis: Long,
    val totalDurationMillis: Long
)

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val reminderTime: LocalTime = LocalTime.of(9, 0),
    val overdueFrequency: OverdueFrequency = OverdueFrequency.DAILY,
    val activeTimer: ActiveTimerState? = null,
    val taskIntervals: Map<TaskType, TaskInterval> = emptyMap()
) {
    fun effectiveIntervalFor(taskType: TaskType): TaskInterval {
        return taskIntervals[taskType] ?: Ls450dxSpecs.specFor(taskType).let {
            TaskInterval(it.intervalAmount, it.intervalUnit)
        }
    }
}

interface MaintenancePreferences {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun getPreferences(): UserPreferences
    suspend fun setTaskInterval(taskType: TaskType, amount: Int, unit: IntervalUnit)
    suspend fun resetTaskInterval(taskType: TaskType)
    suspend fun resetAllTaskIntervals()
    suspend fun clearLastNotifiedDate(taskType: TaskType)
}

class UserPreferencesStore(private val context: Context) : MaintenancePreferences {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val OVERDUE_FREQUENCY = stringPreferencesKey("overdue_frequency")
        val ACTIVE_TIMER_JSON = stringPreferencesKey("active_timer_json")
        fun lastNotifiedEpochDayKey(taskType: TaskType) =
            longPreferencesKey("last_notified_day_${taskType.name}")
        fun taskIntervalAmountKey(taskType: TaskType) =
            intPreferencesKey("task_interval_amount_${taskType.name}")
        fun taskIntervalUnitKey(taskType: TaskType) =
            stringPreferencesKey("task_interval_unit_${taskType.name}")
    }

    override val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val hour = prefs[Keys.REMINDER_HOUR] ?: 9
        val minute = prefs[Keys.REMINDER_MINUTE] ?: 0
        val freqName = prefs[Keys.OVERDUE_FREQUENCY]
        val overdueFreq = freqName?.let {
            runCatching { OverdueFrequency.valueOf(it) }.getOrNull()
        } ?: OverdueFrequency.DAILY
        val timerJson = prefs[Keys.ACTIVE_TIMER_JSON]
        val activeTimer = timerJson?.let {
            runCatching { json.decodeFromString<ActiveTimerState>(it) }.getOrNull()
        }
        val taskIntervals = buildMap {
            for (taskType in TaskType.entries) {
                val amount = prefs[Keys.taskIntervalAmountKey(taskType)]
                val unitName = prefs[Keys.taskIntervalUnitKey(taskType)]
                val unit = unitName?.let {
                    runCatching { IntervalUnit.valueOf(it) }.getOrNull()
                }
                if (amount != null && amount >= 1 && unit != null) {
                    put(taskType, TaskInterval(amount, unit))
                }
            }
        }

        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            reminderTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
            overdueFrequency = overdueFreq,
            activeTimer = activeTimer,
            taskIntervals = taskIntervals
        )
    }

    override suspend fun getPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setReminderTime(time: LocalTime) {
        context.dataStore.edit {
            it[Keys.REMINDER_HOUR] = time.hour
            it[Keys.REMINDER_MINUTE] = time.minute
        }
    }

    suspend fun setOverdueFrequency(frequency: OverdueFrequency) {
        context.dataStore.edit { it[Keys.OVERDUE_FREQUENCY] = frequency.name }
    }

    override suspend fun setTaskInterval(taskType: TaskType, amount: Int, unit: IntervalUnit) {
        val clamped = amount.coerceIn(1, 365)
        val defaultSpec = Ls450dxSpecs.specFor(taskType)
        context.dataStore.edit { prefs ->
            if (clamped == defaultSpec.intervalAmount && unit == defaultSpec.intervalUnit) {
                prefs.remove(Keys.taskIntervalAmountKey(taskType))
                prefs.remove(Keys.taskIntervalUnitKey(taskType))
            } else {
                prefs[Keys.taskIntervalAmountKey(taskType)] = clamped
                prefs[Keys.taskIntervalUnitKey(taskType)] = unit.name
            }
        }
    }

    override suspend fun resetTaskInterval(taskType: TaskType) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.taskIntervalAmountKey(taskType))
            prefs.remove(Keys.taskIntervalUnitKey(taskType))
        }
    }

    override suspend fun resetAllTaskIntervals() {
        context.dataStore.edit { prefs ->
            for (taskType in TaskType.entries) {
                prefs.remove(Keys.taskIntervalAmountKey(taskType))
                prefs.remove(Keys.taskIntervalUnitKey(taskType))
            }
        }
    }

    suspend fun setActiveTimer(timer: ActiveTimerState?) {
        context.dataStore.edit { prefs ->
            if (timer == null) {
                prefs.remove(Keys.ACTIVE_TIMER_JSON)
            } else {
                prefs[Keys.ACTIVE_TIMER_JSON] = json.encodeToString(timer)
            }
        }
    }

    suspend fun getLastNotifiedDate(taskType: TaskType): LocalDate? {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.lastNotifiedEpochDayKey(taskType)]?.let(LocalDate::ofEpochDay)
    }

    suspend fun setLastNotifiedDate(taskType: TaskType, date: LocalDate) {
        context.dataStore.edit {
            it[Keys.lastNotifiedEpochDayKey(taskType)] = date.toEpochDay()
        }
    }

    override suspend fun clearLastNotifiedDate(taskType: TaskType) {
        context.dataStore.edit {
            it.remove(Keys.lastNotifiedEpochDayKey(taskType))
        }
    }
}
