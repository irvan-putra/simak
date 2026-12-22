package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.content.pm.PackageManager;
import android.provider.ContactsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowToast;

/** Asking for contacts and notifications, and what the guide says. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PermissionAndGuideTest {

    private static final int REQ_CONTACTS = 41;
    private static final int REQ_NOTIFICATIONS = 42;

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

    private static boolean hasText(View root, String text) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (View v : all) if (v instanceof TextView && ((TextView) v).getText().toString().contains(text)) return true;
        return false;
    }

    private static void contactsWith(String... names) {
        Object[][] rows = new Object[names.length][];
        for (int i = 0; i < names.length; i++) rows[i] = new Object[]{names[i]};
        RoboCursor c = new RoboCursor();
        c.setColumnNames(Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        c.setResults(rows);
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getContentResolver())
                .setCursor(ContactsContract.Contacts.CONTENT_URI, c);
    }

    private MainActivity openGuide() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        find(a.getWindow().getDecorView(), Button.class, "Guide").performClick();
        return a;
    }

    @Test public void theContactsButtonAsksFirstThenListsLookAlikes() {
        contactsWith(ScheduleData.speakers()[0]);
        MainActivity a = openGuide();
        find(a.getWindow().getDecorView(), Button.class, "Speakers you may know").performClick();
        ShadowActivity sa = Shadows.shadowOf(a);
        assertEquals("contacts are asked for, not assumed", Manifest.permission.READ_CONTACTS,
                sa.getLastRequestedPermission().requestedPermissions[0]);

        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_CONTACTS);
        a.onRequestPermissionsResult(REQ_CONTACTS, new String[]{Manifest.permission.READ_CONTACTS},
                new int[]{PackageManager.PERMISSION_GRANTED});
        View root = a.getWindow().getDecorView();
        assertTrue(hasText(root, "Speakers who look like your contacts"));
        assertTrue(hasText(root, "Name similarity only - not proof it is the same person."));
        assertTrue("the matched name is listed", hasText(root, "\u2248  " + ScheduleData.speakers()[0]));
    }

    @Test public void sayingNoToContactsExplainsWhyTheListStaysOff() {
        MainActivity a = openGuide();
        find(a.getWindow().getDecorView(), Button.class, "Speakers you may know").performClick();
        a.onRequestPermissionsResult(REQ_CONTACTS, new String[]{Manifest.permission.READ_CONTACTS},
                new int[]{PackageManager.PERMISSION_DENIED});
        assertTrue(ShadowToast.getTextOfLatestToast().contains("No contacts access"));
        assertFalse("nothing is listed", hasText(a.getWindow().getDecorView(), "Speakers who look like your contacts"));
    }

    @Test public void noLookAlikesSaysSoInsteadOfShowingAnEmptyBox() {
        contactsWith("Someone Else Entirely");
        MainActivity a = openGuide();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_CONTACTS);
        a.onRequestPermissionsResult(REQ_CONTACTS, new String[]{Manifest.permission.READ_CONTACTS},
                new int[]{PackageManager.PERMISSION_GRANTED});
        assertTrue(hasText(a.getWindow().getDecorView(), "No speaker names look like your saved contacts."));
    }

    /** A session far enough ahead that a reminder is still meaningful. */
    private static ScheduleData.Session futureSession(String id) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        c.add(Calendar.DAY_OF_YEAR, 1);
        String date = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
        return new ScheduleData.Session(id, "day1", date, "09:00", "10:00", "A session still ahead", "Speaker", "talk");
    }

    private ScheduleData.Session swappedOriginal;

    @org.junit.After public void putTheAgendaBack() {
        if (swappedOriginal != null) {
            ScheduleData.SESSIONS[0] = swappedOriginal;
            swappedOriginal = null;
        }
    }

    private MainActivity openWithFutureCard(ScheduleData.Session replacement) {
        swappedOriginal = ScheduleData.SESSIONS[0];
        ScheduleData.SESSIONS[0] = replacement;
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void theBellAsksForNotificationPermissionBeforeSettingAnything() {
        ScheduleData.Session future = futureSession("perm-notif");
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        MainActivity a = openWithFutureCard(future);
        // exact alarms allowed, so the reminder goes on silently instead of with the approximate note
        Shadows.shadowOf((android.app.AlarmManager) RuntimeEnvironment.getApplication()
                .getSystemService(android.content.Context.ALARM_SERVICE)).setCanScheduleExactAlarms(true);
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        assertEquals(Manifest.permission.POST_NOTIFICATIONS,
                Shadows.shadowOf(a).getLastRequestedPermission().requestedPermissions[0]);
        assertFalse("no reminder yet", Prefs.hasReminder(RuntimeEnvironment.getApplication(), future.id));

        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        a.onRequestPermissionsResult(REQ_NOTIFICATIONS, new String[]{Manifest.permission.POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_GRANTED});
        assertTrue("the reminder lands once notifications are allowed",
                Prefs.hasReminder(RuntimeEnvironment.getApplication(), future.id));
        assertNotNull("and the bell shows it", find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD14"));
        assertTrue(ShadowToast.getTextOfLatestToast().contains("Reminder set for 10 minutes before 09:00"));
    }

    @Test public void refusingNotificationsLeavesNoReminderAndSaysWhy() {
        ScheduleData.Session future = futureSession("perm-denied");
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        MainActivity a = openWithFutureCard(future);
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        a.onRequestPermissionsResult(REQ_NOTIFICATIONS, new String[]{Manifest.permission.POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_DENIED});
        assertFalse(Prefs.hasReminder(RuntimeEnvironment.getApplication(), future.id));
        assertTrue(ShadowToast.getTextOfLatestToast().contains("Notifications are off"));
    }
}
