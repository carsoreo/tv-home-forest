package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Looper;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.util.ReflectionHelpers;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** What Home shows of a box that comes, goes, or is somebody else. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class GoOnAskTest {
    private static final String FILM = "{\"rows\":[{\"kind\":\"movie\",\"id\":\"1\",\"name\":\"Film\"}]}";

    /** The number of cards, each time it is told. */
    private final List<Integer> told = new ArrayList<>();
    private int status = 200, asked;
    private String said = FILM;
    private List<GoOn.Card> last = new ArrayList<>();
    /** What Home does when a picture arrives. */
    private Runnable arrived = () -> { };
    private volatile CountDownLatch slow = new CountDownLatch(0);
    private final List<String> pictures = Collections.synchronizedList(new ArrayList<>());

    private final GoOnAsk ask = new GoOnAsk(RuntimeEnvironment.getApplication(), 480, 640, true, new GoOnAsk.Inputs() {
        @Override public boolean hasInput(String inputId) { return true; }
        @Override public void openInput(String inputId) { }
    }, new GoOnAsk.Shown() {
        @Override public void cards(List<GoOn.Card> cards) {
            told.add(cards.size());
            last = cards;
        }
        @Override public void starting(GoOn.Card card) { }
        @Override public void picture(GoOn.Card card) { arrived.run(); }
    });

    {
        ask.finds = () -> new GoOn("http://127.0.0.1:1", "x") {
            @Override Answer last() {
                asked++;
                return parse(status, status == 200 ? said : "{}");
            }

            @Override byte[] picture(Card card) {
                pictures.add(card.picture);
                try {
                    slow.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                ByteArrayOutputStream file = new ByteArrayOutputStream();
                Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, file);
                return file.toByteArray();
            }

            @Override Answer open(boolean kodi) { return parse(status, "{}"); }
        };
    }

    @After
    public void close() {
        ask.close();
    }

    private void pass(long ms) throws InterruptedException {
        for (long at = 0; at < ms; at += 500) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
            answered();
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** The questions are asked on a thread of their own. */
    private void answered() throws InterruptedException {
        ExecutorService worker = ReflectionHelpers.getField(ask, "worker");
        if (worker.isShutdown()) {
            worker.awaitTermination(5, TimeUnit.SECONDS);
            return;
        }
        CountDownLatch done = new CountDownLatch(1);
        worker.execute(done::countDown);
        done.await(5, TimeUnit.SECONDS);
    }

    private int cards() {
        return told.isEmpty() ? 0 : told.get(told.size() - 1);
    }

    @Test
    public void aStrangerIsNotShownAndNotTalkedAbout() throws InterruptedException {
        ask.start();
        pass(1_000);
        assertEquals(1, cards());
        status = GoOn.STRANGER;
        pass(21_000);
        assertEquals("the cards go at once", 0, cards());
        ask.open(true);
        pass(1_000);
        assertNull("no message", ShadowToast.getLatestToast());
        int before = asked;
        pass(200_000);
        assertEquals("no more questions than of a box that is off", 10, asked - before, 2);
        status = 200;
        pass(21_000);
        assertEquals("the box is back", 1, cards());
    }

    @Test
    public void aShortSilenceHidesNothing() throws InterruptedException {
        ask.start();
        pass(1_000);
        status = 0;
        pass(21_000);
        assertEquals(1, cards());
        pass(45_000);
        assertEquals("within about a minute", 0, cards());
    }

    @Test
    public void oldCardsStayUntilTheBoxHasAnswered() throws InterruptedException {
        ask.start();
        pass(1_000);
        ask.stop();
        pass(100_000);
        told.clear();
        ask.start();
        assertEquals("nothing goes before the answer", 0, told.size());
        pass(1_000);
        assertEquals(1, cards());
        ask.stop();
        pass(100_000);
        status = 0;
        ask.start();
        pass(1_000);
        assertEquals(0, cards());
    }

    private static String rows(String... names) {
        StringBuilder rows = new StringBuilder();
        for (String name : names) {
            rows.append(rows.length() == 0 ? "" : ",").append("{'kind':'").append(name.startsWith("Game") ? "game" : "show").append("','id':'1','season':1,'episode':2,'name':'")
                    .append(name).append("','picture':'api/").append(name).append("'}");
        }
        return ("{'rows':[" + rows + "]}").replace('\'', '"');
    }

    private static String on(String kind, String name, boolean starting) {
        return ("{'on':{'kind':'" + kind + "','name':'" + name + "','starting':" + starting + "},'rows':[]}").replace('\'', '"');
    }

    @Test
    public void whatIsOnKeepsThePictureOfTheSameTitle() throws InterruptedException {
        said = rows("Show", "Game");
        ask.start();
        pass(1_000);
        for (GoOn.Card card : last) ask.picture(card);
        pass(1_000);
        said = on("", "Game", true);            // while it starts the box does not say what it is
        ask.stop();
        ask.start();
        pass(1_000);
        assertEquals("the same tile as before, so the focus stays on it", "game", last.get(0).kind);
        assertNotNull(ask.picture(last.get(0)));
        said = on("game", "Game", false);
        pass(21_000);
        assertNotNull(ask.picture(last.get(0)));
        said = on("film", "Show  S1 E2", false);
        pass(21_000);
        assertNotNull("an episode is on under its longer name", ask.picture(last.get(0)));
        assertEquals("asked for once", 2, pictures.size());
        said = on("game", "Another", false);
        pass(21_000);
        assertEquals("not the picture of something else", "", last.get(0).picture);
        said = on("game", "Game", false).replace("\"name\"", "\"picture\":\"api/new\",\"name\"");
        pass(21_000);
        assertEquals("the box's own goes first", "api/new", last.get(0).picture);
    }

    @Test
    public void onlyPicturesThatCanBeSeenAreKept() throws InterruptedException {
        ask.start();
        for (int i = 0; i < 6; i++) {
            said = rows("Show" + i, "Game" + i);
            pass(21_000);
            for (GoOn.Card card : last) ask.picture(card);
            pass(1_000);
        }
        Map<String, Bitmap> kept = ReflectionHelpers.getField(ask, "pictures");
        assertEquals(kept.keySet().toString(), 2, kept.size());
    }

    @Test
    public void aPictureThatComesWhenHomeIsGoneDoesNothing() throws InterruptedException {
        said = rows("Show", "Game");
        ask.start();
        pass(1_000);
        slow = new CountDownLatch(1);
        ask.picture(last.get(0));
        arrived = () -> ask.picture(last.get(1));     // Home fills its tiles anew
        ask.close();
        slow.countDown();
        pass(1_000);
        assertEquals("nobody is asked any more", 1, pictures.size());
    }

    @Test
    public void aPassKeptWithoutItsNameIsNone() {
        Context context = RuntimeEnvironment.getApplication();
        GoOn.choices(context).edit().putString("address", "http://127.0.0.1:1").putString("pass", "secret").commit();
        assertNull(GoOn.box(context));
        GoOn.choices(context).edit().putString("pass", "a_remote=secret").commit();
        assertNotNull(GoOn.box(context));
    }
}
