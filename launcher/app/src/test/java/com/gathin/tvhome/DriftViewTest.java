package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.widget.FrameLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.List;

/** One picture after another in the lamp of a Home in rows. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DriftViewTest {
    private static final int W = 440, H = 235;
    private final Bitmap red = film(Color.RED), green = film(Color.GREEN), blue = film(Color.BLUE);
    private DriftView lamp;

    private static Bitmap film(int color) {
        Bitmap film = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
        film.eraseColor(color);
        return film;
    }

    @Before
    public void setUp() {
        frameByFrame();
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        lamp = new DriftView(activity, null, Lava.wide());
        lamp.setColors(List.of("#FFFFFF"));
        activity.setContentView(lamp, new FrameLayout.LayoutParams(W, H));
        idle(50);
        lamp.setPicture(red, true);
        idle(400);
    }

    /** Else Robolectric turns the clock on for every frame, and a move is over in no time. */
    static void frameByFrame() {
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
    }

    static void idle(long ms) {
        for (long at = 0; at < ms; at += 16) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    /** So many points of the lamp have this colour. */
    private int seen(int color) {
        Bitmap drawn = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        lamp.draw(new Canvas(drawn));
        int n = 0;
        for (int y = 0; y < H; y += 2) for (int x = 0; x < W; x += 2) if (drawn.getPixel(x, y) == color) n++;
        return n;
    }

    private void onlyOneIsKept() {
        assertNull(ReflectionHelpers.getField(lamp, "under"));
        assertNull(((android.graphics.Paint) ReflectionHelpers.getField(lamp, "underPaint")).getShader());
    }

    @Test
    public void theNextPictureGrowsOverTheOldOne() {
        int full = seen(Color.RED);
        assertTrue("" + full, full > 1_000);
        lamp.setPicture(blue, true);
        assertEquals("nothing jumps", full, seen(Color.RED), full * 0.02);
        int before = 0;
        for (int i = 0; i < 6; i++) {
            idle(32);
            int now = seen(Color.BLUE);
            assertTrue("it only grows", now >= before);
            assertEquals("the blob is whole all the time", full, now + seen(Color.RED), full * 0.08);
            if (i == 1) assertTrue("not almost there at once: " + now, now < full * 0.8);
            before = now;
        }
        idle(100);
        assertEquals(full, seen(Color.BLUE), full * 0.02);
        assertEquals(0, seen(Color.RED));
        onlyOneIsKept();
    }

    @Test
    public void aFurtherPressMeanwhile() {
        int full = seen(Color.RED);
        lamp.setPicture(blue, true);
        idle(100);
        lamp.setPicture(green, true);
        assertEquals("the present one is the old one now, and the blob stays whole", full, seen(Color.BLUE), full * 0.02);
        idle(64);
        assertTrue(seen(Color.GREEN) > 0 && seen(Color.BLUE) > 0);
        assertEquals(0, seen(Color.RED));
        lamp.setPicture(null, true);
        assertEquals("what goes back into the lamp is the last one, not one under it", 0, seen(Color.BLUE));
        idle(400);
        assertEquals(0, seen(Color.GREEN));
        onlyOneIsKept();
    }

    @Test
    public void withLessMotionAtOnce() {
        int full = seen(Color.RED);
        lamp.setPicture(blue, true);
        idle(50);
        lamp.setPicture(green, false);
        assertEquals(full, seen(Color.GREEN), full * 0.02);
        assertEquals(0, seen(Color.RED) + seen(Color.BLUE));
        onlyOneIsKept();
    }
}
