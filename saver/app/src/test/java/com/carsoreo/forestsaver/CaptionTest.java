package com.carsoreo.forestsaver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CaptionTest {

    @Test
    public void aTitleStandsBehindTheNumber() {
        assertEquals("Morning Fog", Caption.of("Coast_02 - Morning Fog.jpg"));
        assertEquals("Red Barn", Caption.of("My farm_66 - Red Barn.jpg"));
        assertEquals("St. Mary - Dusk", Caption.of("A_1 - St. Mary - Dusk.jpeg"));
    }

    @Test
    public void aDateGivesItsMonth() {
        assertEquals("May 2026", Caption.of("5-4-2026_0123.jpg"));
        assertEquals("December 2024", Caption.of("12-31-2024.jpg"));
    }

    @Test
    public void otherNamesTellNothing() {
        assertEquals("", Caption.of("0123.jpg"));
        assertEquals("", Caption.of("13-4-2026_x.jpg"));
        assertEquals("", Caption.of("0-4-2026_x.jpg"));
        assertEquals("", Caption.of("5-4-20261_x.jpg"));
        assertEquals("", Caption.of("trip 5-4-2026_x.jpg"));
        assertEquals("", Caption.of(""));
    }
}
