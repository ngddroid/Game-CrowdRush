package com.ngstudio.crowdrush.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ngstudio.crowdrush.app.CrowdRushApp
import com.ngstudio.crowdrush.data.Profile
import java.util.Calendar

/**
 * Local reminder notifications. Scheduled when the app goes to the background and cancelled when it comes back,
 * so a reminder only fires for players who have actually been away. Uses inexact alarms (no exact-alarm permission);
 * the schedule is kept in prefs so [BootReceiver] can restore it after a reboot.
 */
object Reminders {
    private const val PREFS = "reminders"
    private const val HOUR = 60L * 60L * 1000L

    /** A reminder slot. Ids double as notification ids. */
    enum class Slot(val id: Int, val kind: String) { DAILY(101, "daily"), COMEBACK(102, "comeback"), TEST(199, "test") }

    /** Called when the app leaves the foreground. */
    fun scheduleAll(ctx: Context, p: Profile, now: Long = System.currentTimeMillis()) {
        cancelAll(ctx)
        if (!p.settings.notifications || !p.onboarded) return
        schedule(ctx, Slot.DAILY, friendlyTime(now + 24 * HOUR), "Your daily gift is ready! 🎁", "Claim today's reward and spin the wheel for free.")
        schedule(ctx, Slot.COMEBACK, friendlyTime(now + 72 * HOUR), "Your squad is waiting!", "Level ${p.maxUnlocked} is ready. Multiply your army and smash the citadel!")
    }

    /** Debug helper: a reminder in [seconds] so the pipeline can be checked on a device. */
    fun scheduleTest(ctx: Context, seconds: Int) =
        schedule(ctx, Slot.TEST, System.currentTimeMillis() + seconds * 1000L, "Test reminder", "Local notifications are working.")

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        for (s in Slot.entries) {
            if (s == Slot.TEST) continue
            am.cancel(pending(ctx, s, null, null))
            prefs.remove("t_${s.id}")
        }
        prefs.apply()
    }

    /** Re-arms the stored schedule (after a reboot). */
    fun restore(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        for (s in Slot.entries) {
            val t = prefs.getLong("t_${s.id}", 0L)
            if (t <= now) continue
            arm(ctx, s, t, prefs.getString("title_${s.id}", null) ?: continue, prefs.getString("body_${s.id}", null) ?: continue)
        }
    }

    private fun schedule(ctx: Context, s: Slot, at: Long, title: String, body: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("t_${s.id}", at).putString("title_${s.id}", title).putString("body_${s.id}", body).apply()
        arm(ctx, s, at, title, body)
    }

    private fun arm(ctx: Context, s: Slot, at: Long, title: String, body: String) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, s, title, body))
    }

    private fun pending(ctx: Context, s: Slot, title: String?, body: String?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction("com.ngstudio.crowdrush.REMINDER_${s.id}")
            .putExtra("slot", s.name)
        if (title != null) i.putExtra("title", title)
        if (body != null) i.putExtra("body", body)
        return PendingIntent.getBroadcast(ctx, s.id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Keeps reminders out of the night: anything before 10:00 moves to 10:00, anything after 21:00 to 10:00 next day. */
    fun friendlyTime(at: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val h = c.get(Calendar.HOUR_OF_DAY)
        if (h in 10..20) return at
        if (h >= 21) c.add(Calendar.DAY_OF_YEAR, 1)
        c.set(Calendar.HOUR_OF_DAY, 10); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}

/** Posts a reminder when its alarm fires (unless the player turned notifications off meanwhile). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val slot = runCatching { Reminders.Slot.valueOf(intent.getStringExtra("slot") ?: return) }.getOrNull() ?: return
        val app = ctx.applicationContext as? CrowdRushApp
        if (app != null && !app.services.profile.value.settings.notifications) return
        Notifier.show(ctx, slot.id, Notifier.CH_REMINDERS, intent.getStringExtra("title") ?: return, intent.getStringExtra("body") ?: return, slot.kind)
    }
}

/** Alarms are cleared on reboot: put the pending reminders back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Reminders.restore(ctx)
    }
}
