package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The remote on a Home in rows, with real views. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w960dp-h540dp-land-television-xhdpi")
public class RowsHomeTest {
    private static final String THEME = "{'drift_colors': ['#FF616B', '#FAED8F'], 'rows': ["
            + "{'name': 'Now', 'tiles': ['continue', {'name': 'Box', 'line': 'Games', 'input': 1, 'box': 'menu', 'color': '#FF616B', 'icon': 'game'}, 'live_tv']},"
            + "{'name': 'Watch', 'tiles': ['a', 'b', 'c', 'd', 'e', 'f']}, {'name': 'More', 'tiles': ['*']}]}";

    private final List<String> done = new ArrayList<>();
    private Activity activity;
    private RowsHome home;

    @Before
    public void setUp() throws Exception {
        HomeTest.withRemote();
        ReflectionHelpers.setStaticField(RowsHome.class, "kept", null);
        show(THEME);
    }

    private void show(String theme) throws Exception {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        File file = new File(com.gathin.tvhome.Config.dir(activity), com.gathin.tvhome.Config.FILE_NAME);
        Files.write(file.toPath(), theme.replace('\'', '"').getBytes(StandardCharsets.UTF_8));
        home = new RowsHome(activity, com.gathin.tvhome.Config.load(activity), new RowsHome.Host() {
            @Override public void openApp(AppAdapter.Entry app) { done.add("app " + app.label); }
            @Override public void openAppDetails(AppAdapter.Entry app) { done.add("details " + app.label); }
            @Override public void openOwn(Rows.Own own) { done.add("own " + own.name + " " + own.input + " " + own.box); }
            @Override public void openLiveTv() { done.add("live"); }
            @Override public void openCard(GoOn.Card card) { done.add("card " + card.name); }
            @Override public Bitmap picture(GoOn.Card card) { return null; }
            @Override public String under(GoOn.Card card) { return "2 days ago"; }
        });
        activity.setContentView(home);
        home.setApps(apps("a", "b", "c", "d", "e", "f", "x", "y"), true);
        home.start();
        home.focusTile();
        idle(0);
    }

    static List<AppAdapter.Entry> apps(String... names) {
        List<AppAdapter.Entry> apps = new ArrayList<>();
        for (String name : names) apps.add(new AppAdapter.Entry(name.toUpperCase(), new ComponentName(name, name + ".Main"), null, new ColorDrawable(0xFF336699)));
        return apps;
    }

    static List<GoOn.Card> cards(String... said) throws Exception {
        List<GoOn.Card> cards = new ArrayList<>();
        for (String one : said) {
            String[] part = one.split(":");
            cards.addAll(GoOn.parse(200, new JSONObject().put("rows", new org.json.JSONArray().put(new JSONObject().put("kind", part[0]).put("id", "1").put("name", part[1]).put("at", 40))).toString()).cards);
        }
        return cards;
    }

    private static void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private void press(int... keys) {
        idle(20);       // a tile that has only just come takes keys from its first frame on
        for (int key : keys) {
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            idle(0);
        }
    }

    private String on() {
        View focused = home.findFocus();
        assertNotNull("the focus is lost", focused);
        return String.valueOf(focused.getContentDescription());
    }

    private static final int LEFT = KeyEvent.KEYCODE_DPAD_LEFT, RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT, UP = KeyEvent.KEYCODE_DPAD_UP,
            DOWN = KeyEvent.KEYCODE_DPAD_DOWN, OK = KeyEvent.KEYCODE_DPAD_CENTER;

    @Test
    public void rowsAndTiles() {
        assertEquals("Box", on());
        press(RIGHT);
        assertEquals("Live TV", on());
        press(RIGHT);
        assertEquals("the row ends here", "Live TV", on());
        press(DOWN);
        assertEquals("A", on());
        press(RIGHT, RIGHT, DOWN);
        assertEquals("X", on());
        press(DOWN);
        assertEquals("X", on());
        press(UP);
        assertEquals("a row remembers its tile", "C", on());
        press(UP, LEFT, LEFT);
        assertEquals("Box", on());
    }

