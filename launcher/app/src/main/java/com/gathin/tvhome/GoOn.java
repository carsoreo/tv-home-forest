package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The phone remote of a Batocera box, asked what there is to go on with and told to start it (docs/continue.md). It lets the
 * TV in once, like a phone, with a code that the box shows. Everything here waits for the network: never on the main thread.
 */
class GoOn {

    /** One thing to go on with, or the one that is on. */
    static final class Card {
        final String kind, id, name, under, picture;
        final int season, episode, percent;
        /** Seconds since it was left; -1 when the box cannot say. */
        final long ago;
        final boolean on, paused, starting;

        private Card(JSONObject said, boolean on) {
            this.on = on;
            kind = said.optString("kind");
            id = said.optString("id");
            name = line(said.optString("name"));
            under = line(said.optString("under"));
            picture = said.optString("picture");
            season = said.optInt("season");
            episode = said.optInt("episode");
            percent = Math.max(0, Math.min(100, said.optInt("at")));
            ago = said.isNull("ago") ? -1 : Math.max(-1, said.optLong("ago", -1));
            paused = said.optBoolean("paused");
            starting = said.optBoolean("starting");
        }

        private Card(Card on, Card same) {
            this.on = on.on;
            // While it starts the box does not say what it is.
            kind = on.kind.isEmpty() ? same.isGame() ? "game" : "film" : on.kind;
            id = on.id;
            name = on.name;
            under = on.under;
            picture = same.picture;
            season = on.season;
            episode = on.episode;
            percent = on.percent;
            ago = on.ago;
            paused = on.paused;
            starting = on.starting;
        }

        /** This one that is on, with the picture of the one it was before. */
        Card like(Card same) {
            return new Card(this, same);
        }

        boolean isGame() {
            return kind.equals("game");
        }

        /** What the box calls it while it is on. */
        String nameOnBox() {
            return kind.equals("show") ? name + "  S" + season + " E" + episode : name;
        }
    }

    /** What the box says: the cards, and how far it is with what it was told to do last. */
    static final class Answer {
        /** 200, another number of HTTP's, 0 when nothing came back, or STRANGER. */
        final int status;
        final List<Card> cards = new ArrayList<>();
        String jobName = "", jobState = "", jobText = "", error = "";

        private Answer(int status) {
            this.status = status;
        }
    }

    /** The status when somebody answers at the box's address who does not know the pass, or a box from before it could show that it does. */
    static final int STRANGER = -1;

    private static final class Stranger extends IOException { }

    /** The network that the TV is in, and a line over that one and no other. */
    interface Way {
        /** Null when there is none that a box at home could be in. */
        Object network();

        InetAddress find(Object network, String host) throws IOException;

        HttpURLConnection open(Object network, URL url) throws IOException;

        /** Milliseconds that go on while the TV sleeps. */
        long now();
    }

    enum Start { STARTED, REFUSED, SILENT }

    private static final class Reply {
        int status;
        byte[] body = new byte[0];
        String cookie;
    }

    private static final int PORT = 8096;
    private static final int MOST_CARDS = 2;
    private static final int CONNECT_MS = 2_000, READ_MS = 6_000;
    private static final int LARGEST_JSON = 1 << 18, LARGEST_PROOF = 1 << 10, LARGEST_PICTURE = 6 << 20;
    /** The cookie that lets the TV in, "name=value", under the name that the box gives it. The value alone is the secret. */
    private static final Pattern PASS = Pattern.compile("^([A-Za-z0-9_-]{1,40}=[A-Za-z0-9_-]{1,100})(?:;|$)");
    private static final Pattern AT_HOME = Pattern.compile("(?:127|10)(?:\\.\\d{1,3}){3}"
            + "|(?:192\\.168|169\\.254|172\\.(?:1[6-9]|2\\d|3[01]))(?:\\.\\d{1,3}){2}"
            + "|[a-z0-9-]*[a-z-][a-z0-9-]*|.+\\.(?:local|lan|home|internal|home\\.arpa)");

