package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;
import org.robolectric.shadows.ShadowToast;

/** The last paths: two speakers on one card, a re-armed reminder, and an old Android. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ResidualPathsTest {

    private ScheduleData.Session swapped;
    private final android.app.Application ctx = RuntimeEnvironment.getApplication();

    @After public void putTheAgendaBack() {
        if (swapped != null) {
            ScheduleData.SESSIONS[0] = swapped;
            swapped = null;
        }
    }

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private static <T extends View> T find(View root, Class<T> type, String text) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (View v : all) if (type.isInstance(v)) {
            CharSequence t = (v instanceof TextView) ? ((TextView) v).getText() : null;
            if (text == null || (t != null && t.toString().startsWith(text))) return type.cast(v);
        }
        return null;
    }

    private static boolean hasAll(View root, String... texts) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (String text : texts) {
            boolean found = false;
            for (View v : all) if (v instanceof TextView && ((TextView) v).getText().toString().contains(text)) found = true;
            if (!found) return false;
        }
        return true;
    }

    private static void contactsWith(String... names) {
        Object[][] rows = new Object[names.length][];
        for (int i = 0; i < names.length; i++) rows[i] = new Object[]{names[i]};
        RoboCursor c = new RoboCursor();
        c.setColumnNames(Arrays.asList(android.provider.ContactsContract.Contacts.DISPLAY_NAME));
        c.setResults(rows);
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getContentResolver())
                .setCursor(android.provider.ContactsContract.Contacts.CONTENT_URI, c);
    }

    private static String tomorrow() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        c.add(Calendar.DAY_OF_YEAR, 1);
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private ScheduleData.Session swapFirst(String id, String speaker) {
        swapped = ScheduleData.SESSIONS[0];
        ScheduleData.Session s = new ScheduleData.Session(id, "day1", tomorrow(), "09:00", "10:00",
                "Two speakers on one card", speaker, "talk");
        ScheduleData.SESSIONS[0] = s;
        return s;
    }

    @Test public void aNameWithNoWordsScoresNothing() {
        assertEquals(0, NameMatch.score("", "Ada Lovelace"));
        assertEquals(0, NameMatch.score("Ada Lovelace", "  "));
    }

    @Test public void twoLookAlikesOnOneCardAreBothKeptAndRanked() {
        swapFirst("two-lookalikes", "Ada Byron Lovelace; Ada Lovelace");
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.READ_CONTACTS);
        contactsWith("Ada Lovelace", "Ada Byron Lovelace");
        Map<String, List<String>> bySpeaker = ContactsMatch.matchedBySpeaker(ctx);
        List<String> names = bySpeaker.get("Ada Byron Lovelace; Ada Lovelace");
        assertNotNull("the card gets hints", names);
        assertEquals(2, names.size());
        assertEquals("the stronger name comes first", "Ada Byron Lovelace", names.get(0));
        contactsWith("Ada Lovelace", "Ada Byron Lovelace");
        assertEquals("both names are kept", 4, ContactsMatch.find(ctx).size());
        contactsWith("Ada Lovelace", "Ada Byron Lovelace");
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue("the card lists both", hasAll(a.getWindow().getDecorView(), "Ada Lovelace", "Ada Byron Lovelace"));
    }

    @Test public void aStoredFutureReminderIsReArmed() {
        ScheduleData.Session s = swapFirst("rearm", "Ada Lovelace");
        Prefs.setReminder(ctx, s.id, true);
        Reminders.rescheduleAll(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        assertFalse("a future reminder is armed again on open",
                Shadows.shadowOf(am).getScheduledAlarms().isEmpty());
    }

    @Test public void aBellOnAFutureCardSetsTheReminderInPlace() {
        ScheduleData.Session s = swapFirst("bell-future", "Ada Lovelace");
        Shadows.shadowOf(ctx).denyPermissions(Manifest.permission.READ_CONTACTS);
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Shadows.shadowOf((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).setCanScheduleExactAlarms(true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        assertTrue(Prefs.hasReminder(ctx, s.id));
        assertNull("no permission is asked when it is already allowed", Shadows.shadowOf(a).getLastRequestedPermission());
        assertEquals("Reminder set for 10 minutes before 09:00.", ShadowToast.getTextOfLatestToast());
    }

    @Test public void withoutExactAlarmsTheBellSaysItIsApproximate() {
        ScheduleData.Session s = swapFirst("bell-approx", "Ada Lovelace");
        Shadows.shadowOf(ctx).denyPermissions(Manifest.permission.READ_CONTACTS);
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Shadows.shadowOf((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).setCanScheduleExactAlarms(false);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        assertTrue(Prefs.hasReminder(ctx, s.id));
        assertTrue(ShadowToast.getTextOfLatestToast().startsWith("approximate"));
    }

    @Test public void contactsAlreadyAllowedSkipsTheAsk() {
        contactsWith(ScheduleData.speakers()[0]);
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.READ_CONTACTS);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        find(a.getWindow().getDecorView(), Button.class, "Guide").performClick();
        find(a.getWindow().getDecorView(), Button.class, "Speakers you may know").performClick();
        assertNull("nothing is asked again", Shadows.shadowOf(a).getLastRequestedPermission());
        assertTrue(hasAll(a.getWindow().getDecorView(), "Speakers who look like your contacts"));
    }
}
