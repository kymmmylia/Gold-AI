package com.goldai.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class MonitorState(
    val minutes: Int = 0, val token: String = "", val scheduled: Boolean = false,
    val last: String = "", val history: List<String> = emptyList(), val error: String = ""
)

/** All disk operations run on IO. Opt-in and history are device-local, excluded from backup. */
internal object GoldMonitor {
    const val JOB = 42853
    val state = MutableStateFlow(MonitorState())
    private fun storage(c: Context) = AtomicFile(File(c.noBackupFilesDir, "gold_monitor_v1.json"))
    private fun read(c: Context): JSONObject {
        val file = storage(c)
        return try { JSONObject(String(file.readFully(), Charsets.UTF_8)) } catch (_: java.io.FileNotFoundException) { JSONObject() }
    }
    @Synchronized fun activeToken(c: Context): String? {
        val data = read(c)
        return data.optString("token").takeIf { it.isNotBlank() && data.optInt("minutes") in listOf(15,30) }
    }
    private fun save(c: Context, data: JSONObject) {
        val file = storage(c)
        val out = file.startWrite()
        try {
            out.write(data.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    private fun refresh(c: Context, data: JSONObject) {
        val history = data.optJSONArray("history") ?: JSONArray()
        val interval = data.optInt("minutes")
        val job = c.getSystemService(JobScheduler::class.java)!!.getPendingJob(JOB)
        state.value = MonitorState(interval, data.optString("token"),
            job != null && interval > 0 && job.intervalMillis == interval * 60_000L,
            data.optString("last"), List(history.length()) { history.getString(it) })
    }

    @Synchronized fun configure(c: Context, minutes: Int? = null) {
        try {
            val scheduler = c.getSystemService(JobScheduler::class.java)!!
            val data = read(c)
            if (minutes != null) {
                require(minutes == 0 || minutes == 15 || minutes == 30)
                data.put("minutes", minutes).put("token", UUID.randomUUID().toString())
                data.remove("online")
                save(c, data)
            }
            val period = data.optInt("minutes")
            val current = scheduler.getPendingJob(JOB)
            if (period !in listOf(15,30)) {
                if (current != null) scheduler.cancel(JOB)
                if (minutes == 0) {
                    val nm = c.getSystemService(NotificationManager::class.java)
                    nm?.activeNotifications?.filter { entry -> AlertKind.values().any { it.name == entry.tag } }
                        ?.forEach { nm?.cancel(it.tag, it.id) }
                }
            } else {
                val nm = c.getSystemService(NotificationManager::class.java)!!
                for (kind in AlertKind.values()) {
                    nm.createNotificationChannel(NotificationChannel(kind.name, kind.title,
                        if (kind == AlertKind.NETWORK) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT))
                }
                if (current == null || current.intervalMillis != period * 60_000L) {
                    val info = JobInfo.Builder(JOB, ComponentName(c, GoldMonitorJob::class.java))
                        .setPeriodic(period * 60_000L).setRequiresBatteryNotLow(true)
                        .setPersisted(true).build()
                    scheduler.schedule(info)
                }
            }
            refresh(c, data)
        } catch (_: Exception) {
            state.value = state.value.copy(scheduled = false, error = "Monitoring unavailable. Check device storage and retry.")
        }
    }

    fun online(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    fun permitted(c: Context): Boolean = c.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

    private fun post(c: Context, alert: MonitorAlert): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) return false
        val nm = c.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.areNotificationsEnabled() || nm.getNotificationChannel(alert.kind.name)?.importance == NotificationManager.IMPORTANCE_NONE)
            return false
        val ttl = alert.expires - System.currentTimeMillis()
        if (ttl <= 0) return false
        val target = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val intent = PendingIntent.getActivity(c, JOB, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(c, alert.kind.name)
            .setSmallIcon(R.drawable.ic_monitor).setContentTitle("Gold AI • " + alert.kind.title)
            .setContentText(alert.text).setStyle(Notification.BigTextStyle().bigText(alert.text))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(intent)
            .setTimeoutAfter(ttl).build()
        val id = if (alert.kind == AlertKind.NEWS) alert.key.hashCode() else alert.kind.ordinal
        nm.notify(alert.kind.name, id, notification)
        return true
    }

    @Synchronized fun record(c: Context, token: String, online: Boolean, alerts: List<MonitorAlert>, result: String?) {
        val data = read(c)
        if (token.isBlank() || token != data.optString("token") || data.optInt("minutes") !in listOf(15,30)) return
        val now = System.currentTimeMillis()
        val before = if (data.has("online")) data.getBoolean("online") else null
        val connection = MonitorPolicy.connection(before, online, now)
        val seen = data.optJSONObject("seen") ?: JSONObject()
        seen.keys().asSequence().toList().filter { seen.optLong(it) <= now }.forEach { seen.remove(it) }
        val fresh = MonitorPolicy.pending(listOfNotNull(connection) + if (online) alerts else emptyList(),
            seen.keys().asSequence().toSet(), now)
        if (!online && before != online) c.getSystemService(NotificationManager::class.java)
            ?.cancel(AlertKind.SIGNAL.name, AlertKind.SIGNAL.ordinal)
        if (result == null && before == online && fresh.isEmpty()) return
        data.put("online", online)
        if (result != null) data.put("last", MonitorPolicy.time(now) + " • " + result)
        val previous = data.optJSONArray("history") ?: JSONArray()
        val history = List(previous.length()) { previous.getString(it) }.toMutableList()
        for (item in fresh) {
            seen.put(item.key, item.expires)
            history.add(0, MonitorPolicy.time(now) + " • " + item.text)
        }
        data.put("seen", seen).put("history", JSONArray(history.take(MonitorPolicy.HISTORY_LIMIT)))
        // Reserve keys durably before posting, including across process restarts.
        save(c, data)
        refresh(c, data)
        for (item in fresh) runCatching { post(c, item) }
    }
}
