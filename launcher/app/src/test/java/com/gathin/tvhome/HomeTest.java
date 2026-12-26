package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowWindowManagerGlobal;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;

/** Home as a whole, with and without rows in its theme. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w960dp-h540dp-land-television-xhdpi")
public class HomeTest {
    private static final String ROWS = "{\"live_tv_package\": \"live\", \"hidden_apps\": [\"live\"], \"rows\": [{\"name\": \"Now\", \"tiles\": [\"continue\", \"live_tv\"]},"
            + " {\"name\": \"More\", \"tiles\": [\"*\"]}]}";

    @Before
    public void setUp() {
        withRemote();
        ReflectionHelpers.setStaticField(RowsHome.class, "kept", null);
        for (String name : new String[]{"one", "two", "live"}) install(name);
    }

    /** A TV is never in touch mode, a device without anything set is. */
    static void withRemote() {
        ReflectionHelpers.callStaticMethod(ShadowWindowManagerGlobal.class, "setInTouchMode", ReflectionHelpers.ClassParameter.from(boolean.class, false));
    }

    private static void install(String pkg) {
        ShadowPackageManager packages = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ComponentName main = new ComponentName(pkg, pkg + ".Main");
        packages.addActivityIfNotPresent(main);
        IntentFilter filter = new IntentFilter(Intent.ACTION_MAIN);
        filter.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        packages.addIntentFilterForActivity(main, filter);
        android.content.pm.ActivityInfo info = packages.addActivityIfNotPresent(main);
        info.exported = true;
        packages.addOrUpdateActivity(info);
    }

    private static ActivityController<MainActivity> home(String theme) throws Exception {
        File dir = com.gathin.tvhome.Config.dir(RuntimeEnvironment.getApplication());
        Files.write(new File(dir, "config.json").toPath(), theme.getBytes(StandardCharsets.UTF_8));
        ActivityController<MainActivity> home = Robolectric.buildActivity(MainActivity.class).setup();
        // Robolectric's window comes up in touch mode all the same and takes the focus away: leave that, and come to Home once more.
        ReflectionHelpers.callInstanceMethod(ReflectionHelpers.callInstanceMethod(home.get().getWindow().getDecorView(), "getViewRootImpl"), "ensureTouchMode", ReflectionHelpers.ClassParameter.from(boolean.class, false));
        home.pause().stop().restart().resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_500));
        return home;
    }

    private static void press(MainActivity home, int key) {
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        home.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
    }

    /** Activity.getCurrentFocus is not the real one here. */
    private static View focus(MainActivity home) {
        return home.getWindow().getDecorView().findFocus();
    }

    private static RowsHome rows(MainActivity home) {
        return ReflectionHelpers.getField(home, "rowsHome");
    }

    @Test
    public void withoutRowsItIsTheDockAndTheGrid() throws Exception {
        MainActivity home = home("{}").get();
        assertNull(rows(home));
        assertEquals(View.VISIBLE, home.findViewById(R.id.page).getVisibility());
        assertNotNull(focus(home));
        assertEquals(R.id.card, focus(home).getId());
    }

    @Test
    public void aThemeWithRows() throws Exception {
        MainActivity home = home(ROWS).get();
        assertNotNull(rows(home));
        assertEquals(View.GONE, home.findViewById(R.id.page).getVisibility());
        assertEquals(home.getString(R.string.live_tv), focus(home).getContentDescription());
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        Intent opened = shadowOf(home).getNextStartedActivity();
        assertTrue(opened.toString(), opened.getComponent().getPackageName().equals("live"));
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        String second = String.valueOf(focus(home).getContentDescription());
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals("two", shadowOf(home).getNextStartedActivity().getComponent().getPackageName());
        press(home, KeyEvent.KEYCODE_BACK);
        assertEquals(home.getString(R.string.live_tv), focus(home).getContentDescription());
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(second, focus(home).getContentDescription());
    }

    @Test
    public void backFromAnAppAndTheHomeButton() throws Exception {
        ActivityController<MainActivity> control = home(ROWS);
        MainActivity home = control.get();
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        CharSequence left = focus(home).getContentDescription();
        control.pause().stop();
        install("three");
        control.restart().resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(left, focus(home).getContentDescription());
        control.newIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(home.getString(R.string.live_tv), focus(home).getContentDescription());
        control.pause().stop().destroy();
    }

    @Test
    public void homeOutOfAnInputKeepsTheTileAndASecondPressGoesToTheFirst() throws Exception {
        ActivityController<MainActivity> control = home(ROWS);
        MainActivity home = control.get();
        Intent button = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        press(home, KeyEvent.KEYCODE_DPAD_RIGHT);
        CharSequence used = focus(home).getContentDescription();
        press(home, KeyEvent.KEYCODE_DPAD_CENTER);
        control.pause().stop().newIntent(button).restart().resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals("the tile that was used", used, focus(home).getContentDescription());
        control.pause().newIntent(button).resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(home.getString(R.string.live_tv), focus(home).getContentDescription());
        // Somewhere else than on the tile that was used, and gone by another way: Home begins at its beginning.
        press(home, KeyEvent.KEYCODE_DPAD_DOWN);
        control.pause().stop().newIntent(button).restart().resume();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertEquals(home.getString(R.string.live_tv), focus(home).getContentDescription());
    }

    @Test
    public void aThemeThatNamesNothingThatIsThere() throws Exception {
        MainActivity home = home("{\"rows\": [{\"name\": \"Gone\", \"tiles\": [\"none\"]}]}").get();
        assertNotNull(rows(home));
        assertEquals(home.getString(R.string.wifi), String.valueOf(focus(home).getContentDescription()).split(",")[0]);
    }

    @Test
    public void theSettingsHaveNoColumnsForRows() throws Exception {
        home(ROWS);
        LauncherSettingsActivity settings = Robolectric.buildActivity(LauncherSettingsActivity.class).setup().get();
        assertEquals(View.GONE, settings.findViewById(R.id.columnsPart).getVisibility());
    }

    /** What phone_remote code gives has eight digits, what the box shows on its screen usually six. */
    @Test
    public void theCodeFieldTakesEightDigits() {
        android.content.Context themed = new android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(), android.R.style.Theme_Material_NoActionBar);
        android.widget.EditText code = View.inflate(themed, R.layout.activity_go_on_setup, null).findViewById(R.id.goOnCode);
        code.setText("12345678");
        assertEquals("12345678", code.getText().toString());
    }
}
