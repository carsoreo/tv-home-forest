package com.carsoreo.forestsaver;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.provider.Settings;
import android.util.Property;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.List;

/**
 * What is seen: the layout of the Kodi screensaver (screensaver-forestbloom.xml), in its own pixels. The page is always
 * 1920 x 1080 and made larger or smaller as a whole on a screen of another size.
 *
 * Two pictures lie on top of each other, and the upper one fades in and out over the lower one. The one that is not seen gets the
 * next photo, which settles into its place in one of four ways while it fades in and then stands still.
 */
@SuppressLint("ViewConstructor")
final class PhotoPage extends FrameLayout {

    static final int WIDTH = 1920;
    static final int HEIGHT = 1080;
    static final int FADE_MS = 3000;
    static final int TEXT_FADE_MS = 1200;

    private static final int SETTLE_MS = 4000;
    private static final int APPEAR_MS = 300;
    private static final int NIGHT_COLOR = 0x99000000;
    private static final int SHADE_COLOR = 0x0B0D0C;
    private static final int SHADE_ALPHA = 0xF2;
    private static final int SHADE_TOP = 470;
    private static final int TEXT_LEFT = 80;
    private static final int TEXT_TOP = 760;

    /** From this size to that one, around this point. */
    private static final float[][] WAYS = {
            {1.05f, 1f, 480, 420}, {1f, 1.04f, 1440, 620}, {1.05f, 1f, 1440, 400}, {1f, 1.04f, 480, 660}};

    private static final TimeInterpolator SINE = new AccelerateDecelerateInterpolator();
    private static final TimeInterpolator CUBIC_OUT = t -> 1 - (1 - t) * (1 - t) * (1 - t);

    private final FrameLayout page;
    private final ImageView lower;
    private final ImageView upper;
    private final View night;
    private final FrameLayout text;
    private final TextLine clock;
    private final TextLine weather;
    private final TextLine own;
    private final TextLine caption;
    /** The TV's own setting for the speed of animations. These here are slow on purpose and keep their time. */
    private final float speed;
    private final List<Animator> running = new ArrayList<>();

    private boolean appeared;
    private boolean upperSeen;
    private boolean isNight;
    private int way;

