package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RowsTest {
    private static final List<String> NO_CARDS = Collections.emptyList();

    private static List<Rows.Row> rows(String json) throws JSONException {
        return Rows.parse(new JSONArray(json.replace('\'', '"')));
    }

    private static List<Rows.App> apps(String... packages) {
        List<Rows.App> apps = new ArrayList<>();
        for (String pkg : packages) apps.add(new Rows.App(pkg.split("/")[0], pkg));
        return apps;
    }

    private static String told(List<Rows.Filled> rows) {
        StringBuilder all = new StringBuilder();
        for (Rows.Filled row : rows) all.append(row.name).append(row.keys()).append(' ');
        return all.toString().trim();
    }

    @Test public void everyAppIsInOneRow() throws JSONException {
        List<Rows.Row> rows = rows("[{'name': 'Watch', 'tiles': ['b', 'gone', 'a']}, {'name': 'More', 'tiles': ['*']}, {'name': 'Again', 'tiles': ['a', '*']}]");
        assertEquals("Watch[b, a] More[c, d/1, d/2]", told(Rows.fill(rows, apps("a", "b", "c", "d/1", "d/2"), NO_CARDS, false)));
    }

    @Test public void theRestLeavesOutWhatALaterRowNames() throws JSONException {
        List<Rows.Row> rows = rows("[{'name': 'All', 'tiles': ['*']}, {'name': 'Last', 'tiles': ['b']}]");
        assertEquals("All[a, c] Last[b]", told(Rows.fill(rows, apps("a", "b", "c"), NO_CARDS, false)));
    }

    @Test public void cardsAndLiveTvStandWhereTheirWordIs() throws JSONException {
        List<Rows.Row> rows = rows("[{'name': 'Now', 'tiles': ['continue', {'name': 'Box', 'input': 1}, 'live_tv']}, {'name': 'More', 'tiles': ['*']}]");
        assertEquals("Now[card:film, card:game, own:Box, live_tv]", told(Rows.fill(rows, apps(), Arrays.asList("show", "game"), true)));
        assertEquals("Now[own:Box]", told(Rows.fill(rows, apps(), NO_CARDS, false)));
        assertEquals("one thing that is on, of no kind yet", "Now[card:film, own:Box]", told(Rows.fill(rows, apps(), Collections.singletonList(""), false)));
    }

    @Test public void whatCannotBeReadIsLeftOut() throws JSONException {
        assertTrue(Rows.parse(null).isEmpty());
        assertTrue(rows("[1, 'x', {'name': 'no tiles'}, {'tiles': []}, {'tiles': 'a'}, {'tiles': [7, null, ' ', {'name': 'no input'}, {'input': 1}]}]").isEmpty());
        List<Rows.Row> rows = rows("[{'tiles': [3, 'a', {'name': 'Box', 'line': 'Games', 'input': 1, 'box': 'menu', 'color': '#123456', 'icon': 'game'}]}]");
        assertEquals("", rows.get(0).name);
        assertEquals(2, rows.get(0).tiles.size());
        Rows.Own own = (Rows.Own) rows.get(0).tiles.get(1);
        assertEquals("Box Games 1 menu #123456 game", String.join(" ", own.name, own.line, own.input, own.box, own.color, own.icon));
    }

    @Test public void anInputByNumberOrName() {
        assertTrue(Rows.isInput("1", true, "HDMI 1", null));
        assertTrue(Rows.isInput("HDMI 2", false, "hdmi2", null));
        assertTrue("a TV that calls its first HDMI just 1", Rows.isInput("1", true, "1", null));
        assertTrue(Rows.isInput("AV", false, "AV", null));
        assertTrue(Rows.isInput("PlayStation", true, "HDMI 3", "PlayStation"));
        assertTrue("with something to it", Rows.isInput("3", true, "HDMI 3 (eARC)", null));
        assertFalse(Rows.isInput("1", true, "HDMI 2", null));
        assertFalse(Rows.isInput("1", false, "AV 1", null));
        assertFalse(Rows.isInput("1", true, "HDMI 11", null));
    }
}