    /** One for all of Home, which makes a GoOn at every visit. */
    private static final Gate HOMES = new Gate();

    private final String address, pass;
    /** Both null while somebody sets the box up, who sees it before them. */
    private final Way way;
    private final Gate gate;

    GoOn(String address, String pass) {
        this(address, pass, null, null);
    }

    /** One that sends the pass only to who has shown that he knows it. */
    GoOn(String address, String pass, Way way, Gate gate) {
        this.address = address;
        this.pass = pass;
        this.way = way;
        this.gate = gate;
    }

    // ---- what is set up --------------------------------------------------------------------------

    /** "address", "pass" and "input", the TvInputInfo id of the box ("" for: do not switch). Empty until it is set up. */
    static SharedPreferences choices(Context context) {
        return context.getSharedPreferences("go_on", Context.MODE_PRIVATE);
    }

    /** The box, or null while none is set up. */
    static GoOn box(Context context) {
        SharedPreferences choices = choices(context);
        String address = choices.getString("address", ""), pass = pass(choices);
        return address.isEmpty() || pass.isEmpty() ? null : new GoOn(address, pass, new HomeWay(context), HOMES);
    }

    /** "" when there is none, or one from before 3.0.2, which was kept without its name: the TV is let in anew then. */
    static String pass(SharedPreferences choices) {
        String pass = choices.getString("pass", "");
        return pass.contains("=") ? pass : "";
    }

    /** "http://host:port" from what somebody typed, or null: only http, and only a home network's address. */
    static String clean(String typed) {
        String text = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        if (!text.contains("://")) text = "http://" + text;
        try {
            URI uri = new URI(text);
            String host = uri.getHost(), path = uri.getPath();
            if (!"http".equals(uri.getScheme()) || host == null || uri.getUserInfo() != null || !AT_HOME.matcher(host).matches()
                    || !(path.isEmpty() || path.equals("/")) || uri.getQuery() != null || uri.getFragment() != null) return null;
            return "http://" + host + ":" + (uri.getPort() < 0 ? PORT : uri.getPort());
        } catch (URISyntaxException e) {
            return null;
        }
    }

    // ---- being let in ----------------------------------------------------------------------------

    /** Has the box show a code. The answer's error says why not, in the TV's language. */
    Answer showCode() {
        return answer("/api/pair", new JSONObject());
    }

    /** The pass for a code, or null; then {@code why[0]} may say why. */
    String letIn(String code, String[] why) {
        try {
            Reply reply = ask("/api/code", new JSONObject().put("code", code), LARGEST_JSON);
            Matcher found = PASS.matcher(reply.cookie == null ? "" : reply.cookie);
            if (reply.status == 200 && found.find()) return found.group(1);
            why[0] = error(reply);
        } catch (IOException | JSONException ignored) {
        }
        return null;
    }

    /** The pass to go on with: for the code, or else the old one, as a code is good only once and stays in its field. */
    String pass(String code, String old, String[] why) {
        String fresh = code.isEmpty() ? null : letIn(code, why);
        return fresh != null ? fresh : old.isEmpty() ? null : old;
    }

    /** The number of the TV's HDMI input that the box is on, as far as the box knows; else 0. */
    int hdmi() {
        try {
            JSONObject said = json(ask("/api/input", null, LARGEST_JSON));
            return said.optInt("input") > 0 ? said.optInt("input") : said.optInt("found");
        } catch (IOException e) {
            return 0;
        }
    }

    // ---- going on --------------------------------------------------------------------------------

    Answer last() {
        return answer("/api/last", null);
    }