    PhotoPage(Context context) {
        super(context);
        speed = Settings.Global.getFloat(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        setBackgroundColor(0xFF000000);

        page = new FrameLayout(context);
        page.setBackgroundColor(context.getColor(R.color.page));
        page.setAlpha(0);
        addView(page, new LayoutParams(WIDTH, HEIGHT));

        lower = picture(context);
        upper = picture(context);
        upper.setAlpha(0f);
        night = new View(context);
        night.setBackgroundColor(NIGHT_COLOR);
        night.setAlpha(0);
        page.addView(night, new LayoutParams(WIDTH, HEIGHT));
        View shade = new View(context);
        shade.setBackground(shade());
        page.addView(shade, at(0, SHADE_TOP, WIDTH, HEIGHT - SHADE_TOP));

        text = new FrameLayout(context);
        page.addView(text, at(TEXT_LEFT, TEXT_TOP, WIDTH - 2 * TEXT_LEFT + 1, 260));
        Typeface bold = context.getResources().getFont(R.font.forest_inter_bold);
        Typeface regular = context.getResources().getFont(R.font.forest_inter_regular);
        // Kodi sets its letters at whole pixels; the spacing makes the lines as long as they are there
        clock = line(new TextLine(context, bold, 88, -0.015f, 1000, false), 0, 99);
        weather = line(new TextLine(context, bold, 32, 0.005f, 1700, false), 0, 166);
        own = line(new TextLine(context, regular, 28, 0, 1700, false), 0, 223);
        caption = line(new TextLine(context, regular, 28, 0, 700, true), 1060, 105);
        caption.setAlpha(0);
    }

    private ImageView picture(Context context) {
        ImageView picture = new ImageView(context);
        picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
        picture.setVisibility(INVISIBLE);
        page.addView(picture, new LayoutParams(WIDTH, HEIGHT));
        return picture;
    }

    private TextLine line(TextLine line, int left, int baseline) {
        text.addView(line, at(left, baseline - line.baseline(), LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return line;
    }

    private static LayoutParams at(int left, int top, int width, int height) {
        LayoutParams params = new LayoutParams(width, height);
        params.leftMargin = left;
        params.topMargin = top;
        return params;
    }

    /** The curve of Kodi's shade.png: hardly there at the top, near-black where the text stands. */
    private static ShapeDrawable shade() {
        int[] colors = new int[25];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = Math.round(SHADE_ALPHA * (float) Math.pow(i / (colors.length - 1f), 1.6)) << 24 | SHADE_COLOR;
        }
        ShapeDrawable shade = new ShapeDrawable(new RectShape());
        shade.getPaint().setShader(new LinearGradient(0, 0, 0, HEIGHT - SHADE_TOP, colors, null, Shader.TileMode.CLAMP));
        shade.getPaint().setDither(true);
        return shade;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float scale = Math.max(width / (float) WIDTH, height / (float) HEIGHT);
        page.setPivotX(0);
        page.setPivotY(0);
        page.setScaleX(scale);
        page.setScaleY(scale);
        page.setTranslationX((width - WIDTH * scale) / 2);
        page.setTranslationY((height - HEIGHT * scale) / 2);
    }

    // ---- what is on it ---------------------------------------------------------------------------

    /** The page comes up out of the black. Once; later calls do nothing. */
    void appear() {
        if (appeared) return;
        appeared = true;
        animate(page, ALPHA, 0, 1, APPEAR_MS, SINE);
    }

    void show(Bitmap photo) {
        boolean toUpper = appeared && !upperSeen;       // the first photo is there when the page comes up
        ImageView next = toUpper ? upper : lower;
        next.setImageBitmap(photo);
        next.setVisibility(VISIBLE);

        float[] w = WAYS[way];
        way = (way + 1) % WAYS.length;
        next.setPivotX(w[2]);
        next.setPivotY(w[3]);
        animate(next, SCALE_X, w[0], w[1], SETTLE_MS, CUBIC_OUT);
        animate(next, SCALE_Y, w[0], w[1], SETTLE_MS, CUBIC_OUT);
        if (toUpper != upperSeen) animate(upper, ALPHA, toUpper ? 0 : 1, toUpper ? 1 : 0, FADE_MS, SINE);
        upperSeen = toUpper;
    }

    /** Lets go of the photo that is no longer seen, once the new one has faded in: its bitmap is filled again. */
    void clearHidden() {
        clear(upperSeen ? lower : upper);
    }

    private static void clear(ImageView picture) {
        picture.setVisibility(INVISIBLE);
        picture.setImageDrawable(null);
    }

    /** At night the photos are darker, the text is not. */
    void setNight(boolean on) {
        if (on == isNight) return;
        isNight = on;
        if (appeared) animate(night, ALPHA, night.getAlpha(), on ? 1 : 0, FADE_MS, SINE);
        else night.setAlpha(on ? 1 : 0);
    }

    void setLines(List<Run> clockLine, List<Run> weatherLine, List<Run> ownLine) {
        clock.set(clockLine);
        weather.set(weatherLine);
        own.set(ownLine);
    }

    void setCaption(List<Run> line) {
        caption.set(line);
        fade(caption, true);
    }

    void hideCaption() {
        fade(caption, false);
    }

    void fadeText(boolean in) {
        fade(text, in);
    }

    /** So far from its usual place, while it is not seen. */
    void moveText(int x, int y) {
        text.setTranslationX(x);
        text.setTranslationY(y);
    }

    /** Ends all motion and lets go of the photos. */
    void release() {
        for (Animator animator : running) animator.cancel();
        running.clear();
        clear(lower);
        clear(upper);
    }

    // ---- motion ----------------------------------------------------------------------------------

    private void fade(View view, boolean in) {
        animate(view, ALPHA, view.getAlpha(), in ? 1 : 0, TEXT_FADE_MS, SINE);
    }

    private void animate(View view, Property<View, Float> property, float from, float to, int ms, TimeInterpolator curve) {
        property.set(view, from);
        if (from == to) return;
        ObjectAnimator animator = ObjectAnimator.ofFloat(view, property, from, to);
        animator.setAutoCancel(true);
        animator.setDuration(speed > 0 ? Math.round(ms / speed) : ms);
        animator.setInterpolator(curve);
        running.removeIf(a -> !a.isStarted());
        running.add(animator);
        animator.start();
    }
}