    @Test
    public void theFocusedRowAlwaysStandsInTheSamePlace() {
        idle(500);
        int[] first = new int[2], other = new int[2];
        home.findFocus().getLocationInWindow(first);
        press(DOWN, RIGHT, RIGHT, RIGHT, RIGHT, RIGHT);
        idle(500);
        home.findFocus().getLocationInWindow(other);
        assertEquals(first[1], other[1]);
        assertTrue("the sixth tile is on the screen", other[0] > 0 && other[0] + home.findFocus().getWidth() * 1.04f <= 1920);
    }

    @Test
    public void aCardThatComesLateLeavesTheFocusWhereItIs() throws Exception {
        press(RIGHT);
        home.cards(cards("movie:Film", "game:Game"));
        assertEquals("Live TV", on());
        press(LEFT, LEFT, LEFT);
        assertEquals("Film", on());
        home.cards(cards("game:Game"));
        assertEquals("the one that takes its place", "Game", on());
        home.cards(Collections.emptyList());
        assertEquals("Box", on());
    }

    @Test
    public void aCardThatComesAtOnceIsTheFirstTile() throws Exception {
        home.cards(cards("movie:Film"));
        assertEquals("Film", on());
    }

    @Test
    public void nothingJumpsAfterAMoment() throws Exception {
        idle(1_500);
        home.cards(cards("movie:Film"));
        assertEquals("Box", on());
    }

    @Test
    public void backFromTheGameItIsOnTheGameAgain() throws Exception {
        home.cards(cards("movie:Film", "game:Game"));
        press(RIGHT, OK);
        assertEquals("card Game", done.get(0));
        home.start();
        home.cards(Collections.emptyList());
        home.cards(cards("movie:Film", "game:Game"));
        assertEquals("Game", on());
    }

    @Test
    public void theUsedCardHasTheFocusAgainWhenTheBoxAnswersLate() throws Exception {
        home.cards(cards("movie:Film", "game:Game"));
        press(RIGHT, OK);
        home.start();
        home.cards(Collections.emptyList());        // the Wi-Fi is not back yet
        idle(5_000);
        home.cards(cards("movie:Film", "game:Game"));
        assertEquals("Game", on());
        home.cards(Collections.emptyList());
        press(LEFT);
        home.cards(cards("movie:Film", "game:Game"));
        assertEquals("somebody has moved on", "Box", on());
        press(LEFT, LEFT, OK);
        home.cards(Collections.emptyList());
        press(OK);
        home.cards(cards("movie:Film", "game:Game"));
        assertEquals("another one was used since", "Box", on());
    }

    @Test
    public void theRingArrivesWithTheTiles() throws Exception {
        // One test that ends in the middle of a spring stops those of all that follow: they share this, and Robolectric does not clear it.
        ((ThreadLocal<?>) ReflectionHelpers.getStaticField(Class.forName("androidx.dynamicanimation.animation.AnimationHandler"), "sAnimatorHandler")).remove();
        DriftViewTest.frameByFrame();
        press(DOWN, RIGHT, RIGHT, RIGHT, UP);
        DriftViewTest.idle(1_000);
        View ring = ReflectionHelpers.getField(home, "ring");
        float first = ring.getTranslationX();
        press(DOWN);        // three tiles on, the longest way there is
        DriftViewTest.idle(196);          // MOVE_MS and a frame
        float there = ReflectionHelpers.getField(home, "ringTo");
        assertEquals("three tiles", 3 * 424, there - first, 1);
        assertEquals(there, ring.getTranslationX(), 3);
        press(UP);
        DriftViewTest.idle(60);
        float half = ring.getTranslationX();
        assertTrue("on its way: " + half, half > first + 50 && half < there - 50);
        press(DOWN);
        assertEquals("it turns from where it is", half, ring.getTranslationX(), 250);
        DriftViewTest.idle(300);
        assertEquals(there, ring.getTranslationX(), 1);
    }

