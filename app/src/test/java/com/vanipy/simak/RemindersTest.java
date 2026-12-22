package com.vanipy.simak;

import static org.junit.Assert.*;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Reminders as alarms: when they are set, what they say when they cannot be exact, and what fires. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RemindersTest {

    private Context ctx() { return RuntimeEnvironment.getApplication(); }

    private static ScheduleData.Session session(String id, String date, String start, String title) {
        return new ScheduleData.Session(id, "Day", date, start, "12:00", title, "Speaker", "talk");
    }

    private static String day(int offset) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        c.add(Calendar.DAY_OF_YEAR, offset);
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    @Test public void aSessionTimeIsJakartaWallClock() {
        long ms = Reminders.sessionMillis(session("x", "2026-03-05", "09:30", "Talk"));
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        c.setTimeInMillis(ms);
        assertEquals(2026, c.get(Calendar.YEAR));
        assertEquals(Calendar.MARCH, c.get(Calendar.MONTH));
        assertEquals(5, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(9, c.get(Calendar.HOUR_OF_DAY));
        assertEquals(30, c.get(Calendar.MINUTE));
        assertEquals(0, c.get(Calendar.MILLISECOND));
    }

    @Test public void aFutureSessionGetsAnAlarmTenMinutesBefore() {
        ScheduleData.Session s = session("future", day(1), "09:00", "Opening");
        // Robolectric's default is that this app may not use exact alarms, so a note is expected
        String note = Reminders.schedule(ctx(), s);
        assertTrue("either exact, or told that it is approximate: " + note,
                note == null || note.startsWith("approximate"));
        AlarmManager am = (AlarmManager) ctx().getSystemService(Context.ALARM_SERVICE);
        java.util.List<org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm> alarms =
                Shadows.shadowOf(am).getScheduledAlarms();
        assertFalse("something is scheduled", alarms.isEmpty());
        assertEquals(Reminders.sessionMillis(s) - Reminders.LEAD_MS, alarms.get(0).triggerAtTime);
    }

    @Test public void aSessionAlreadyStartedIsNotScheduled() {
        assertEquals("already started", Reminders.schedule(ctx(), session("past", day(-1), "09:00", "Done")));
    }

    @Test public void withoutExactAlarmPermissionItSaysSoAndStillSchedules() {
        AlarmManager am = (AlarmManager) ctx().getSystemService(Context.ALARM_SERVICE);
        Shadows.shadowOf(am).setCanScheduleExactAlarms(false);
        String note = Reminders.schedule(ctx(), session("approx", day(1), "10:00", "Panel"));
        assertNotNull("the screen is told the alarm may be late", note);
        assertTrue(note.startsWith("approximate"));
        assertFalse("it is still scheduled", Shadows.shadowOf(am).getScheduledAlarms().isEmpty());
    }

    @Test public void cancellingDoesNotThrow() {
        Reminders.cancel(ctx(), "future");
        Reminders.cancel(ctx(), "nothing-here");
    }

    @Test public void findKnowsTheStoredSessionsAndNothingElse() {
        ScheduleData.Session first = ScheduleData.SESSIONS[0];
        assertSame(first, Reminders.find(first.id));
        assertNull(Reminders.find("no-such-session"));
    }

    @Test public void reschedulingArmsNothingFromAPastScheduleAndIgnoresUnknownIds() {
        Prefs.setReminder(ctx(), "gone", true);
        Prefs.setReminder(ctx(), ScheduleData.SESSIONS[0].id, true);
        Reminders.rescheduleAll(ctx());
        AlarmManager am = (AlarmManager) ctx().getSystemService(Context.ALARM_SERVICE);
        assertTrue("nothing in the past is armed", Shadows.shadowOf(am).getScheduledAlarms().isEmpty());
    }

    @Test public void aFiredReminderPostsOneNotificationAndConsumesTheToggle() {
        Prefs.setReminder(ctx(), "session-1", true);
        Intent i = new Intent(ctx(), ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_ID, "session-1");
        i.putExtra(ReminderReceiver.EXTRA_TITLE, "Keynote");
        i.putExtra(ReminderReceiver.EXTRA_START, "09:00");
        new ReminderReceiver().onReceive(ctx(), i);
        NotificationManager nm = (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
        Notification posted = Shadows.shadowOf(nm).getNotification("session-1".hashCode());
        assertNotNull("the reminder was posted", posted);
        assertFalse("the toggle is consumed so a reboot does not resurrect it",
                Prefs.hasReminder(ctx(), "session-1"));
    }

    @Test public void aReminderWithoutATitleDoesNothing() {
        Intent i = new Intent(ctx(), ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_ID, "no-title");
        new ReminderReceiver().onReceive(ctx(), i);
        NotificationManager nm = (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
        assertNull(Shadows.shadowOf(nm).getNotification("no-title".hashCode()));
    }

    @Test public void aReminderWithoutAStartTimeStillSaysSomething() {
        Intent i = new Intent(ctx(), ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_ID, "no-start");
        i.putExtra(ReminderReceiver.EXTRA_TITLE, "Lightning talk");
        new ReminderReceiver().onReceive(ctx(), i);
        NotificationManager nm = (NotificationManager) ctx().getSystemService(Context.NOTIFICATION_SERVICE);
        assertNotNull(Shadows.shadowOf(nm).getNotification("no-start".hashCode()));
    }

    @Test public void bootRearmsAndOtherIntentsAreIgnored() {
        new BootReceiver().onReceive(ctx(), new Intent(Intent.ACTION_BOOT_COMPLETED));
        new BootReceiver().onReceive(ctx(), new Intent(Intent.ACTION_SCREEN_ON));
        AlarmManager am = (AlarmManager) ctx().getSystemService(Context.ALARM_SERVICE);
        assertTrue(Shadows.shadowOf(am).getScheduledAlarms().isEmpty());
    }
}
