package com.carsoreo.forestsaver;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The words and colours of the lines at the bottom, as in the Kodi screensaver. */
final class Lines {

    static final int WHITE = 0xFFF3F1EA;
    static final int LIGHT = 0xFFD2D5D3;
    static final int SOFT = 0xFFC0C3C1;
    static final int GREY = 0xFF9A9E9C;
    static final int GREEN = 0xFF5FD39A;

    private static final String DOT = "  ·  ";
    private static final DateTimeFormatter TIME_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter TIME_24 = DateTimeFormatter.ofPattern("H:mm", Locale.US);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);

    private Lines() { }

    static List<Run> clock(ZonedDateTime now, boolean hours24) {
        return Collections.singletonList(new Run((hours24 ? TIME_24 : TIME_12).format(now), WHITE));
    }

    /** The date, and the weather while it holds. */
    static List<Run> weather(Today today, ZonedDateTime now) {
        List<Run> line = new ArrayList<>();
        line.add(new Run(DATE.format(now), LIGHT));
        if (today == null) return line;
        long ms = now.toInstant().toEpochMilli();
        if (today.hasWeather(ms)) {
            for (String part : today.weather.split("·")) {
                if (part.trim().isEmpty()) continue;
                line.add(new Run(DOT, GREY));
                line.add(new Run(part.trim(), LIGHT));
            }
        }
        if (today.hasTomorrow(ms, now.getZone())) {
            line.add(new Run(DOT, GREY));
            line.add(new Run(today.tomorrow, SOFT));
        }
        return line;
    }

    /** Why there is nothing to see yet. */
    static List<Run> note(String text) {
        return Collections.singletonList(new Run(text, SOFT));
    }

    /**
     * A line of your own, "label|name|text": what it is in green, then what matters, then the rest. With fewer parts the
     * first ones are left out. Empty when there is none for today.
     */
    static List<Run> own(Today today, ZonedDateTime now) {
        List<Run> line = new ArrayList<>();
        if (today == null || !today.hasLine(now.toInstant().toEpochMilli(), now.getZone())) return line;
        List<String> parts = new ArrayList<>();
        for (String part : today.line.split("\\|", 3)) {
            if (!part.trim().isEmpty()) parts.add(part.trim());
        }
        if (parts.size() == 3) {
            line.add(new Run(parts.remove(0), GREEN));
            line.add(new Run(DOT, GREY));
        }
        if (parts.size() == 2) line.add(new Run(parts.remove(0), WHITE));
        if (!parts.isEmpty()) line.add(new Run((line.isEmpty() ? "" : DOT) + parts.get(0), SOFT));
        return line;
    }

    static List<Run> caption(String fileName) {
        String caption = Caption.of(fileName);
        return caption.isEmpty() ? Collections.emptyList() : Collections.singletonList(new Run(caption, LIGHT));
    }
}
