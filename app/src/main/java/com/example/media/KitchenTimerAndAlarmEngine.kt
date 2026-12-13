package com.example.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

data class ParallelTimerItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val totalDurationMs: Long,
    val remainingMs: Long = totalDurationMs,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val endElapsedRealtimeMs: Long = 0L,
    val colorHex: Long = 0xFF38BDF8L
)

data class KitchenAlarmItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val hour: Int, // 0..23
    val minute: Int, // 0..59
    val enabled: Boolean = true,
    val repeatDays: Set<Int> = emptySet(), // Calendar.MONDAY..SUNDAY (1..7 -> Mo=0..So=6)
    val lastTriggeredDayKey: String = ""
)

data class ActiveAlertSignal(
    val sourceId: String,
    val title: String,
    val subtitle: String,
    val isAlarm: Boolean
)

data class KitchenTimerAlarmState(
    val timers: List<ParallelTimerItem> = emptyList(),
    val alarms: List<KitchenAlarmItem> = emptyList(),
    val activeAlert: ActiveAlertSignal? = null
) {
    val runningTimerCount: Int
        get() = timers.count { it.isRunning && !it.isFinished }

    val nextFinishingTimer: ParallelTimerItem?
        get() = timers.filter { it.isRunning && !it.isFinished }.minByOrNull { it.remainingMs }
}

/**
 * Lightweight Parallel Multi-Timer & Integrated Alarm Clock Engine:
 * - Runs arbitrarily many independent timers simultaneously using drift-free `elapsedRealtime()`.
 * - Runs an integrated clock alarm checker (with weekday repeats, snooze, sound & vibration).
 * - Uses ZERO restricted exact-alarm permissions (100% Google Play Policy compliant) and stops
 *   its coroutine ticker automatically when no timers/alarms are active to save RAM & battery!
 */
class KitchenTimerAndAlarmEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val storageDir: File
) {
    private val _state = MutableStateFlow(KitchenTimerAlarmState())
    val state: StateFlow<KitchenTimerAlarmState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var activeRingtone: Ringtone? = null
    private val alarmsFile: File get() = File(storageDir, "_wecker_alarms.json")

    companion object {
        private const val ALERT_CHANNEL_ID = "swipedeck_timer_alarm_channel"
        private const val ALERT_NOTIF_ID = 9402

        fun formatDurationMs(ms: Long): String {
            val totalSec = ((ms + 999L) / 1000L).coerceAtLeast(0L)
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }

        fun formatClockTime(hour: Int, minute: Int): String =
            "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    init {
        loadAlarmsFromDisk()
        ensureTickerRunningIfNeeded()
    }

    // =========================================================================
    // PARALLEL TIMERS
    // =========================================================================

    fun addAndStartTimer(
        label: String,
        durationSeconds: Long,
        colorHex: Long = 0xFF38BDF8L,
        autoStart: Boolean = true
    ) {
        val durMs = (durationSeconds.coerceIn(5L, 86_400L)) * 1000L
        val now = SystemClock.elapsedRealtime()
        val item = ParallelTimerItem(
            label = label.trim().ifBlank { "Timer" },
            totalDurationMs = durMs,
            remainingMs = durMs,
            isRunning = autoStart,
            isFinished = false,
            endElapsedRealtimeMs = if (autoStart) now + durMs else 0L,
            colorHex = colorHex
        )
        _state.update { it.copy(timers = it.timers + item) }
        ensureTickerRunningIfNeeded()
    }

    fun toggleTimerRunning(timerId: String) {
        val now = SystemClock.elapsedRealtime()
        _state.update { st ->
            st.copy(
                timers = st.timers.map { t ->
                    if (t.id != timerId) t
                    else if (t.isFinished) {
                        t.copy(
                            remainingMs = t.totalDurationMs,
                            isRunning = true,
                            isFinished = false,
                            endElapsedRealtimeMs = now + t.totalDurationMs
                        )
                    } else if (t.isRunning) {
                        val rem = (t.endElapsedRealtimeMs - now).coerceAtLeast(0L)
                        t.copy(remainingMs = rem, isRunning = false)
                    } else {
                        t.copy(isRunning = true, endElapsedRealtimeMs = now + t.remainingMs)
                    }
                }
            )
        }
        ensureTickerRunningIfNeeded()
    }

    fun extendTimer(timerId: String, extraSeconds: Long) {
        val addMs = extraSeconds * 1000L
        val now = SystemClock.elapsedRealtime()
        _state.update { st ->
            st.copy(
                timers = st.timers.map { t ->
                    if (t.id != timerId) t
                    else {
                        val baseRem = if (t.isRunning) (t.endElapsedRealtimeMs - now).coerceAtLeast(0L) else t.remainingMs
                        val nextRem = (baseRem + addMs).coerceAtLeast(1000L)
                        val nextTotal = maxOf(t.totalDurationMs, nextRem)
                        t.copy(
                            totalDurationMs = nextTotal,
                            remainingMs = nextRem,
                            isFinished = false,
                            endElapsedRealtimeMs = if (t.isRunning) now + nextRem else t.endElapsedRealtimeMs
                        )
                    }
                }
            )
        }
        if (_state.value.activeAlert?.sourceId == timerId) {
            stopActiveAlert()
        }
        ensureTickerRunningIfNeeded()
    }

    fun resetTimer(timerId: String) {
        _state.update { st ->
            st.copy(
                timers = st.timers.map { t ->
                    if (t.id != timerId) t
                    else t.copy(remainingMs = t.totalDurationMs, isRunning = false, isFinished = false, endElapsedRealtimeMs = 0L)
                }
            )
        }
        if (_state.value.activeAlert?.sourceId == timerId) stopActiveAlert()
        ensureTickerRunningIfNeeded()
    }

    fun removeTimer(timerId: String) {
        _state.update { st -> st.copy(timers = st.timers.filterNot { it.id == timerId }) }
        if (_state.value.activeAlert?.sourceId == timerId) stopActiveAlert()
        ensureTickerRunningIfNeeded()
    }

    // =========================================================================
    // INTEGRATED ALARM CLOCK (WECKER)
    // =========================================================================

    fun addAlarm(label: String, hour: Int, minute: Int, repeatDays: Set<Int>) {
        val alarm = KitchenAlarmItem(
            label = label.trim().ifBlank { "Wecker" },
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            enabled = true,
            repeatDays = repeatDays
        )
        _state.update { st ->
            st.copy(alarms = (st.alarms + alarm).sortedWith(compareBy({ it.hour }, { it.minute })))
        }
        saveAlarmsToDisk()
        ensureTickerRunningIfNeeded()
    }

    fun toggleAlarmEnabled(alarmId: String) {
        _state.update { st ->
            st.copy(
                alarms = st.alarms.map { a ->
                    if (a.id == alarmId) a.copy(enabled = !a.enabled, lastTriggeredDayKey = "") else a
                }
            )
        }
        saveAlarmsToDisk()
        ensureTickerRunningIfNeeded()
    }

    fun removeAlarm(alarmId: String) {
        _state.update { st -> st.copy(alarms = st.alarms.filterNot { it.id == alarmId }) }
        if (_state.value.activeAlert?.sourceId == alarmId) stopActiveAlert()
        saveAlarmsToDisk()
        ensureTickerRunningIfNeeded()
    }

    fun snoozeActiveAlert(minutes: Int = 5) {
        val alert = _state.value.activeAlert ?: return
        stopActiveAlert()
        if (alert.isAlarm) {
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, minutes) }
            addAlarm(
                label = "${alert.title} (Schlummern)",
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                repeatDays = emptySet()
            )
        } else {
            addAndStartTimer(
                label = "${alert.title} (+$minutes Min.)",
                durationSeconds = minutes * 60L,
                colorHex = 0xFFF59E0BL,
                autoStart = true
            )
        }
    }

    fun stopActiveAlert() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        _state.update { it.copy(activeAlert = null) }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(ALERT_NOTIF_ID)
        }
    }

    // =========================================================================
    // TICKER & ALERT DISPATCH (Auto-pauses when idle to save RAM & CPU!)
    // =========================================================================

    private fun ensureTickerRunningIfNeeded() {
        val st = _state.value
        val needsTick = st.timers.any { it.isRunning && !it.isFinished } || st.alarms.any { it.enabled }
        if (!needsTick) {
            tickerJob?.cancel()
            tickerJob = null
            return
        }
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                tickTimersAndAlarms()
                val cur = _state.value
                val hasRunningTimer = cur.timers.any { it.isRunning && !it.isFinished }
                val hasEnabledAlarm = cur.alarms.any { it.enabled }
                if (!hasRunningTimer && !hasEnabledAlarm) {
                    tickerJob = null
                    break
                }
                delay(if (hasRunningTimer) 500L else 5000L)
            }
        }
    }

    private fun tickTimersAndAlarms() {
        val nowElapsed = SystemClock.elapsedRealtime()
        var newlyFinishedTimer: ParallelTimerItem? = null

        _state.update { st ->
            var changed = false
            val updatedTimers = st.timers.map { t ->
                if (t.isRunning && !t.isFinished) {
                    val rem = (t.endElapsedRealtimeMs - nowElapsed).coerceAtLeast(0L)
                    changed = true
                    if (rem == 0L) {
                        val done = t.copy(remainingMs = 0L, isRunning = false, isFinished = true)
                        newlyFinishedTimer = done
                        done
                    } else {
                        t.copy(remainingMs = rem)
                    }
                } else t
            }
            if (changed) st.copy(timers = updatedTimers) else st
        }

        newlyFinishedTimer?.let { finished ->
            triggerAlert(
                ActiveAlertSignal(
                    sourceId = finished.id,
                    title = finished.label,
                    subtitle = "Timer abgelaufen (${formatDurationMs(finished.totalDurationMs)})",
                    isAlarm = false
                )
            )
        }

        // Check integrated alarms against current clock time
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-$hour-$minute"
        // Convert Calendar.DAY_OF_WEEK (Sun=1, Mon=2..Sat=7) -> Mo=0..So=6
        val mondayBasedDay = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

        var triggeredAlarm: KitchenAlarmItem? = null
        _state.update { st ->
            var alarmChanged = false
            val updatedAlarms = st.alarms.map { a ->
                val matchesDay = a.repeatDays.isEmpty() || mondayBasedDay in a.repeatDays
                if (a.enabled && matchesDay && a.hour == hour && a.minute == minute && a.lastTriggeredDayKey != dayKey) {
                    alarmChanged = true
                    triggeredAlarm = a
                    a.copy(
                        enabled = a.repeatDays.isNotEmpty(),
                        lastTriggeredDayKey = dayKey
                    )
                } else a
            }
            if (alarmChanged) st.copy(alarms = updatedAlarms) else st
        }
        triggeredAlarm?.let { alarm ->
            saveAlarmsToDisk()
            triggerAlert(
                ActiveAlertSignal(
                    sourceId = alarm.id,
                    title = alarm.label,
                    subtitle = "Wecker · ${formatClockTime(alarm.hour, alarm.minute)} Uhr",
                    isAlarm = true
                )
            )
        }
    }

    private fun triggerAlert(signal: ActiveAlertSignal) {
        _state.update { it.copy(activeAlert = signal) }
        playAlarmSoundAndVibrate()
        postLocalNotification(signal)
    }

    private fun playAlarmSoundAndVibrate() {
        runCatching {
            activeRingtone?.stop()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
            }
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
            activeRingtone = ringtone
        }
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 500), -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 400, 200, 400), -1)
            }
        }
    }

    private fun postLocalNotification(signal: ActiveAlertSignal) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "SwipeDeck Timer & Wecker",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Benachrichtigungen für parallele Koch-Timer und Wecker"
                }
                nm.createNotificationChannel(ch)
            }
            val notif = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(signal.title)
                .setContentText(signal.subtitle)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(ALERT_NOTIF_ID, notif)
        }
    }

    private fun saveAlarmsToDisk() {
        runCatching {
            storageDir.mkdirs()
            val arr = JSONArray()
            _state.value.alarms.forEach { a ->
                arr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("label", a.label)
                        put("hour", a.hour)
                        put("minute", a.minute)
                        put("enabled", a.enabled)
                        put("repeatDays", JSONArray().apply { a.repeatDays.forEach { put(it) } })
                    }
                )
            }
            alarmsFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    private fun loadAlarmsFromDisk() {
        if (!alarmsFile.isFile) return
        runCatching {
            val arr = JSONArray(alarmsFile.readText(Charsets.UTF_8))
            val list = mutableListOf<KitchenAlarmItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val daysArr = o.optJSONArray("repeatDays") ?: JSONArray()
                val days = (0 until daysArr.length()).map { daysArr.optInt(it) }.toSet()
                list.add(
                    KitchenAlarmItem(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        label = o.optString("label", "Wecker"),
                        hour = o.optInt("hour", 8).coerceIn(0, 23),
                        minute = o.optInt("minute", 0).coerceIn(0, 59),
                        enabled = o.optBoolean("enabled", false),
                        repeatDays = days
                    )
                )
            }
            _state.update { it.copy(alarms = list) }
        }
    }

    fun release() {
        stopActiveAlert()
        tickerJob?.cancel()
        tickerJob = null
    }
}
