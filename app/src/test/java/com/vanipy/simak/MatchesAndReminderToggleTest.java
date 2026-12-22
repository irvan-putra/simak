package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.provider.ContactsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;

/** Which cards get contact hints, and the reminder bell on a card. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MatchesAndReminderToggleTest {

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private static TextView textWith(View root, String content) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (View v : all) if (v instanceof TextView && content.equals(((TextView) v).getText().toString())) return (TextView) v;
        return null;
    }

    private static void giveContacts(String... names) {
        RoboCursor c = new RoboCursor();
        c.setColumnNames(java.util.Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        Object[][] rows = new Object[names.length][];
        for (int i = 0; i < names.length; i++) rows[i] = new Object[]{names[i]};
        c.setResults(rows);
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getContentResolver())
                .setCursor(ContactsContract.Contacts.CONTENT_URI, c);
    }

    @Test public void aSpeakerWithAMatchingContactGetsTheirNameBack() {
        giveContacts(ScheduleData.speakers()[0], "Nobody In Particular");
        Map<String, List<String>> bySpeaker = ContactsMatch.matchedBySpeaker(RuntimeEnvironment.getApplication());
        assertFalse("at least one speaker is matched", bySpeaker.isEmpty());
        boolean found = false;
        for (List<String> names : bySpeaker.values()) if (names.contains(ScheduleData.speakers()[0])) found = true;
        assertTrue("the matched name is kept", found);
    }

    @Test public void noContactsMeansNoHints() {
        giveContacts();
        assertTrue(ContactsMatch.matchedBySpeaker(RuntimeEnvironment.getApplication()).isEmpty());
    }

    @Test public void aSessionThatAlreadyStartedGetsNoReminder() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        TextView bell = textWith(a.getWindow().getDecorView(), "\uD83D\uDD15");
        assertNotNull("a card offers a reminder bell", bell);
        bell.performClick();
        assertNotNull("the bell stays off", textWith(a.getWindow().getDecorView(), "\uD83D\uDD15"));
    }

    @Test public void anExistingReminderIsClearedByTheBell() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        ScheduleData.Session target = null;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) {
            if ("day1".equals(s.day) && !"legacy".equals(s.kind)) { target = s; break; }
        }
        assertNotNull(target);
        Prefs.setReminder(RuntimeEnvironment.getApplication(), target.id, true);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        TextView bell = textWith(a.getWindow().getDecorView(), "\uD83D\uDD14");
        assertNotNull("the card shows a reminder is on", bell);
        bell.performClick();
        assertFalse("the reminder is cleared", Prefs.hasReminder(RuntimeEnvironment.getApplication(), target.id));
        assertNotNull("and the bell is off again", textWith(a.getWindow().getDecorView(), "\uD83D\uDD15"));
    }
}
