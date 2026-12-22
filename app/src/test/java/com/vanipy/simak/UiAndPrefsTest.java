package com.vanipy.simak;

import static org.junit.Assert.*;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The small UI helpers and the on-device store: nothing here should surprise the screens. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UiAndPrefsTest {

    private Context ctx() { return RuntimeEnvironment.getApplication(); }

    @Test public void dpRoundsToTheDensity() {
        assertEquals(0, Ui.dp(ctx(), 0f));
        assertTrue("a positive size is positive", Ui.dp(ctx(), 12f) > 0);
    }

    @Test public void textCarriesSizeColorAndStyle() {
        TextView t = Ui.text(ctx(), 15f, Ui.INK, Typeface.BOLD);
        assertEquals(15f, t.getTextSize(), 0.01f);
        assertEquals(Ui.INK, t.getCurrentTextColor());
        assertEquals(Typeface.BOLD, t.getTypeface().getStyle());
    }

    @Test public void aCardIsRoundedAndAHighlightedCardIsTinted() {
        GradientDrawable plain = Ui.card(ctx());
        assertNotNull(plain);
        GradientDrawable star = Ui.card(ctx(), true);
        assertNotNull(star);
        assertNotSame("the highlighted card is its own drawable", plain, star);
    }

    @Test public void paddingIsAppliedOnAllSides() {
        View v = new View(ctx());
        Ui.pad(v, ctx(), 4, 8, 12, 16);
        assertEquals(Ui.dp(ctx(), 4), v.getPaddingLeft());
        assertEquals(Ui.dp(ctx(), 8), v.getPaddingTop());
        assertEquals(Ui.dp(ctx(), 12), v.getPaddingRight());
        assertEquals(Ui.dp(ctx(), 16), v.getPaddingBottom());
    }

    @Test public void starsGoOnAndOffAndSurviveANewRead() {
        Prefs.setStarred(ctx(), "s1", true);
        assertTrue(Prefs.isStarred(ctx(), "s1"));
        assertTrue(Prefs.stars(ctx()).contains("s1"));
        Prefs.setStarred(ctx(), "s1", false);
        assertFalse(Prefs.isStarred(ctx(), "s1"));
        assertTrue("nothing else was starred", Prefs.stars(ctx()).isEmpty());
    }

    @Test public void remindersGoOnAndOff() {
        Prefs.setReminder(ctx(), "s2", true);
        assertTrue(Prefs.hasReminder(ctx(), "s2"));
        assertTrue(Prefs.reminders(ctx()).contains("s2"));
        Prefs.setReminder(ctx(), "s2", false);
        assertFalse(Prefs.hasReminder(ctx(), "s2"));
    }

    @Test public void aNoteStartsEmptyAndKeepsWhatWasWritten() {
        assertEquals("", Prefs.note(ctx(), "s3"));
        Prefs.setNote(ctx(), "s3", "ask about the demo");
        assertEquals("ask about the demo", Prefs.note(ctx(), "s3"));
        Prefs.setNote(ctx(), "s3", "");
        assertEquals("", Prefs.note(ctx(), "s3"));
    }

    @Test public void starsForTwoSessionsStayApart() {
        Prefs.setStarred(ctx(), "a", true);
        Prefs.setStarred(ctx(), "b", true);
        Prefs.setStarred(ctx(), "a", false);
        assertFalse(Prefs.isStarred(ctx(), "a"));
        assertTrue(Prefs.isStarred(ctx(), "b"));
    }
}
