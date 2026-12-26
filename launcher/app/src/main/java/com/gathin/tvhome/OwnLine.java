package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;

/** A line of your own under the clock, from a theme's "lines" ("label|name|text"): one a day, starting over at the end. */
final class OwnLine {
    private OwnLine() { }

    /** {upper row, lower row} for this day, or null without one. With fewer than three parts the label goes first. */
    static String[] forDay(List<String> lines, long epochDay) {
        if (lines.isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        for (String part : lines.get((int) Math.floorMod(epochDay, (long) lines.size())).split("\\|", 3)) {
            if (!part.trim().isEmpty()) parts.add(part.trim());
        }
        if (parts.isEmpty()) return null;
        if (parts.size() == 3) return new String[]{parts.get(0) + "  ·  " + parts.get(1), parts.get(2)};
        return new String[]{parts.get(0), parts.size() == 2 ? parts.get(1) : ""};
    }
}
