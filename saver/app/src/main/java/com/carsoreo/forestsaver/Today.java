package com.carsoreo.forestsaver;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What today.json says, and for how long it holds. Texts that are missing are empty. */
final class Today {

    private static final long WEATHER_HOLDS_MS = 3 * 60 * 60_000L;
    /** The TV sets its clock a moment after it starts; a little into the future is not old. */
    private static final long CLOCK_SLACK_MS = 5 * 60_000L;
    private static final int MOST_PHOTOS = 500;
    /** Of one photo; larger ones are not worth it on a TV, and are left out. */
    static final int LARGEST_PHOTO = 10 << 20;
    /** Of all photos together: a TV has little room. */
    private static final long MOST_BYTES = 500L << 20;

    /** A line of your own, "label|name|text". */
    final String line;
    final String weather;
    final String tomorrow;
    final List<Photo> photos;
    /** When it was fetched. */
    final long at;
    /** When the server asked for the weather, by its clock; {@link #at} when it does not tell. */
    private final long weatherAt;
    /** The day the server wrote it for; null when it does not tell. */
    private final LocalDate day;

    private Today(JSONObject json, long at) {
        this.at = at;
        line = text(json, "line");
        weather = text(json, "weather");
        tomorrow = text(json, "tomorrow");
        day = day(text(json, "day"));
        photos = photos(json.optJSONArray("photos"));
        long asked = json.optLong("weather_at") * 1000;
        weatherAt = asked > 0 ? asked : at;
    }

    /** Null when the text is not a JSON object. */
    static Today parse(String text, long at) {
        try {
            return new Today(new JSONObject(text), at);
        } catch (JSONException e) {
            return null;
        }
    }

    boolean hasWeather(long now) {
        long age = now - weatherAt;
        return !weather.isEmpty() && age >= -CLOCK_SLACK_MS && age <= WEATHER_HOLDS_MS;
    }

    /** "Tomorrow" is only right on the day it was said. */
    boolean hasTomorrow(long now, ZoneId zone) {
        return !tomorrow.isEmpty() && hasWeather(now) && isFrom(now, zone);
    }

    boolean hasLine(long now, ZoneId zone) {
        return !line.isEmpty() && isFrom(now, zone);
    }

    private boolean isFrom(long now, ZoneId zone) {
        LocalDate from = day != null ? day : Instant.ofEpochMilli(at).atZone(zone).toLocalDate();
        return from.equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
    }

    private static String text(JSONObject json, String key) {
        return json.isNull(key) ? "" : json.optString(key).replaceAll("\\s+", " ").trim();
    }

    private static LocalDate day(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static List<Photo> photos(JSONArray list) {
        Map<String, Photo> photos = new LinkedHashMap<>();
        long bytes = 0;
        for (int i = 0; list != null && i < list.length() && photos.size() < MOST_PHOTOS; i++) {
            JSONObject photo = list.optJSONObject(i);
            if (photo == null || photo.isNull("name")) continue;
            String name = photo.optString("name");
            long size = photo.optLong("size");
            if (!Photo.isSafe(name) || photos.containsKey(name) || size > LARGEST_PHOTO || bytes + size > MOST_BYTES) continue;
            bytes += Math.max(0, size);
            photos.put(name, new Photo(name, size));
        }
        return Collections.unmodifiableList(new ArrayList<>(photos.values()));
    }
}
