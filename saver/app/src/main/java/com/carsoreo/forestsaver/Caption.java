package com.carsoreo.forestsaver;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the name of a photo tells: "Coast_02 - Morning Fog.jpg" its title, "5-4-2026_0123.jpg" its month.
 * The same rules as caption() in the screensaver of the Forest theme for Kodi.
 */
final class Caption {

    private static final Pattern TITLE = Pattern.compile("_[0-9]+ - (.+)$");
    private static final Pattern DATE = Pattern.compile("^([0-9]{1,2})-[0-9]{1,2}-([0-9]{4})(?:_|$)");
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};

    private Caption() { }

    /** The caption, or an empty string when the name tells nothing. */
    static String of(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String name = dot < 0 ? fileName : fileName.substring(0, dot);
        Matcher title = TITLE.matcher(name);
        if (title.find()) return title.group(1).trim();
        Matcher date = DATE.matcher(name);
        if (!date.find()) return "";
        int month = Integer.parseInt(date.group(1));
        return month >= 1 && month <= 12 ? MONTHS[month - 1] + " " + date.group(2) : "";
    }
}
