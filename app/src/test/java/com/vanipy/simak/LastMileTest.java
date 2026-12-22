package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.ContactsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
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

/** The last branches: old Android versions, legacy cards with state, odd permission answers. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LastMileTest {

    private static final int REQ_CONTACTS = 41;
    private static final int REQ_NOTIFICATIONS = 42;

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

    private static boolean hasText(View root, String text) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (View v : all) if (v instanceof TextView && ((TextView) v).getText().toString().contains(text)) return true;
        return false;
    }

    private static String tomorrow() {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"));
        c.add(Calendar.DAY_OF_YEAR, 1);
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private ScheduleData.Session swapFirst(String id) {
        swapped = ScheduleData.SESSIONS[0];
        ScheduleData.Session s = new ScheduleData.Session(id, "day1", tomorrow(), "09:00", "10:00",
                "A session still ahead", "Ada Lovelace", "talk");
        ScheduleData.SESSIONS[0] = s;
        return s;
    }

    private MainActivity launch() {
        Shadows.shadowOf(ctx).denyPermissions(Manifest.permission.READ_CONTACTS);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test @Config(sdk = 32) public void anAndroidBeforeThirteenAsksNothingAboutNotifications() {
        ScheduleData.Session s = swapFirst("pre-thirteen");
        Shadows.shadowOf((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).setCanScheduleExactAlarms(true);
        MainActivity a = launch();
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        assertTrue("the reminder is set straight away", Prefs.hasReminder(ctx, s.id));
        assertNull("no notification permission exists to ask for", Shadows.shadowOf(a).getLastRequestedPermission());
    }

    @Test public void aLegacyCardWithAReminderStays() {
        Prefs.setReminder(ctx, "d2-1430", true);
        MainActivity a = launch();
        find(a.getWindow().getDecorView(), android.widget.Button.class, "Day 2").performClick();
        assertTrue(hasText(a.getWindow().getDecorView(), "saved before the split"));
    }

    @Test public void aLegacyCardWithOnlyANoteStays() {
        Prefs.setNote(ctx, "d2-1430", "ask about the offline build");
        MainActivity a = launch();
        find(a.getWindow().getDecorView(), android.widget.Button.class, "Day 2").performClick();
        assertTrue(hasText(a.getWindow().getDecorView(), "saved before the split"));
    }

    @Test public void anEmptyPermissionAnswerCountsAsARefusal() {
        MainActivity a = launch();
        find(a.getWindow().getDecorView(), android.widget.Button.class, "Guide").performClick();
        find(a.getWindow().getDecorView(), android.widget.Button.class, "Speakers you may know").performClick();
        a.onRequestPermissionsResult(REQ_CONTACTS, new String[0], new int[0]);
        assertTrue(ShadowToast.getTextOfLatestToast().contains("No contacts access"));
    }

    @Test public void aNotificationAnswerWithNothingPendingExplainsItself() {
        MainActivity a = launch();
        a.onRequestPermissionsResult(REQ_NOTIFICATIONS, new String[]{Manifest.permission.POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_GRANTED});
        assertTrue(ShadowToast.getTextOfLatestToast().contains("Notifications are off"));
    }

    @Test public void aReminderForASessionThatLeftTheAgendaIsDropped() {
        ScheduleData.Session s = swapFirst("vanishing");
        MainActivity a = launch();
        find(a.getWindow().getDecorView(), TextView.class, "\uD83D\uDD15").performClick();
        ScheduleData.SESSIONS[0] = swapped;  // the agenda changes before the answer arrives
        swapped = null;
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        a.onRequestPermissionsResult(REQ_NOTIFICATIONS, new String[]{Manifest.permission.POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_GRANTED});
        assertFalse(Prefs.hasReminder(ctx, s.id));
        assertFalse("nothing is armed for a session that is gone",
                Shadows.shadowOf((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE))
                        .getScheduledAlarms().stream().anyMatch(al -> al.operation != null));
    }

    @Test public void aNotificationWithoutAnIdIsIgnored() {
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.putExtra(ReminderReceiver.EXTRA_TITLE, "Keynote");
        new ReminderReceiver().onReceive(ctx, i);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        assertTrue(Shadows.shadowOf(nm).getAllNotifications().isEmpty());
    }

    @Test public void contactNamesThatAreBlankAreSkipped() {
        RoboCursor c = new RoboCursor();
        c.setColumnNames(Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        String real = ScheduleData.speakers()[0];
        c.setResults(new Object[][]{{null}, {"   "}, {real}});
        Shadows.shadowOf(ctx.getContentResolver()).setCursor(ContactsContract.Contacts.CONTENT_URI, c);
        List<ContactsMatch.Hit> hits = ContactsMatch.find(ctx);
        assertFalse("a real name still matches", hits.isEmpty());
        for (ContactsMatch.Hit h : hits) assertEquals(real, h.contact);
    }

    @Test @Config(sdk = 30) public void beforeThirtyOneAnAlarmIsSetExactWithoutAskingForExemption() {
        ScheduleData.Session s = new ScheduleData.Session("pre-31", "day1", tomorrow(), "09:00", "10:00",
                "A session still ahead", "Ada Lovelace", "talk");
        assertNull("no exemption to report on this version", Reminders.schedule(ctx, s));
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        assertFalse(Shadows.shadowOf(am).getScheduledAlarms().isEmpty());
    }

    @Test public void twoEquallyCloseContactsAreListedAlphabetically() {
        swapped = ScheduleData.SESSIONS[0];
        ScheduleData.SESSIONS[0] = new ScheduleData.Session("tie", "day1", tomorrow(), "09:00", "10:00",
                "A session still ahead", "Rina Wijaya", "talk");
        RoboCursor c = new RoboCursor();
        c.setColumnNames(Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        c.setResults(new Object[][]{{"Rina Wijaya B"}, {"Rina Wijaya A"}});
        Shadows.shadowOf(ctx.getContentResolver()).setCursor(ContactsContract.Contacts.CONTENT_URI, c);
        List<String> names = ContactsMatch.matchedBySpeaker(ctx).get("Rina Wijaya");
        assertNotNull(names);
        assertEquals(2, names.size());
        assertEquals("an even score falls back to the alphabet", "Rina Wijaya A", names.get(0));
    }

    @Test public void aSessionWithNoSpeakerHasNoHintsToLookUp() {
        swapped = ScheduleData.SESSIONS[0];
        ScheduleData.SESSIONS[0] = new ScheduleData.Session("no-speaker", "day1", tomorrow(), "09:00", "10:00",
                "A session still ahead", "", "break");
        Shadows.shadowOf(ctx).grantPermissions(Manifest.permission.READ_CONTACTS);
        RoboCursor c = new RoboCursor();
        c.setColumnNames(Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        c.setResults(new Object[][]{{ScheduleData.speakers()[0]}});
        Shadows.shadowOf(ctx.getContentResolver()).setCursor(ContactsContract.Contacts.CONTENT_URI, c);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(hasText(a.getWindow().getDecorView(), "A session still ahead"));
    }

    @Test public void anAnswerForSomeOtherRequestIsLeftAlone() {
        MainActivity a = launch();
        a.onRequestPermissionsResult(99, new String[]{Manifest.permission.CAMERA},
                new int[]{PackageManager.PERMISSION_GRANTED});
        assertNull("nothing is said", ShadowToast.getTextOfLatestToast());
    }

    @Test public void oneShortContactNameIsNotEnoughForAContainmentMatch() {
        assertFalse(NameMatch.alike("Ada Lovelace", "Kresna"));
        assertFalse(NameMatch.alike("Kresna", "Ada Lovelace"));
    }
}
