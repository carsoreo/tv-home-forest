package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A slow lava lamp on Home, from a theme's "drift_colors" (the big blobs' colour first, then the small ones'). Lava
 * computes a small picture whose alpha is the blobs' field; the GPU stretches it smoothly and the colour filter cuts it
 * off at the edge value, which gives crisp outlines for almost no work. Drawing the blobs on the GPU into a layer
 * looked the same and cost a little more. Runs only while Home is resumed on its dock; without colours it is gone.
 */
public class DriftView extends View {
    /** 20 fps, every third refresh: fewer show as steps in slow movement, and every frame costs the TV about 3 ms of CPU. */
    private static final long FRAME_MS = 50;
    /** How hard the filter cuts at the edge: higher is crisper, until the 8-bit field shows as steps. */
    private static final float CUT = 30;

    /** The blob with the picture grows out of the lamp, and goes back into it, in about the time of every other move on Home. */
    private static final float GROW_MS = 220f;

    private final Lava lava;
    private final int[] pixels;
    private final Bitmap field;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dest = new RectF();
    private int[] colors = new int[0];
    private float seconds = new Random().nextInt(600);   // not the same picture at every start
    private long last;
    private boolean running, shown = true, resumed;

    /** The picture in the largest blob, as wide as PICTURE_LEFT to PICTURE_RIGHT of the lamp. Its outline is a second field, which cuts it out as it is drawn. */
    private static final float PICTURE_LEFT = 0.09f, PICTURE_RIGHT = 0.80f;
    private final Bitmap cut;
    private final byte[] cutBytes;
    private final ByteBuffer cutBuffer;
    private final Paint picturePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix toBlob = new Matrix();
    private Bitmap picture;
    private BitmapShader shader;
    /** The picture before, which the new one grows over; null as soon as that is done. As large as it was then, in a field of its own. */
    private Bitmap under;
    private float underGrown;
    private final Bitmap underCut;
    private final Paint underPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    /** How far it has grown, and where to. */
    private float grown, growTo;
    private long grewAt;
    private final Runnable grow = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            float by = Math.min(50, now - grewAt) / GROW_MS;
            grewAt = now;
            grown = growTo > grown ? Math.min(growTo, grown + by) : Math.max(growTo, grown - by);
            cutPicture();
            invalidate();
            if (grown != growTo) {
                postOnAnimation(this);
                return;
            }
            forgetUnder();
            if (grown == 0) forgetPicture();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            seconds += Math.min(100, now - last) / 1000f;   // carries on where it stopped
            last = now;
            step();
            postOnAnimationDelayed(this, FRAME_MS - 8);     // the next screen refresh after this
        }
    };

    public DriftView(Context context, AttributeSet attrs) {
        this(context, attrs, new Lava());
    }

    DriftView(Context context, AttributeSet attrs, Lava lava) {
        super(context, attrs);
        this.lava = lava;
        pixels = new int[lava.cols * lava.rows];
        field = Bitmap.createBitmap(lava.cols, lava.rows, Bitmap.Config.ARGB_8888);
        ColorMatrixColorFilter edge = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                1, 0, 0, 0, 0,
                0, 1, 0, 0, 0,
                0, 0, 1, 0, 0,
                0, 0, 0, CUT, 128 - CUT * 127}));
        paint.setColorFilter(edge);
        picturePaint.setColorFilter(edge);
        underPaint.setColorFilter(edge);
        cut = lava.takesPictures() ? Bitmap.createBitmap(lava.cols, lava.rows, Bitmap.Config.ALPHA_8) : null;
        underCut = cut == null ? null : Bitmap.createBitmap(lava.cols, lava.rows, Bitmap.Config.ALPHA_8);
        cutBytes = cut == null ? null : new byte[cut.getRowBytes() * lava.rows];
        cutBuffer = cut == null ? null : ByteBuffer.wrap(cutBytes);
    }

    /** Shows this picture in the largest blob, or none. One in place of another grows over it, which stays until it is covered. */
    void setPicture(Bitmap next, boolean animate) {
        if (cut == null || colors.length == 0 || next == picture && growTo == (next == null ? 0 : 1)) return;
        // The blob keeps its size when a move is cut short: what was in it last fills it.
        float whole = under == null ? grown : Math.max(grown, underGrown);
        if (next == null) {
            grown = whole;
            forgetUnder();
        } else if (next != picture) {
            if (animate && picture != null) {
                under = picture;
                underGrown = whole;
                underPaint.setShader(shader);
            }
            grown = 0;
            picture = next;
            shader = new BitmapShader(next, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            fitPicture();
        }
        growTo = next == null ? 0 : 1;
        removeCallbacks(grow);
        if (animate && isAttachedToWindow()) {
            if (!running) lava.movePicture(seconds);
            cutPicture();
            invalidate();
            grewAt = SystemClock.uptimeMillis();
            postOnAnimation(grow);
        } else {
            grown = growTo;
            forgetUnder();
            lava.movePicture(seconds);
            cutPicture();
            if (grown == 0) forgetPicture();
            invalidate();
        }
    }

    private void forgetPicture() {
        picture = null;
        shader = null;
        picturePaint.setShader(null);
    }

    private void forgetUnder() {
        under = null;
        underPaint.setShader(null);
    }

    /** Fills the blob's place, from the middle of the picture. In the field's own points, and drawn so: Android versions differ in where a picture lies that is cut out by one of another size. */
    private void fitPicture() {
        float left = lava.cols * PICTURE_LEFT, wide = lava.cols * (PICTURE_RIGHT - PICTURE_LEFT);
        float scale = Math.max(wide / picture.getWidth(), (float) lava.rows / picture.getHeight());
        toBlob.setScale(scale, scale);
        toBlob.postTranslate(left + (wide - picture.getWidth() * scale) / 2, (lava.rows - picture.getHeight() * scale) / 2);
        shader.setLocalMatrix(toBlob);
        picturePaint.setShader(shader);
    }

    private void cutPicture() {
        cutTo(cut, grown);
        if (under != null) cutTo(underCut, underGrown);
    }

    private void cutTo(Bitmap out, float grown) {
        float left = 1 - grown;
        lava.pictureTo(cutBytes, out.getRowBytes(), 1 - left * left);
        cutBuffer.rewind();
        out.copyPixelsFromBuffer(cutBuffer);
    }

    void setColors(List<String> hex) {
        List<Integer> parsed = new ArrayList<>();
        for (String h : hex) {
            try { parsed.add(Color.parseColor(h.trim())); } catch (IllegalArgumentException ignored) { }
        }
        colors = new int[Math.min(parsed.size(), 2)];
        for (int i = 0; i < colors.length; i++) colors[i] = parsed.get(i);
        setVisibility(colors.length > 0 ? VISIBLE : GONE);
        if (colors.length > 0) step();   // a still lamp when animations are off
    }

    /** Fades the lamp in or out; hidden it does not run. */
    void show(boolean show, boolean animate) {
        if (shown == show) return;
        shown = show;
        if (show) { if (resumed) start(); } else cancel();
        animate().alpha(show ? 1f : 0f).setDuration(animate ? 180 : 0)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    void start() {
        resumed = true;
        if (colors.length == 0 || running || !shown) return;
        running = true;
        last = SystemClock.uptimeMillis();
        postOnAnimation(tick);
    }

    void stop() {
        resumed = false;
        cancel();
    }

    private void cancel() {
        running = false;
        removeCallbacks(tick);
    }

    private void step() {
        lava.move(seconds);
        lava.render(pixels, colors[0], colors[colors.length - 1]);
        field.setPixels(pixels, 0, lava.cols, 0, 0, lava.cols, lava.rows);
        if (grown > 0 || growTo > 0) {
            lava.movePicture(seconds);
            cutPicture();
        }
        invalidate();
    }

    /** One bitmap: fading it needs no offscreen buffer. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        dest.set(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(field, null, dest, paint);
        if (grown <= 0 && under == null) return;
        canvas.scale((float) getWidth() / lava.cols, (float) getHeight() / lava.rows);
        if (under != null) canvas.drawBitmap(underCut, 0, 0, underPaint);
        if (grown > 0) canvas.drawBitmap(cut, 0, 0, picturePaint);
    }
}
