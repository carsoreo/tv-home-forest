package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RowsFocusTest {
    private final RowsFocus focus = new RowsFocus();

    /** "ab" and "xyz": a row with the tiles a and b, and one with x, y and z. "" is a row that is not there now. */
    private void set(boolean fresh, String... rows) throws Exception {
        List<Rows.Row> plan = new ArrayList<>();
        List<Rows.App> apps = new ArrayList<>();
        for (String row : rows) {
            JSONArray tiles = new JSONArray(row.isEmpty() ? new String[]{"-"} : row.split(""));
            plan.addAll(Rows.parse(new JSONArray().put(new org.json.JSONObject().put("name", "").put("tiles", tiles))));
            for (String one : row.split("")) apps.add(new Rows.App(one, one));
        }
        focus.set(Rows.fill(plan, apps, new ArrayList<>(), false), fresh);
    }

    private void along(int... steps) {
        for (int step : steps) focus.along(step);
    }

    @Test public void scrollsOnlyAsFarAsItMust() throws Exception {
        set(false, "abcdef");
        along(1, 1, 1);
        assertEquals(0, focus.first(0));
        along(1);
        assertEquals("the fifth tile comes to the fourth place", 1, focus.first(0));
        along(1);
        assertFalse(focus.along(1));
        assertEquals(2, focus.first(0));
        along(-1, -1, -1);
        assertEquals("c is still on the screen", 2, focus.first(0));
        along(-1);
        assertEquals(1, focus.first(0));
    }

    @Test public void noGapWhenTilesGo() throws Exception {
        set(false, "abcdef");
        along(1, 1, 1, 1, 1);
        set(false, "abcde");
        assertEquals("e", focus.key());
        assertEquals(1, focus.first(0));
        set(false, "ab");
        assertEquals("b", focus.key());
        assertEquals(0, focus.first(0));
    }

    @Test public void whatComesBeforeItMovesItAlong() throws Exception {
        set(false, "cd", "x");
        set(false, "abcd", "x");
        assertEquals("c", focus.key());
        assertEquals("what has come is to be seen", 0, focus.first(0));
    }

    @Test public void aRowThatGoesGivesTheFocusToTheNext() throws Exception {
        set(false, "ab", "xy", "mn");
        focus.across(1);
        along(1);
        set(false, "ab", "", "mn");
        assertEquals("m", focus.key());
        set(false, "ab", "xy", "mn");
        assertEquals("m", focus.key());
        set(false, "ab", "xy", "");
        assertEquals("the last one there is", "x", focus.key());
        set(false, "", "", "");
        assertTrue(focus.isEmpty());
        assertNull(focus.key());
        assertFalse(focus.along(1) || focus.across(1) || focus.across(-1));
        set(false, "ab");
        assertEquals("a", focus.key());
    }

    @Test public void aTileThatComesBackHasItAgainOnlyWhileHomeIsFresh() throws Exception {
        set(false, "abc");
        along(1);
        set(true, "ac");
        assertEquals("c", focus.key());
        set(true, "abc");
        assertEquals("b", focus.key());
        set(true, "ac");
        set(false, "abc");
        assertEquals("c", focus.key());
    }

    @Test public void theFirstTileAfterHomeIsWhatComesFirst() throws Exception {
        set(true, "bc", "x");
        set(true, "abc", "x");
        assertEquals("a", focus.key());
        focus.stay();
        set(true, "zabc", "x");
        assertEquals("something was opened from it", "a", focus.key());
        focus.across(1);
        focus.home();
        assertEquals("z", focus.key());
    }

    @Test public void homePutsEveryRowBack() throws Exception {
        set(false, "abcdef", "uvwxyz");
        along(1, 1, 1, 1);
        focus.across(1);
        along(1, 1, 1, 1);
        focus.home();
        assertEquals(Arrays.asList(0, 0, 0, 0, 0), Arrays.asList(focus.row(), focus.at(0), focus.first(0), focus.at(1), focus.first(1)));
    }
}
