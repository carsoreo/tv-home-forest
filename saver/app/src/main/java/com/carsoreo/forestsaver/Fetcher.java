package com.carsoreo.forestsaver;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the cache like the server for as long as the screensaver runs. Runs in a thread of its own; when the server does not answer
 * it tries again later, and nobody is told.
 */
final class Fetcher implements Runnable {

    /** Called in the fetcher's thread. */
    interface Listener {
        void onToday(Today today);

        void onPhoto();
    }

    private static final long REFRESH_MIN = 15;
    private static final int CONNECT_MS = 5_000;
    private static final int READ_MS = 10_000;
    private static final int LARGEST_JSON = 1 << 20;
    /** So many photos in a row without an answer: the server or the Wi-Fi is off, the rest can wait. */
    private static final int GIVE_UP_AFTER = 3;

    /** The fetcher of the last dream may still wait for an answer when the next one starts: they share the files. */
    private static final Object ONE_AT_A_TIME = new Object();

    private final Cache cache;
    private final String address;
    private final CountDownLatch stopped = new CountDownLatch(1);
    /** Null once stopped, so that a slow answer does not keep an ended dream in memory. */
    private volatile Listener listener;

    Fetcher(Cache cache, String address, Listener listener) {
        this.cache = cache;
        this.address = address;
        this.listener = listener;
    }

    void stop() {
        listener = null;
        stopped.countDown();
    }

    @Override
    public void run() {
        tell(cache.today());
        if (address.isEmpty()) return;          // nobody has typed one yet
        int failures = 0;
        try {
            do {
                failures = round() ? 0 : failures + 1;
            } while (!stopped.await(waitMs(failures, ZonedDateTime.now()), TimeUnit.MILLISECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Until the next look; two minutes after midnight there is one in any case, for the new day's line. */
    static long waitMs(int failures, ZonedDateTime now) {
        long newDay = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.getZone())).toMillis() + TimeUnit.MINUTES.toMillis(2);
        return Math.min(TimeUnit.MINUTES.toMillis(waitMinutes(failures)), newDay);
    }

    /** 15 minutes when all went well; after a failure 1, 2, 4, 8 and then 15 too. */
    static long waitMinutes(int failures) {
        return failures == 0 || failures > 4 ? REFRESH_MIN : 1L << (failures - 1);
    }

    /** One look at the server: today.json, then the photos that are missing here. True when nothing is left to fetch. */
    boolean round() {
        synchronized (ONE_AT_A_TIME) {
            if (isStopped()) return false;
            Today today;
            try {
                ByteArrayOutputStream json = new ByteArrayOutputStream();
                if (!get(Address.today(address), json, LARGEST_JSON, 0)) return false;
                today = Today.parse(new String(json.toByteArray(), StandardCharsets.UTF_8), System.currentTimeMillis());
                if (today == null || isStopped()) return false;
                tell(today);
                cache.clean(today.photos);          // first: on a full disk this makes the room
                cache.saveToday(json.toByteArray());
            } catch (IOException e) {
                return false;
            }
            return photos(today);
        }
    }

    private boolean photos(Today today) {
        boolean all = true;
        int unanswered = 0;
        for (Photo photo : today.photos) {
            if (isStopped()) return false;
            if (cache.has(photo)) continue;
            try {
                cache.save(photo.name, out -> {
                    if (!get(Address.photo(address, photo.name), out, Today.LARGEST_PHOTO, photo.size)) throw new Refused();
                });
                unanswered = 0;
                Listener l = listener;
                if (l != null) l.onPhoto();
            } catch (Refused e) {
                all = false;
                unanswered = 0;
            } catch (IOException e) {
                all = false;
                if (++unanswered == GIVE_UP_AFTER) return false;
            }
        }
        return all;
    }

    /** The server answered, but not with this photo. */
    private static final class Refused extends IOException {
    }

    /** False when the server answers with something else than the whole file; size 0 when it is not known. */
    private boolean get(String url, OutputStream out, int largest, long size) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(CONNECT_MS);
            connection.setReadTimeout(READ_MS);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
            long announced = connection.getContentLengthLong();
            long read = 0;
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[16384];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    read += n;
                    if (read > largest) return false;
                    if (isStopped()) throw new IOException("stopped");
                    out.write(buffer, 0, n);
                }
            }
            if (announced >= 0 && read != announced) throw new IOException("broken off");
            return read > 0 && (size == 0 || size == read);
        } finally {
            connection.disconnect();
        }
    }

    private boolean isStopped() {
        return stopped.getCount() == 0;
    }

    private void tell(Today today) {
        Listener l = listener;
        if (l != null && today != null) l.onToday(today);
    }
}
