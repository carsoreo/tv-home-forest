package com.gathin.tvhome;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Home in rows, from a theme's "rows" (themes/README.md): what stands in which row, without Android. Without that key Home is the dock
 * and the grid.
 */
final class Rows {
    /** Words that stand for something else than an app in "tiles". */
    static final String CONTINUE = "continue", LIVE_TV = "live_tv", REST = "*";

    /** A tile of the theme's own that shows an input, and may have the box on it open something (docs/continue.md). */
    static final class Own {
        final String name, line, icon, color;
        /** The number of an HDMI input, or the name of any other one. */
        final String input;
        /** "menu" for the games menu, "kodi" for Kodi, or "" for the input alone. */
        final String box;

        private Own(JSONObject said) {
            name = said.optString("name").trim();
            line = said.optString("line").trim();
            icon = said.optString("icon").trim();
            color = said.optString("color").trim();
            input = said.optString("input").trim();
            box = said.optString("box").trim();
        }
    }

    /** One row of the theme: its name, and package names, words or tiles of its own. */
    static final class Row {
        final String name;
        final List<Object> tiles = new ArrayList<>();

        Row(String name) {
            this.name = name;
        }
    }

    /** An app that is there: its package, and the key of its tile. */
    static final class App {
        final String pkg, key;

        App(String pkg, String key) {
            this.pkg = pkg;
            this.key = key;
        }
    }

    /** One tile as it will stand on the screen. */
    static final class Slot {
        static final int APP = 0, OWN = 1, CARD = 2, LIVE = 3;
        final int kind;
        /** Stays the same while the tile is there, so that focus can stay on it. */
        final String key;
        final Own own;
        /** Which of the cards, for CARD. */
        final int card;

        private Slot(int kind, String key, Own own, int card) {
            this.kind = kind;
            this.key = key;
            this.own = own;
            this.card = card;
        }
    }

    static final class Filled {
        /** Its place in the theme: the same row as before, whatever it is called. */
        final int id;
        final String name;
        final List<Slot> slots = new ArrayList<>();

        private Filled(int id, String name) {
            this.id = id;
            this.name = name;
        }

        List<String> keys() {
            List<String> keys = new ArrayList<>();
            for (Slot slot : slots) keys.add(slot.key);
            return keys;
        }
    }

    private Rows() { }

    /** What cannot be read is left out on its own; empty when nothing is left. */
    static List<Row> parse(JSONArray said) {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; said != null && i < said.length(); i++) {
            JSONObject one = said.optJSONObject(i);
            JSONArray tiles = one == null ? null : one.optJSONArray("tiles");
            if (tiles == null) continue;
            Row row = new Row(one.optString("name").trim());
            for (int j = 0; j < tiles.length(); j++) {
                Object tile = tiles.opt(j);
                if (tile instanceof String && !((String) tile).trim().isEmpty()) row.tiles.add(((String) tile).trim());
                else if (tile instanceof JSONObject) {
                    Own own = new Own((JSONObject) tile);
                    if (!own.name.isEmpty() && !own.input.isEmpty()) row.tiles.add(own);
                }
            }
            if (!row.tiles.isEmpty()) rows.add(row);
        }
        return rows;
    }

    /**
     * Fills the rows with what is there now: apps in the order they come in, each once. An app that is named anywhere is not part of
     * the rest. Rows with nothing in them are left out. When no row takes the rest, it is not shown.
     */
    static List<Filled> fill(List<Row> rows, List<App> apps, List<String> cardKinds, boolean liveTv) {
        Set<String> named = new HashSet<>();
        for (Row row : rows) for (Object tile : row.tiles) if (tile instanceof String) named.add((String) tile);
        Set<String> used = new HashSet<>();
        List<Filled> filled = new ArrayList<>();
        for (int id = 0; id < rows.size(); id++) {
            Row row = rows.get(id);
            Filled to = new Filled(id, row.name);
            for (Object tile : row.tiles) {
                if (tile instanceof Own) {
                    add(to, used, Slot.OWN, "own:" + ((Own) tile).name, (Own) tile, 0);
                } else if (tile.equals(CONTINUE)) {
                    for (int i = 0; i < cardKinds.size(); i++) add(to, used, Slot.CARD, "card:" + (cardKinds.get(i).equals("game") ? "game" : "film"), null, i);
                } else if (tile.equals(LIVE_TV)) {
                    if (liveTv) add(to, used, Slot.LIVE, LIVE_TV, null, 0);
                } else {
                    for (App app : apps) {
                        if (tile.equals(REST) ? !named.contains(app.pkg) : tile.equals(app.pkg)) add(to, used, Slot.APP, app.key, null, 0);
                    }
                }
            }
            if (!to.slots.isEmpty()) filled.add(to);
        }
        return filled;
    }

    private static final Pattern HDMI = Pattern.compile("HDMI\\D*(\\d+)");

    /** Is that the input a tile means: by its HDMI number, the TV's name for it, or the name somebody gave it? */
    static boolean isInput(String wanted, boolean hdmi, String label, CharSequence given) {
        if (wanted.equalsIgnoreCase(label) || given != null && wanted.equalsIgnoreCase(given.toString())) return true;
        String upper = label.toUpperCase(Locale.ROOT);
        Matcher number = HDMI.matcher(hdmi && !upper.contains("HDMI") ? "HDMI " + upper : upper);
        return number.find() && wanted.toUpperCase(Locale.ROOT).replace("HDMI", "").trim().equals(number.group(1));
    }

    private static void add(Filled to, Set<String> used, int kind, String key, Own own, int card) {
        if (used.add(key)) to.slots.add(new Slot(kind, key, own, card));
    }
}
