package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.provider.ContactsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;

/** What a session card does: star, note, the legacy rule, and the contact hint. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SessionCardTest {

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

    private MainActivity launch() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void theStarTurnsOnAndOffAndIsRemembered() {
        MainActivity a = launch();
        TextView star = find(a.getWindow().getDecorView(), TextView.class, "\u2606");
        assertNotNull("a card has a star", star);
        star.performClick();
        assertEquals("\u2605", star.getText().toString());
        ScheduleData.Session starred = null;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) if (Prefs.isStarred(RuntimeEnvironment.getApplication(), s.id)) starred = s;
        assertNotNull("the star is stored", starred);
        star.performClick();
        assertEquals("\u2606", star.getText().toString());
        assertFalse(Prefs.isStarred(RuntimeEnvironment.getApplication(), starred.id));
    }

    @Test public void tappingTheTitleOpensTheNoteAndTypingKeepsIt() {
        MainActivity a = launch();
        View root = a.getWindow().getDecorView();
        ScheduleData.Session first = null;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) if ("day1".equals(s.day) && !"legacy".equals(s.kind)) { first = s; break; }
        assertNotNull(first);
        TextView title = find(root, TextView.class, first.title);
        assertNotNull(title);
        title.performClick();
        EditText note = find(root, EditText.class, null);
        assertNotNull("the note field is now visible", note);
        note.setText("ask about the offline build");
        assertEquals("ask about the offline build", Prefs.note(RuntimeEnvironment.getApplication(), first.id));
        title.performClick();
        assertEquals("tapping again hides it", View.GONE, ((View) note.getParent()).getVisibility());
    }

    @Test public void aLegacyCardStaysOnlyWhileItCarriesSomething() {
        MainActivity fresh = launch();
        find(fresh.getWindow().getDecorView(), Button.class, "Day 2").performClick();
        assertFalse("an empty legacy card is hidden",
                hasText(fresh.getWindow().getDecorView(), "This card stays while it carries anything of yours."));

        Prefs.setStarred(RuntimeEnvironment.getApplication(), "d2-1430", true);
        MainActivity withState = launch();
        find(withState.getWindow().getDecorView(), Button.class, "Day 2").performClick();
        assertTrue("a legacy card with a saved star is shown",
                hasText(withState.getWindow().getDecorView(), "This card stays while it carries anything of yours."));
    }

    @Test public void aMatchingContactPutsAHintOnTheCard() {
        String speaker = ScheduleData.speakers()[0];
        RoboCursor c = new RoboCursor();
        c.setColumnNames(java.util.Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        c.setResults(new Object[][]{{speaker}});
        Shadows.shadowOf(RuntimeEnvironment.getApplication().getContentResolver())
                .setCursor(ContactsContract.Contacts.CONTENT_URI, c);
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_CONTACTS);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue("the card says the name is only a similarity",
                hasText(a.getWindow().getDecorView(), "name similarity only"));
    }
}
