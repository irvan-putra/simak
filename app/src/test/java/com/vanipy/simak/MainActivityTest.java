package com.vanipy.simak;

import static org.junit.Assert.*;
import android.Manifest;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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

/** The agenda screen: the two days, the guide, and what a session card shows. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

    private static void collect(View v, List<View> out) {
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private static String allText(View root) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        StringBuilder sb = new StringBuilder();
        for (View v : all) if (v instanceof TextView) sb.append(((TextView) v).getText()).append('\n');
        return sb.toString();
    }

    private static Button button(View root, String text) {
        List<View> all = new ArrayList<>();
        collect(root, all);
        for (View v : all) if (v instanceof Button && text.equals(((Button) v).getText().toString())) return (Button) v;
        return null;
    }

    private MainActivity launch() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void theAgendaNamesTheEventAndOffersBothDaysAndTheGuide() {
        MainActivity a = launch();
        String text = allText(a.getWindow().getDecorView());
        assertTrue("the header names the event: " + text, text.contains(ScheduleData.EVENT_NAME));
        assertTrue("the header names the venue", text.contains(ScheduleData.VENUE));
        assertNotNull(button(a.getWindow().getDecorView(), "Day 1"));
        assertNotNull(button(a.getWindow().getDecorView(), "Day 2"));
        assertNotNull(button(a.getWindow().getDecorView(), "Guide"));
    }

    @Test public void switchingToDayTwoShowsDayTwoSessions() {
        MainActivity a = launch();
        String day1 = allText(a.getWindow().getDecorView());
        button(a.getWindow().getDecorView(), "Day 2").performClick();
        String day2 = allText(a.getWindow().getDecorView());
        assertNotEquals("the agenda changed", day1, day2);
        boolean any = false;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) if ("day2".equals(s.day) && day2.contains(s.title)) any = true;
        assertTrue("a day-two session is on screen", any);
    }

    @Test public void theGuideTabShowsTheGuide() {
        MainActivity a = launch();
        String day1 = allText(a.getWindow().getDecorView());
        button(a.getWindow().getDecorView(), "Guide").performClick();
        String guide = allText(a.getWindow().getDecorView());
        assertNotEquals("the screen changed", day1, guide);
        boolean anyDaySession = false;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) {
            if ("day1".equals(s.day) && guide.contains(s.title)) anyDaySession = true;
        }
        assertFalse("the day-one cards are gone from the guide", anyDaySession);
    }

    @Test public void goingBackToDayOneWorks() {
        MainActivity a = launch();
        button(a.getWindow().getDecorView(), "Day 2").performClick();
        button(a.getWindow().getDecorView(), "Day 1").performClick();
        String text = allText(a.getWindow().getDecorView());
        boolean any = false;
        for (ScheduleData.Session s : ScheduleData.SESSIONS) if ("day1".equals(s.day) && text.contains(s.title)) any = true;
        assertTrue(any);
    }
}
