package com.carsoreo.forestsaver;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LinesTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 23, 4, 5, 0, 0, ZoneId.of("America/Chicago"));
    private static final Run DOT = new Run("  ·  ", Lines.GREY);

    private static Today today(String fields) {
        return Today.parse("{\"day\":\"2026-12-23\"," + fields + "}", NOW.toInstant().toEpochMilli());
    }

    private static String text(List<Run> line) {
        StringBuilder text = new StringBuilder();
        for (Run run : line) text.append(run.text);
        return text.toString();
    }

    @Test
    public void theClock() {
        assertEquals("4:05 AM", text(Lines.clock(NOW, false)));
        assertEquals("12:05 PM", text(Lines.clock(NOW.withHour(12), false)));
        assertEquals("12:05 AM", text(Lines.clock(NOW.withHour(0), false)));
        assertEquals("16:05", text(Lines.clock(NOW.withHour(16), true)));
    }

    @Test
    public void theWeatherLineAsInKodi() {
        assertEquals(Arrays.asList(new Run("Wednesday, December 23", Lines.LIGHT), DOT, new Run("52°F", Lines.LIGHT), DOT,
                new Run("Mostly Cloudy", Lines.LIGHT), DOT, new Run("Chicago", Lines.LIGHT),
                DOT, new Run("Tomorrow 69°F, Rain", Lines.SOFT)),
                Lines.weather(today("\"weather\":\"52°F · Mostly Cloudy · Chicago\",\"tomorrow\":\"Tomorrow 69°F, Rain\""), NOW));
    }

    @Test
    public void theDateAloneWithoutWeather() {
        assertEquals("Wednesday, December 23", text(Lines.weather(null, NOW)));
        assertEquals("Wednesday, December 23", text(Lines.weather(today("\"weather\":\"\""), NOW)));
        assertEquals("Wednesday, December 23", text(Lines.weather(today("\"weather\":\" · \""), NOW)));
        assertEquals("Wednesday, December 23", text(Lines.weather(today("\"weather\":\"52°F\",\"tomorrow\":\"Tomorrow 69°F\""), NOW.plusHours(4))));
        assertEquals("Wednesday, December 23  ·  52°F", text(Lines.weather(today("\"weather\":\"52°F\""), NOW)));
    }

    @Test
    public void aLineOfYourOwn() {
        assertEquals(Arrays.asList(new Run("Tonight", Lines.GREEN), DOT, new Run("Movie night", Lines.WHITE),
                new Run("  ·  Popcorn at eight", Lines.SOFT)),
                Lines.own(today("\"line\":\"Tonight|Movie night | Popcorn at eight\""), NOW));
        assertEquals(Arrays.asList(new Run("Movie night", Lines.WHITE), new Run("  ·  Popcorn at eight", Lines.SOFT)),
                Lines.own(today("\"line\":\"Movie night|Popcorn at eight\""), NOW));
        assertEquals(Collections.singletonList(new Run("Popcorn at eight", Lines.SOFT)), Lines.own(today("\"line\":\"||Popcorn at eight\""), NOW));
        assertEquals("A  ·  B  ·  C|D", text(Lines.own(today("\"line\":\"A|B|C|D\""), NOW)));
    }

    @Test
    public void noLineOfYourOwn() {
        assertTrue(Lines.own(null, NOW).isEmpty());
        assertTrue(Lines.own(today("\"weather\":\"52°F\""), NOW).isEmpty());
        assertTrue(Lines.own(today("\"line\":\" | | \""), NOW).isEmpty());
        assertTrue(Lines.own(today("\"line\":\"Tonight|Movie night\""), NOW.plusDays(1)).isEmpty());
    }

    @Test
    public void theCaption() {
        assertEquals(Collections.singletonList(new Run("Morning Fog", Lines.LIGHT)),
                Lines.caption("Coast_02 - Morning Fog.jpg"));
        assertTrue(Lines.caption("x.jpg").isEmpty());
    }
}
