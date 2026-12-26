package com.carsoreo.forestsaver;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TodayTest {

    private static final ZoneId ZONE = ZoneId.of("America/Chicago");
    private static final String FULL = "{\"day\":\"2026-12-23\",\"line\":\"Tonight|Movie night|Popcorn at eight\","
            + "\"weather\":\"52°F · Mostly Cloudy · Chicago\",\"tomorrow\":\"Tomorrow 69°F, Rain\",\"photos\":["
            + "{\"name\":\"Coast_02 - Morning Fog.jpg\",\"size\":393216},{\"name\":\"b.jpg\"}]}";

    private static long ms(int day, int hour, int minute) {
        return ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, ZONE).toInstant().toEpochMilli();
    }

    @Test
    public void readsAll() {
        Today t = Today.parse(FULL, ms(23, 12, 0));
        assertEquals("Tonight|Movie night|Popcorn at eight", t.line);
        assertEquals("52°F · Mostly Cloudy · Chicago", t.weather);
        assertEquals("Tomorrow 69°F, Rain", t.tomorrow);
        assertEquals(2, t.photos.size());
        assertEquals("Coast_02 - Morning Fog.jpg", t.photos.get(0).name);
        assertEquals(393216, t.photos.get(0).size);
        assertEquals(0, t.photos.get(1).size);
    }

    @Test
    public void everyFieldMayBeMissingNullOrOfAnotherKind() {
        for (String json : new String[]{"{}", "{\"line\":null,\"weather\":\"\",\"day\":null,\"photos\":null}",
                "{\"line\":\"  \",\"day\":\"soon\",\"photos\":\"none\"}", "{\"photos\":[null,3,{},{\"name\":null},{\"name\":\"\"}]}"}) {
            Today t = Today.parse(json, ms(23, 12, 0));
            assertEquals(json, "", t.line + t.weather + t.tomorrow);
            assertTrue(json, t.photos.isEmpty());
            assertFalse(json, t.hasLine(ms(23, 12, 0), ZONE));
            assertFalse(json, t.hasWeather(ms(23, 12, 0)));
        }
    }

    @Test
    public void weatherIsAsOldAsTheServerSays() {
        Today t = Today.parse("{\"weather\":\"52\",\"weather_at\":" + ms(23, 9, 0) / 1000 + "}", ms(23, 11, 30));
        assertTrue(t.hasWeather(ms(23, 11, 59)));
        assertFalse(t.hasWeather(ms(23, 12, 1)));
    }

    @Test
    public void onlyAsManyPhotosAsTheTvHasRoomFor() {
        StringBuilder json = new StringBuilder("{\"photos\":[{\"name\":\"huge.jpg\",\"size\":20000000}");
        for (int i = 0; i < 80; i++) json.append(",{\"name\":\"").append(i).append(".jpg\",\"size\":10000000}");
        assertEquals(52, Today.parse(json + "]}", 0).photos.size());
    }

    @Test
    public void whatIsNotJsonIsNothing() {
        assertNull(Today.parse("", 0));
        assertNull(Today.parse("<html>Not found</html>", 0));
        assertNull(Today.parse("[1]", 0));
        assertNull(Today.parse(FULL.substring(0, 60), 0));
    }

    @Test
    public void namesThatLeadOutOfTheFolderAreLeftOut() {
        Today t = Today.parse("{\"photos\":[{\"name\":\"../a.jpg\"},{\"name\":\"a/b.jpg\"},{\"name\":\"a\\\\b.jpg\"},{\"name\":\".a.jpg\"},"
                + "{\"name\":\"a.sh\"},{\"name\":\"a.jpg.part\"},{\"name\":\"ok.JPG\"},{\"name\":\"ok.JPG\"}]}", 0);
        assertEquals(1, t.photos.size());
        assertEquals("ok.JPG", t.photos.get(0).name);
    }

    @Test
    public void theWeatherHoldsForThreeHours() {
        Today t = Today.parse(FULL, ms(23, 12, 0));
        assertTrue(t.hasWeather(ms(23, 12, 0)));
        assertTrue(t.hasWeather(ms(23, 15, 0)));
        assertFalse(t.hasWeather(ms(23, 15, 1)));
        assertTrue("clock set back a little", t.hasWeather(ms(23, 11, 57)));
        assertFalse("clock not set yet", t.hasWeather(ms(1, 0, 0)));
    }

    @Test
    public void lineAndTomorrowOnlyOnTheirDay() {
        Today t = Today.parse(FULL, ms(23, 23, 50));
        assertTrue(t.hasLine(ms(23, 23, 59), ZONE));
        assertTrue(t.hasTomorrow(ms(23, 23, 59), ZONE));
        assertFalse(t.hasLine(ms(24, 0, 0), ZONE));
        assertFalse(t.hasTomorrow(ms(24, 0, 0), ZONE));
        assertTrue(t.hasWeather(ms(24, 0, 0)));
        assertFalse("fetched today, but still yesterday's line", Today.parse(FULL, ms(24, 0, 2)).hasLine(ms(24, 0, 3), ZONE));
    }

    @Test
    public void withoutADayTheDayItWasFetchedCounts() {
        Today t = Today.parse("{\"line\":\"Movie night\"}", ms(23, 12, 0));
        assertTrue(t.hasLine(ms(23, 23, 0), ZONE));
        assertFalse(t.hasLine(ms(24, 1, 0), ZONE));
    }
}