    @Test
    public void whatOkOpens() {
        press(OK, RIGHT, OK, DOWN, OK);
        assertEquals(List.of("own Box 1 menu", "live", "app A"), done);
    }

    @Test
    public void aTileThatAndroidPicksIsTheOneThatOpens() {
        home.findViewWithTag("b/.Main").requestFocus();     // a talking screen, a mouse, or a key in the moment before a new tile is laid out
        press(OK, RIGHT);
        assertEquals(List.of("app B"), done);
        assertEquals("the remote goes on from there", "C", on());
        home.findViewWithTag("e/.Main").performClick();
        assertEquals(List.of("app B", "app E"), done);
    }

    @Test
    public void theButtonsAtTheTop() {
        press(DOWN, RIGHT, UP, UP);
        assertEquals("Inputs", on());
        press(LEFT, UP);
        assertEquals("Inputs", on());
        press(RIGHT, RIGHT, RIGHT);
        assertEquals("Settings", on());
        press(DOWN);
        assertEquals("Box", on());
        press(UP);
        assertEquals("the one it was on", "Settings", on());
    }

    @Test
    public void withoutInputsThereIsNoButtonForThem() {
        home.btnInputs.setVisibility(View.GONE);
        press(UP);
        assertEquals("Wi-Fi", on());
        press(LEFT);
        assertEquals("Wi-Fi", on());
    }

    @Test
    public void cardsDoNotTakeTheFocusFromAButton() throws Exception {
        press(UP);
        home.cards(cards("movie:Film"));
        home.setApps(apps("a"), false);
        assertEquals("Inputs", on());
        press(DOWN);
        assertEquals("Box", on());
    }

    @Test
    public void anAppThatIsRemovedGivesItsPlaceToTheNext() {
        press(DOWN, RIGHT);
        home.setApps(apps("a", "c", "d", "x"), true);
        assertEquals("C", on());
        home.setApps(apps("x"), true);
        assertEquals("the row is gone, and the next one is there", "X", on());
        home.setApps(apps(), true);
        assertEquals("Box", on());
    }

    @Test
    public void oneTileAlone() throws Exception {
        show("{'rows': [{'name': 'Only', 'tiles': ['a']}]}");
        assertEquals("A", on());
        press(LEFT, RIGHT, DOWN);
        assertEquals("A", on());
        home.setApps(apps(), false);
        assertEquals("a Home without tiles still has its buttons", "Inputs", on());
        home.setApps(apps("a"), false);
        press(DOWN);
        assertEquals("A", on());
    }

    @Test
    public void homeGoesToTheFirstTile() {
        press(DOWN, RIGHT, RIGHT);
        home.goHome(true);
        assertEquals("Box", on());
        press(DOWN);
        assertEquals("A", on());
    }

    @Test
    public void anotherActivityFindsTheSameTile() throws Exception {
        press(DOWN, RIGHT, RIGHT);
        show(THEME);
        assertEquals("C", on());
    }

    @Test
    public void aNewTileHasItsPicture() throws Exception {
        assertNull(home.findViewWithTag("card:film"));
        home.cards(cards("movie:Film"));
        View film = home.findViewWithTag("card:film");
        assertFalse(((ViewGroup) film.getParent()).getChildCount() < 3);
    }

    @Test
    @Config(qualifiers = "iw-w960dp-h540dp-land-television-xhdpi")
    public void hebrewRunsFromTheRight() {
        String first = on();
        press(LEFT);
        assertFalse(first.equals(on()));
        press(RIGHT);
        assertEquals(first, on());
        idle(500);
        int[] at = new int[2];
        home.findFocus().getLocationInWindow(at);
        assertTrue("" + at[0], at[0] > 1000);
    }
}
