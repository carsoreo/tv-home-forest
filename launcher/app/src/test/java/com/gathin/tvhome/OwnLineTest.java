package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class OwnLineTest {
    private final List<String> lines = Arrays.asList("Tonight | Movie night | Popcorn at eight", "Laundry|Before noon", "Rest");

    private static String[] of(String line) {
        return OwnLine.forDay(Collections.singletonList(line), 20000);
    }

    @Test public void oneLineADayAndOverAgain() {
        assertArrayEquals(new String[]{"Tonight  ·  Movie night", "Popcorn at eight"}, OwnLine.forDay(lines, 0));
        assertArrayEquals(new String[]{"Laundry", "Before noon"}, OwnLine.forDay(lines, 1));
        assertArrayEquals(new String[]{"Rest", ""}, OwnLine.forDay(lines, 2));
        assertArrayEquals(new String[]{"Tonight  ·  Movie night", "Popcorn at eight"}, OwnLine.forDay(lines, 3));
        assertArrayEquals(new String[]{"Rest", ""}, OwnLine.forDay(lines, -1));
    }

    @Test public void theTextMayHoldMoreBars() {
        assertArrayEquals(new String[]{"A  ·  B", "C | D"}, of("A|B|C | D"));
    }

    @Test public void emptyPartsAreLeftOut() {
        assertArrayEquals(new String[]{"Movie night", "Popcorn at eight"}, of("|Movie night|Popcorn at eight"));
        assertArrayEquals(new String[]{"Tonight", "Movie night"}, of("Tonight|Movie night|"));
    }

    @Test public void offWithoutALine() {
        assertNull(OwnLine.forDay(Collections.emptyList(), 5));
        assertNull(of(""));
        assertNull(of(" | | "));
    }
}
