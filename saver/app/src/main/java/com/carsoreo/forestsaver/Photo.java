package com.carsoreo.forestsaver;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** A photo in the server's list. */
final class Photo {

    /** Bytes; with the ending of an unfinished download it still fits into the 255 a file name may have. */
    private static final int LONGEST_NAME = 240;

    final String name;
    /** In bytes; 0 when the server does not tell. */
    final long size;

    Photo(String name, long size) {
        this.name = name;
        this.size = Math.max(0, size);
    }

    static boolean isPhoto(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png");
    }

    /** Names become files in the cache, so nothing that leads out of its folder. */
    static boolean isSafe(String name) {
        return isPhoto(name) && !name.startsWith(".") && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && name.indexOf('\0') < 0 && name.getBytes(StandardCharsets.UTF_8).length <= LONGEST_NAME;
    }
}
