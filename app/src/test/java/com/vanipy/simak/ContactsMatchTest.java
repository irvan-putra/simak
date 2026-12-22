package com.vanipy.simak;

import static org.junit.Assert.*;
import android.content.Context;
import android.provider.ContactsContract;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.fakes.RoboCursor;

/** The contact check: what it reads, what it skips, and the order hints come back in. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ContactsMatchTest {

    private Context ctx() { return RuntimeEnvironment.getApplication(); }

    private void giveContacts(String... names) {
        RoboCursor c = new RoboCursor();
        c.setColumnNames(java.util.Arrays.asList(ContactsContract.Contacts.DISPLAY_NAME));
        Object[][] rows = new Object[names.length][];
        for (int i = 0; i < names.length; i++) rows[i] = new Object[]{names[i]};
        c.setResults(rows);
        Shadows.shadowOf(ctx().getContentResolver()).setCursor(ContactsContract.Contacts.CONTENT_URI, c);
    }

    @Test public void aContactWithTheSpeakersNameIsAHint() {
        String speaker = ScheduleData.speakers()[0];
        giveContacts(speaker, "Someone Else Entirely");
        List<ContactsMatch.Hit> hits = ContactsMatch.find(ctx());
        assertFalse("the exact name is a hint", hits.isEmpty());
        assertEquals(speaker, hits.get(0).speaker);
        assertEquals(speaker, hits.get(0).contact);
    }

    @Test public void blankNamesAreSkippedRatherThanMatched() {
        giveContacts("", "   ");
        assertTrue(ContactsMatch.find(ctx()).isEmpty());
    }

    @Test public void noCursorMeansNoHintsAndNoCrash() {
        Shadows.shadowOf(ctx().getContentResolver()).setCursor(ContactsContract.Contacts.CONTENT_URI, null);
        assertTrue(ContactsMatch.find(ctx()).isEmpty());
    }

    @Test public void theStrongestHintForASpeakerComesFirst() {
        String speaker = ScheduleData.speakers()[0];
        String weaker = speaker.split(" ")[0] + " Q";
        giveContacts(weaker, speaker);
        List<ContactsMatch.Hit> hits = ContactsMatch.find(ctx());
        assertFalse(hits.isEmpty());
        assertEquals("the full name beats the first-name-only hint", speaker, hits.get(0).contact);
    }
}
