package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** The questions to the box, against a small server that says what it is told to say. */
public class GoOnTest {

    private static final String FILM = "{\"kind\":\"show\",\"id\":50,\"name\":\"Jo\",\"under\":\"\",\"season\":5,\"episode\":15,\"at\":46,\"ago\":7200,\"picture\":\"api/still?kind=show&id=50\"}";
    private static final String GAME = "{\"kind\":\"game\",\"id\":\"a b\",\"name\":\"Kart\",\"under\":\"Nintendo 64\",\"ago\":null,\"picture\":\"api/picture?id=a b\"}";
    private static final String BOTH = "{\"on\":null,\"job\":null,\"rows\":[" + FILM + "," + GAME + "]}";

    private ServerSocket server;
    private GoOn box;
    /** Path to "status body"; what is not here is a 404. */
    private final Map<String, String> says = new HashMap<>();
    private final List<String> asked = new ArrayList<>();

    @Before
    public void start() throws Exception {
        listen(0);
        box = new GoOn("http://127.0.0.1:" + server.getLocalPort(), "a_remote=secret");
    }

    private void listen(int port) throws IOException {
        ServerSocket server = this.server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(port), 9);
        Thread thread = new Thread(() -> {
            while (true) {
                try (Socket line = server.accept()) {
                    answer(line);
                } catch (IOException e) {
                    if (server.isClosed()) return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private void answer(Socket line) throws IOException {
        InputStream in = line.getInputStream();
        StringBuilder head = new StringBuilder();
        while (head.indexOf("\r\n\r\n") < 0) head.append((char) in.read());
        String cookie = "", first = head.substring(0, head.indexOf(" HTTP/"));
        int size = 0;
        for (String row : head.toString().split("\r\n")) {
            if (row.toLowerCase().startsWith("content-length:")) size = Integer.parseInt(row.substring(15).trim());
            if (row.toLowerCase().startsWith("cookie:")) cookie = row.substring(7).trim();
        }
        byte[] body = new byte[size];
        for (int at = 0; at < size; ) at += in.read(body, at, size - at);
        synchronized (asked) {
            asked.add(first + " " + cookie + " " + new String(body, StandardCharsets.UTF_8));
        }
        String path = first.split(" ")[1].split("\\?")[0], said = says.getOrDefault(path, "404 {}");
        if (said.equals("proof")) said = proven(new String(body, StandardCharsets.UTF_8), line);
        byte[] text = said.substring(4).getBytes(StandardCharsets.UTF_8);
        String more = said.startsWith("302") ? "Location: http://127.0.0.1:1/elsewhere\r\n" : path.equals("/api/code") ? "Set-Cookie: a_remote=pass-1; Max-Age=5; HttpOnly\r\n" : "";
        OutputStream out = line.getOutputStream();
        out.write(("HTTP/1.0 " + said.substring(0, 3) + " x\r\nContent-Length: " + text.length + "\r\n" + more + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(text);
        out.flush();
    }

    /** What phones.py on the box answers, worked out here a second time. */
    private String proven(String question, Socket line) {
        try {
            JSONObject said = new JSONObject(question);
            String mark = sha("secret");
            if (!said.getString("who").equals(sha("who " + mark))) return "404 {}";
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(mark.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String at = line.getLocalAddress().getHostAddress() + ":" + line.getLocalPort();
            return "200 {\"proof\":\"" + HexFormat.of().formatHex(mac.doFinal((said.getString("sign") + " " + at).getBytes(StandardCharsets.UTF_8))) + "\"}";
        } catch (GeneralSecurityException | JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha(String text) throws GeneralSecurityException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private long now;
    private Object network = "wifi";
    private final Gate gate = new Gate();

    /** As Home asks: only who knows the pass gets it. */
    private GoOn careful(String address) {
        return new GoOn(address, "a_remote=secret", new GoOn.Way() {
            @Override public Object network() { return network; }
            @Override public InetAddress find(Object network, String host) throws IOException { return InetAddress.getByName(host); }
            @Override public HttpURLConnection open(Object network, URL url) throws IOException { return (HttpURLConnection) url.openConnection(); }
            @Override public long now() { return now; }
        }, gate);
    }

    private GoOn careful() {
        return careful("http://127.0.0.1:" + server.getLocalPort());
    }

    /** The paths that were asked for since the last look; none of them with the pass, or all but the proof. */
    private String paths(boolean pass) {
        synchronized (asked) {
            StringBuilder all = new StringBuilder();
            for (String one : asked) {
                String path = one.split(" ")[1];
                assertEquals(one, pass && !path.equals("/api/known"), one.contains("secret"));
                all.append(path.substring(5)).append(' ');
            }
            asked.clear();
            return all.toString().trim();
        }
    }

    @Test
    public void thePassOnlyAfterTheProof() {
        says.put("/api/known", "proof");
        says.put("/api/last", "200 " + BOTH);
        assertEquals(200, careful().last().status);
        now += 20_000;
        assertEquals(200, careful().last().status);
        assertEquals("the second time without asking for it again", "known last last", paths(true));
    }

    @Test
    public void somebodyElseAtTheBoxsAddress() {
        says.put("/api/last", "200 " + BOTH);
        for (String wrong : new String[]{"200 {\"proof\":\"" + "0".repeat(64) + "\"}", "200 {}", "200 <html>", "404 {}", "302 {}"}) {
            says.put("/api/known", wrong);
            assertEquals(wrong, GoOn.STRANGER, careful().last().status);
            assertEquals("known", paths(false));
        }
        says.put("/api/start", "200 {}");
        assertEquals(GoOn.Start.SILENT, careful().start(GoOn.parse(200, BOTH).cards.get(0), new GoOn.Answer[1]));
        assertEquals(GoOn.STRANGER, careful().open(true).status);
        assertNull(careful().picture(GoOn.parse(200, BOTH).cards.get(1)));
        assertFalse(paths(false).matches(".*(start|key|picture).*"));
    }

    @Test
    public void nobodyThere() throws IOException {
        GoOn box = careful();
        server.close();
        assertEquals(0, box.last().status);
        network = null;
        assertEquals("no Wi-Fi", 0, box.last().status);
    }

    @Test
    public void backAfterAGapSomebodyHasToProveItAgain() throws Exception {
        says.put("/api/known", "proof");
        says.put("/api/last", "200 " + BOTH);
        GoOn box = careful();
        assertEquals(200, box.last().status);
        assertEquals("known last", paths(true));
        int port = server.getLocalPort();
        server.close();
        assertEquals(0, box.last().status);
        listen(port);
        says.put("/api/known", "404 {}");
        assertEquals("another one has the address now", GoOn.STRANGER, box.last().status);
        assertEquals("known", paths(false));
        says.put("/api/known", "proof");
        assertEquals("and the box is back", 200, box.last().status);
        assertEquals("known last", paths(true));
        now += 60_000;
        assertEquals("Home was not in front for a while", 200, box.last().status);
        assertEquals("known last", paths(true));
    }

    @Test
    public void anotherAddressOrNetwork() throws IOException {
        says.put("/api/known", "proof");
        says.put("/api/last", "200 " + BOTH);
        assertEquals(200, careful().last().status);
        assertEquals(200, careful("http://127.0.0.2:" + server.getLocalPort()).last().status);
        assertEquals("known last known last", paths(true));
        network = "cable";
        assertEquals(200, careful("http://127.0.0.2:" + server.getLocalPort()).last().status);
        assertEquals("known last", paths(true));
        assertEquals("a name that leads out of the house", 0, careful("http://8.8.8.8:80").last().status);
    }

    @Test
    public void aStrangersEndlessAnswerIsNotRead() {
        says.put("/api/known", "200 " + "{\"a\":".repeat(50_000));      // would take a thread's whole stack to read, and Home with it
        assertEquals(0, careful().last().status);
        assertEquals("known", paths(false));
    }

    @Test
    public void opensKodiOrTheGamesMenuAndStopsNothing() {
        says.put("/api/key", "200 {\"job\":{\"name\":\"Kodi\",\"state\":\"working\"}}");
        assertEquals("Kodi", box.open(true).jobName);
        box.open(false);
        assertTrue(asked.get(0).endsWith("{\"key\":\"kodi\"}"));
        assertTrue(asked.get(1).endsWith("{\"key\":\"menu_open\"}"));
        says.put("/api/key", "409 {\"now\":{\"name\":\"Tetris\"}}");
        assertEquals(409, box.open(true).status);
    }

    @After
    public void stop() throws IOException {
        server.close();
    }

    @Test
    public void addressesAtHomeOnly() {
        assertEquals("http://192.168.1.20:8096", GoOn.clean(" 192.168.1.20 "));
        assertEquals("http://batocera.local:8097", GoOn.clean("HTTP://Batocera.local:8097/"));
        assertEquals("http://batocera:8096", GoOn.clean("batocera"));
        for (String no : new String[]{null, "", "8.8.8.8", "example.com", "192.168.1.20.example.com", "https://192.168.1.20", "ftp://batocera",
                "me@192.168.1.20", "192.168.1.20/x", "192.168.1.20?x", "a b", "http://"}) assertNull(no, GoOn.clean(no));
    }

    @Test
    public void whatThereIsToGoOnWith() {
        says.put("/api/last", "200 " + BOTH);
        GoOn.Answer answer = box.last();
        assertEquals(2, answer.cards.size());
        GoOn.Card film = answer.cards.get(0), game = answer.cards.get(1);
        assertEquals("Jo  S5 E15", film.nameOnBox());
        assertEquals(46, film.percent);
        assertEquals(7200, film.ago);
        assertFalse(film.isGame() || film.on);
        assertEquals("Kart", game.nameOnBox());
        assertEquals(-1, game.ago);
        assertTrue(asked.get(0).startsWith("GET /api/last a_remote=secret"));
    }

    @Test
    public void whatIsOnIsACardToo() {
        GoOn.Answer answer = GoOn.parse(200, "{\"on\":{\"kind\":\"game\",\"name\":\"Kart\",\"paused\":true,\"starting\":false},\"rows\":[]}");
        assertTrue(answer.cards.size() == 1 && answer.cards.get(0).on && answer.cards.get(0).paused);
    }

    @Test
    public void oddAnswersAreNoCards() {
        assertEquals(0, GoOn.parse(200, "<html>").status);
        assertEquals(0, GoOn.parse(200, "[]").status);
        assertTrue(GoOn.parse(200, "{\"rows\":[1,null,{},{\"name\":\"x\"},{\"id\":1}],\"on\":5,\"job\":[]}").cards.isEmpty());
        assertEquals(2, GoOn.parse(200, "{\"rows\":[" + GAME + "," + GAME + "," + GAME + "]}").cards.size());
        GoOn.Card odd = GoOn.parse(200, "{\"rows\":[{\"id\":1,\"name\":\"a\\u202Eb\\n" + "x".repeat(500) + "\",\"at\":900,\"ago\":-5}]}").cards.get(0);
        assertEquals(120, odd.name.length());
        assertTrue(odd.name.startsWith("abx") && odd.percent == 100 && odd.ago == -1);
    }

    @Test
    public void startsIt() {
        says.put("/api/start", "200 {}");
        GoOn.Card film = GoOn.parse(200, BOTH).cards.get(0);
        assertEquals(GoOn.Start.STARTED, box.start(film, new GoOn.Answer[1]));
        assertEquals(1, asked.size());
        assertTrue(asked.get(0).contains("\"season\":5") && asked.get(0).contains("\"resume\":true") && asked.get(0).contains("\"id\":\"50\""));
        assertFalse(GoOn.wish(GoOn.parse(200, BOTH).cards.get(1)).optBoolean("resume"));
    }

    @Test
    public void aSecondPressFindsItStarting() {
        says.put("/api/start", "423 {\"error\":\"Still starting\"}");
        says.put("/api/last", "200 {\"on\":{\"kind\":\"\",\"name\":\"Jo  S5 E15\",\"starting\":true},\"rows\":[]}");
        assertEquals(GoOn.Start.STARTED, box.start(GoOn.parse(200, BOTH).cards.get(0), new GoOn.Answer[1]));
    }

    @Test
    public void somebodyElsesGameIsLeftAlone() {
        says.put("/api/start", "409 {\"now\":{\"name\":\"Tetris\"}}");
        says.put("/api/last", "200 {\"on\":{\"kind\":\"game\",\"name\":\"Tetris\"},\"rows\":[]}");
        GoOn.Answer[] after = new GoOn.Answer[1];
        assertEquals(GoOn.Start.REFUSED, box.start(GoOn.parse(200, BOTH).cards.get(0), after));
        assertEquals("Tetris", after[0].cards.get(0).name);
        assertEquals(1, asked.stream().filter(a -> a.startsWith("POST")).count());
    }

    @Test
    public void aGameThatIsGoneSaysSo() {
        says.put("/api/start", "404 {\"error\":\"The game is gone\"}");
        says.put("/api/last", "200 " + BOTH);
        GoOn.Answer[] after = new GoOn.Answer[1];
        assertEquals(GoOn.Start.REFUSED, box.start(GoOn.parse(200, BOTH).cards.get(1), after));
        assertEquals("The game is gone", after[0].error);
    }

    @Test
    public void aBoxThatIsOff() throws IOException {
        server.close();
        GoOn.Answer[] after = new GoOn.Answer[1];
        assertEquals(0, box.last().status);
        assertEquals(GoOn.Start.SILENT, box.start(GoOn.parse(200, BOTH).cards.get(0), after));
        assertEquals(0, after[0].status);
    }

    @Test
    public void thePassStaysAtTheBox() {
        says.put("/api/last", "302 {}");
        assertEquals(302, box.last().status);
        assertEquals(1, asked.size());
    }

    @Test
    public void letInWithACode() {
        String[] why = {null};
        says.put("/api/code", "403 {\"error\":\"Wrong code\"}");
        assertNull(box.letIn("000000", why));
        assertEquals("Wrong code", why[0]);
        says.put("/api/code", "200 {}");
        assertEquals("a_remote=pass-1", box.letIn("123456", why));
        says.put("/api/input", "200 {\"input\":null,\"found\":2}");
        assertEquals(2, box.hdmi());
    }

    @Test
    public void aUsedCodeInTheFieldDoesNotLockOut() {
        String[] why = {null};
        says.put("/api/code", "403 {\"error\":\"Too old\"}");
        assertEquals("pass-0", box.pass("123456", "pass-0", why));
        assertNull(box.pass("123456", "", why));
        assertEquals("Too old", why[0]);
        says.put("/api/code", "200 {}");
        assertEquals("a_remote=pass-1", box.pass("123456", "pass-0", why));      // let in anew
        int before = asked.size();
        assertEquals("pass-0", box.pass("", "pass-0", why));
        assertEquals(before, asked.size());
    }

    @Test
    public void theSecondLineIsNeverCut() {
        List<String> parts = List.of("S2 E3", "24 min ago", "46%");
        assertEquals("S2 E3 \u00B7 24 min ago \u00B7 46%", GoOn.fitting(parts, 24, String::length));
        assertEquals("S2 E3 \u00B7 24 min ago", GoOn.fitting(parts, 23, String::length));
        assertEquals("S2 E3", GoOn.fitting(parts, 3, String::length));
        assertEquals("", GoOn.fitting(List.of(), 9, String::length));
    }

    @Test
    public void theRoomForTheCards() {
        assertEquals(360, GoOn.top(360, 242, 524, 136));
        assertEquals(293, GoOn.top(438, 293, 495, 160));        // large text: in the place of the line of one's own
        assertEquals(-1, GoOn.top(438, 293, 400, 160));
    }

    @Test
    public void picturesComeFromTheBoxOnly() {
        says.put("/api/picture", "200 abc");
        assertArrayEquals("abc".getBytes(StandardCharsets.UTF_8), box.picture(GoOn.parse(200, BOTH).cards.get(1)));
        assertNull(box.picture(GoOn.parse(200, BOTH).cards.get(0)));       // 404
        int before = asked.size();
        assertNull(box.picture(GoOn.parse(200, "{\"rows\":[{\"id\":1,\"name\":\"x\",\"picture\":\"https://image.example/x.jpg\"}]}").cards.get(0)));
        assertEquals(before, asked.size());
    }
}
