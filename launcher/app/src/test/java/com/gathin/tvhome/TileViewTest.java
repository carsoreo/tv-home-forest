package com.gathin.tvhome;

import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** What a tile really draws. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TileViewTest {
    private static final int W = 392, H = 220;

    /** A card over a film's picture that is black, with its own title in white where the name comes. */
    private static Bitmap card(String name, int percent, float textScale) {
        Bitmap film = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888);
        film.eraseColor(Color.BLACK);
        Canvas on = new Canvas(film);
        on.clipRect(320, 0, 640, 360);
        on.drawColor(Color.WHITE);
        TileView tile = new TileView(RuntimeEnvironment.getApplication(), 1, textScale, false, Typeface.DEFAULT);
        tile.card(name, film, null, percent, 0xFFFAED8F);
        tile.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        tile.layout(0, 0, W, H);
        Bitmap drawn = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        tile.draw(new Canvas(drawn));
        return drawn;
    }

    @Test
    public void aTitleInThePictureCannotBeReadThroughTheName() {
        for (int percent : new int[]{0, 40}) {
            for (float textScale : new float[]{1, 1.3f}) {
                Bitmap drawn = card("", percent, textScale);
                float bottom = H - (percent > 0 ? 34 : 22), top = bottom - 34 * textScale;
                for (int y = (int) top; y < bottom; y++) {
                    double contrast = (Color.luminance(drawn.getPixel(W - 10, y)) + 0.05) / (Color.luminance(drawn.getPixel(10, y)) + 0.05);
                    assertTrue(percent + " " + textScale + " at " + y + ": " + contrast, contrast < 1.35);
                }
                assertTrue("and the picture is still there", Color.luminance(drawn.getPixel(W - 10, 40)) > 0.9);
            }
        }
    }
}
