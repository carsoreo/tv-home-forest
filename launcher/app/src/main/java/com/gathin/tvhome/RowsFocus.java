package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which tile has the focus on a Home in rows, without Android: every row remembers its tile, and a tile keeps the focus while others come and go. */
final class RowsFocus {
    /** So many tiles stand beside each other; the next one looks in from the edge. */
    static final int ACROSS = 4;

    private static final class Row {
        final int id;
        List<String> keys = new ArrayList<>();
        /** The tile it is on, and the first one that stands on the screen as a whole. */
        int at, first;
        /** The tile it was on, when that went away by itself. */
        String lost;

        Row(int id) {
            this.id = id;
        }

        void go(int to) {
            at = Math.max(0, Math.min(to, keys.size() - 1));
            // No further than it takes, and no gap at the end.
            first = Math.max(at - ACROSS + 1, Math.min(at, first));
            first = Math.max(0, Math.min(first, keys.size() - ACROSS));
        }
    }

    private List<Row> rows = new ArrayList<>();
    private int row;
    /** Nobody has moved since home(). */
    private boolean atHome = true;
    /** Something was opened from the tile that has the focus. */
    private boolean used;

    /**
     * Takes the rows as they are now. A tile that is gone gives the focus to the one in its place, a row that is gone to the next.
     * fresh: Home has only just come up and nobody has pressed anything, so what arrives late may still take its place: the first tile
     * after the Home button, or the one that Home was left from. That one also later, as long as nobody has moved.
     */
    void set(List<Rows.Filled> now, boolean fresh) {
        Map<Integer, Row> known = new HashMap<>();
        for (Row one : rows) known.put(one.id, one);
        int current = rows.isEmpty() ? -1 : rows.get(row).id;
        List<Row> next = new ArrayList<>();
        int to = -1;
        for (Rows.Filled filled : now) {
            Row one = known.containsKey(filled.id) ? known.get(filled.id) : new Row(filled.id);
            String on = one.keys.isEmpty() ? null : one.keys.get(one.at);
            one.keys = filled.keys();
            int back = (fresh || used) && one.lost != null ? one.keys.indexOf(one.lost) : -1, still = on == null ? -1 : one.keys.indexOf(on);
            if (back >= 0) one.lost = null;
            else if (on != null && still < 0) one.lost = on;
            one.go(back >= 0 ? back : still >= 0 ? still : one.at);
            // The focused row, or the one after it when that is gone.
            if (to < 0 && filled.id >= current) to = next.size();
            next.add(one);
        }
        rows = next;
        row = to >= 0 ? to : Math.max(0, rows.size() - 1);
        if (fresh && atHome) home();
    }

    boolean isEmpty() {
        return rows.isEmpty();
    }

    int row() {
        return row;
    }

    int at(int row) {
        return rows.get(row).at;
    }

    int first(int row) {
        return rows.get(row).first;
    }

    String key() {
        return rows.isEmpty() ? null : rows.get(row).keys.get(rows.get(row).at);
    }

    /** One tile on (1) or back (-1). False at the row's end. */
    boolean along(int step) {
        if (rows.isEmpty()) return false;
        Row now = rows.get(row);
        if (now.at + step < 0 || now.at + step >= now.keys.size()) return false;
        now.lost = null;
        now.go(now.at + step);
        atHome = used = false;
        return true;
    }

    /** Straight to this tile. False when it is not there. */
    boolean to(String key) {
        for (int i = 0; i < rows.size(); i++) {
            int at = rows.get(i).keys.indexOf(key);
            if (at < 0) continue;
            row = i;
            rows.get(i).lost = null;
            rows.get(i).go(at);
            atHome = used = false;
            return true;
        }
        return false;
    }

    /** One row down (1) or up (-1). False at the first and the last. */
    boolean across(int step) {
        if (row + step < 0 || row + step >= rows.size()) return false;
        row += step;
        atHome = used = false;
        return true;
    }

    /** Something was opened from here: Home comes back to this tile, also when it is the one that Home began with. */
    void stay() {
        atHome = false;
        used = true;
        if (!rows.isEmpty()) rows.get(row).lost = null;
    }

    boolean used() {
        return used;
    }

    /** The very first tile, as after the Home button. The other rows go back to their beginning too. */
    void home() {
        row = 0;
        for (Row one : rows) {
            one.at = one.first = 0;
            one.lost = null;
        }
        atHome = true;
        used = false;
    }
}
