package com.carsoreo.forestsaver;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The cache and the fetcher against a small web server on this computer. */
public class FetcherTest {

    private static final String TITLED = "Coast_02 - Morning Fog.jpg";

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private final Map<String, byte[]> served = new ConcurrentHashMap<>();
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final List<String> told = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean breakOff;
    private ServerSocket server;
    private Cache cache;
    private Fetcher fetcher;

    @Before
    public void start() throws IOException {
        server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread thread = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                    answer(socket);
                } catch (IOException e) {
                    // the test is over, or the client hung up
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        cache = new Cache(folder.getRoot());
        fetcher = fetcher();
    }

    @After
    public void stop() throws IOException {
        server.close();
    }

    private Fetcher fetcher() {
        return new Fetcher(cache, "http://127.0.0.1:" + server.getLocalPort(), new Fetcher.Listener() {
            @Override
            public void onToday(Today today) {
                told.add("today " + today.line);
            }

            @Override
            public void onPhoto() {
                told.add("photo");
            }
        });
    }

    private void answer(Socket socket) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
        String path = in.readLine().split(" ")[1];
        while (!in.readLine().isEmpty()) { }
        asked.add(path);
        byte[] body = served.get(path);
        OutputStream out = socket.getOutputStream();
        String head = body == null ? "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                : "HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        if (body != null) out.write(body, 0, breakOff && path.startsWith("/photos/") ? body.length / 2 : body.length);
        out.flush();
    }

    private void list(String... namesAndSizes) {
        StringBuilder photos = new StringBuilder();
        for (String entry : namesAndSizes) {
            String[] nameAndSize = entry.split("=");
            if (photos.length() > 0) photos.append(',');
            photos.append("{\"name\":\"").append(nameAndSize[0]).append("\",\"size\":").append(nameAndSize[1]).append('}');
        }
        served.put("/today.json", ("{\"line\":\"New\",\"photos\":[" + photos + "]}").getBytes(StandardCharsets.UTF_8));
    }

    private void assertCached(String... names) {
        assertEquals(new TreeSet<>(Arrays.asList(names)), new TreeSet<>(cache.names()));
    }

    @Test
    public void fetchesWhatIsMissingAndOnlyThat() {
        list(TITLED + "=3000", "b.jpg=5");
        served.put("/photos/Coast_02%20-%20Morning%20Fog.jpg", new byte[3000]);
        served.put("/photos/b.jpg", new byte[5]);
        assertNull(cache.today());
        assertTrue(fetcher.round());
        assertCached(TITLED, "b.jpg");
        assertEquals(3000, cache.file(TITLED).length());
        assertEquals(Arrays.asList("today New", "photo", "photo"), told);
        assertEquals("New", cache.today().line);

        asked.clear();
        assertTrue(fetcher.round());
        assertEquals(Collections.singletonList("/today.json"), asked);
    }

    @Test
    public void aPhotoOfAnotherSizeIsFetchedAgain() {
        list("a.jpg=5");
        served.put("/photos/a.jpg", new byte[5]);
        assertTrue(fetcher.round());
        list("a.jpg=7");
        served.put("/photos/a.jpg", new byte[7]);
        assertTrue(fetcher.round());
        assertEquals(7, cache.file("a.jpg").length());
    }

    @Test
    public void photosNoLongerListedGoButNeverAll() throws IOException {
        cache.save("old.jpg", out -> out.write(1));
        assertTrue(new File(folder.getRoot(), "photos/left.jpg.part").createNewFile());

        list();
        assertTrue(fetcher.round());
        assertCached("old.jpg");
        served.put("/today.json", "not json".getBytes(StandardCharsets.UTF_8));
        assertFalse(fetcher.round());
        assertCached("old.jpg");

        list("new.jpg=1");
        served.put("/photos/new.jpg", new byte[1]);
        assertTrue(fetcher.round());
        assertCached("new.jpg");
        assertEquals(1, new File(folder.getRoot(), "photos").list().length);
    }

    @Test
    public void onePhotoThatIsNotThereDoesNotHoldUpTheOthers() {
        list("gone.jpg=1", "gone2.jpg=1", "gone3.jpg=1", "short.jpg=9", "b.jpg=5");
        served.put("/photos/short.jpg", new byte[4]);
        served.put("/photos/b.jpg", new byte[5]);
        assertFalse(fetcher.round());
        assertCached("b.jpg");
    }

    @Test
    public void halfAPhotoIsNotKeptAndThreeInARowAreEnough() {
        list("a.jpg=100", "b.jpg=100", "c.jpg=100", "d.jpg=100");
        for (String name : new String[]{"a", "b", "c", "d"}) served.put("/photos/" + name + ".jpg", new byte[100]);
        breakOff = true;
        assertFalse(fetcher.round());
        assertCached();
        assertEquals(0, new File(folder.getRoot(), "photos").list().length);
        assertEquals(4, asked.size());
        breakOff = false;
        assertTrue(fetcher.round());
        assertCached("a.jpg", "b.jpg", "c.jpg", "d.jpg");
    }

    @Test
    public void whenTheServerIsOffTheCacheStays() throws IOException {
        cache.save("a.jpg", out -> out.write(1));
        cache.saveToday("{\"line\":\"Old\"}".getBytes(StandardCharsets.UTF_8));
        server.close();
        assertFalse(fetcher.round());
        assertCached("a.jpg");
        assertEquals("Old", cache.today().line);
    }

    @Test(timeout = 20_000)
    public void tellsTheCachedDayFirstAndEndsWhenStopped() throws Exception {
        cache.saveToday("{\"line\":\"Old\"}".getBytes(StandardCharsets.UTF_8));
        list();
        for (int i = 0; i < 100; i++) {
            told.clear();
            Fetcher f = fetcher();
            Thread thread = new Thread(f);
            thread.start();
            if (i == 0) {
                while (told.size() < 2) Thread.sleep(5);
                assertEquals(Arrays.asList("today Old", "today New"), told);
            }
            f.stop();
            thread.join();
        }
    }

    @Test(timeout = 20_000)
    public void withoutAnAddressThereIsOnlyTheCache() throws IOException {
        cache.saveToday("{\"line\":\"Old\"}".getBytes(StandardCharsets.UTF_8));
        new Fetcher(cache, "", new Fetcher.Listener() {
            @Override
            public void onToday(Today today) {
                told.add("today " + today.line);
            }

            @Override
            public void onPhoto() {
                told.add("photo");
            }
        }).run();
        assertEquals(Collections.singletonList("today Old"), told);
    }

    @Test
    public void looksAgainWhenTheDayIsNew() {
        java.time.ZonedDateTime night = java.time.ZonedDateTime.of(2026, 12, 23, 23, 55, 0, 0, java.time.ZoneId.of("America/Chicago"));
        assertEquals(7 * 60_000, Fetcher.waitMs(0, night));
        assertEquals(15 * 60_000, Fetcher.waitMs(0, night.minusHours(5)));
        assertEquals(60_000, Fetcher.waitMs(1, night));
    }

    @Test
    public void triesAgainSoonerAfterAFailure() {
        long[] minutes = {15, 1, 2, 4, 8, 15, 15};
        for (int failures = 0; failures < minutes.length; failures++) {
            assertEquals(minutes[failures], Fetcher.waitMinutes(failures));
        }
        assertEquals(15, Fetcher.waitMinutes(1000));
    }
}