    /**
     * Starts it. The box takes one start at a time and stops nothing that is on, so a second one does no harm. When it says no, or
     * nobody knows whether the question arrived, what is on now decides. The answer of that look goes to {@code after[0]}.
     */
    Start start(Card card, Answer[] after) {
        Answer said = answer("/api/start", wish(card));
        if (said.status == 200) return Start.STARTED;
        after[0] = last();
        after[0].error = said.error;
        if (after[0].status != 200) return Start.SILENT;
        for (Card now : after[0].cards) if (now.on && now.name.equals(card.nameOnBox())) return Start.STARTED;
        return said.status == 0 ? Start.SILENT : Start.REFUSED;
    }

    /** Opens Kodi, or the games menu. Nothing that is on is stopped for it: the question does not name anything that may be, and then the box refuses. */
    Answer open(boolean kodi) {
        try {
            return answer("/api/key", new JSONObject().put("key", kodi ? "kodi" : "menu_open"));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static JSONObject wish(Card card) {
        try {
            JSONObject wish = new JSONObject().put("kind", card.kind).put("id", card.id).put("name", card.name).put("resume", card.percent > 0);
            return card.kind.equals("show") ? wish.put("season", card.season).put("episode", card.episode) : wish;
        } catch (JSONException e) {
            throw new IllegalStateException(e);     // no number in it that JSON does not know
        }
    }

    /** The file of a card's picture, or null. */
    byte[] picture(Card card) {
        if (!card.picture.startsWith("api/")) return null;
        try {
            Reply reply = ask("/" + card.picture.replace(" ", "%20"), null, LARGEST_PICTURE);
            return reply.status == 200 ? reply.body : null;
        } catch (IOException e) {
            return null;
        }
    }

    // ---- the line to the box ---------------------------------------------------------------------

    private Answer answer(String path, JSONObject body) {
        try {
            Reply reply = ask(path, body, LARGEST_JSON);
            return parse(reply.status, new String(reply.body, StandardCharsets.UTF_8));
        } catch (Stranger e) {
            return new Answer(STRANGER);
        } catch (IOException e) {
            return new Answer(0);
        }
    }

    static Answer parse(int status, String text) {
        Answer answer = new Answer(status);
        try {
            JSONObject said = new JSONObject(text);
            answer.error = line(said.optString("error"));
            JSONObject on = said.optJSONObject("on"), job = said.optJSONObject("job");
            JSONArray rows = said.optJSONArray("rows");
            if (on != null) answer.cards.add(new Card(on, true));
            for (int i = 0; rows != null && i < rows.length() && answer.cards.size() < MOST_CARDS; i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null && !row.optString("name").isEmpty() && !row.optString("id").isEmpty()) answer.cards.add(new Card(row, false));
            }
            if (job != null) {
                answer.jobName = job.optString("name");
                answer.jobState = job.optString("state");
                answer.jobText = line(job.optString("text"));
            }
        } catch (JSONException e) {
            if (status == 200) return new Answer(0);    // something else lives at that address
        }
        return answer;
    }

    // ---- the room on the screen ------------------------------------------------------------------

    /** The parts of a line that fit into the room, from the first on. The first is always there. */
    static String fitting(List<String> parts, float room, ToDoubleFunction<String> width) {
        String line = "";
        for (String part : parts) {
            String longer = line.isEmpty() ? part : line + " \u00B7 " + part;
            if (!line.isEmpty() && width.applyAsDouble(longer) > room) break;
            line = longer;
        }
        return line;
    }

    /** Where the cards may begin: under the line of one's own, or else in its place, as with large text; -1 when that is too little room too. */
    static int top(int underLine, int underClock, int bottom, int height) {
        return bottom - underLine >= height ? underLine : bottom - underClock >= height ? underClock : -1;
    }

    // ---- what the box says -----------------------------------------------------------------------

    /** One line without signs that would change how the rest of the screen is read. */
    private static String line(String text) {
        String clean = text.replaceAll("\\p{C}", "").trim();
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    private static JSONObject json(Reply reply) {
        try {
            return new JSONObject(new String(reply.body, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static String error(Reply reply) {
        return line(json(reply).optString("error"));
    }

    /** GET, or POST with a body. Goes to the set address only: the pass is not taken along to another one. */
    private Reply ask(String path, JSONObject body, int largest) throws IOException {
        if (gate == null) return ask((HttpURLConnection) new URL(address + path).openConnection(), pass, body, largest);
        Object network = way.network();
        if (network == null) throw new IOException("no network");
        URL set = new URL(address);
        InetAddress at = way.find(network, set.getHost());
        if (!(at instanceof Inet4Address && (at.isSiteLocalAddress() || at.isLinkLocalAddress() || at.isLoopbackAddress()))) throw new IOException("not at home");
        // The number and not the name, for both questions: the box says it for the address that it was asked at, and a name can move in between.
        String place = at.getHostAddress() + ":" + set.getPort();
        Gate.Answer may = gate.ask(network, place, pass, way.now(), this::proof);
        if (may == Gate.Answer.STRANGER) throw new Stranger();
        if (may == Gate.Answer.SILENT) throw new IOException("silent");
        try {
            Reply reply = ask(way.open(network, new URL("http://" + place + path)), pass, body, largest);
            gate.heard(way.now());
            return reply;
        } catch (IOException e) {
            gate.shut();
            throw e;
        }
    }

    /**
     * Does whoever answers there know our pass? Asked without it: he gets a mark by which the box finds the pass, and a number that is new each
     * time, and answers with what only the pass makes of that number and the address. Null when nobody answers.
     */
    private Boolean proof(Object network, String place, String pass) {
        try {
            byte[] random = new byte[16];
            new SecureRandom().nextBytes(random);
            String sign = hex(random), mark = hash(pass.substring(pass.indexOf('=') + 1));
            JSONObject question = new JSONObject().put("who", hash("who " + mark)).put("sign", sign);
            Reply reply = ask(way.open(network, new URL("http://" + place + "/api/known")), "", question, LARGEST_PROOF);
            if (reply.status >= 500) return null;
            if (reply.status != 200) return false;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(mark.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String proof = hex(mac.doFinal((sign + " " + place).getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(proof.getBytes(StandardCharsets.UTF_8), json(reply).optString("proof").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return null;
        } catch (GeneralSecurityException | JSONException e) {
            throw new IllegalStateException(e);     // every Android has both
        }
    }

    private static String hash(String text) throws GeneralSecurityException {
        return hex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String hex(byte[] bytes) {
        StringBuilder all = new StringBuilder();
        for (byte b : bytes) all.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        return all.toString();
    }

    private static Reply ask(HttpURLConnection line, String pass, JSONObject body, int largest) throws IOException {
        try {
            line.setConnectTimeout(CONNECT_MS);
            line.setReadTimeout(READ_MS);
            line.setUseCaches(false);
            line.setInstanceFollowRedirects(false);
            line.setRequestProperty("User-Agent", "TV home screen/1");
            line.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag());
            line.setRequestProperty("Accept-Encoding", "identity");
            line.setRequestProperty("Connection", "close");
            if (!pass.isEmpty()) line.setRequestProperty("Cookie", pass);
            if (body != null) {
                byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                line.setDoOutput(true);
                line.setRequestProperty("Content-Type", "application/json");
                line.setFixedLengthStreamingMode(data.length);      // and so it is never sent twice
                line.getOutputStream().write(data);
            }
            Reply reply = new Reply();
            reply.status = line.getResponseCode();
            reply.cookie = line.getHeaderField("Set-Cookie");
            InputStream in = reply.status < 400 ? line.getInputStream() : line.getErrorStream();
            if (in != null) reply.body = read(in, largest);
            return reply;
        } finally {
            line.disconnect();
        }
    }

    private static byte[] read(InputStream in, int largest) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        for (int n; (n = in.read(buffer)) > 0; ) {
            if (out.size() + n > largest) throw new IOException("too large");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
