package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * One tile of a Home in rows: an app's banner, or its icon and name; an own tile, with a colour, a sign and a name; or a card with a
 * picture, a name and how far it is. Draws itself, as all of them are there at once and one view each is little.
 */
final class TileView extends View {
    static final int TEXT = 0xFFF3F1EA, DARK_TEXT = 0xFF0F261F, PLAIN = 0xFF1C3A30;
    /** In px of a 1920x1080 screen, as all numbers here and in RowsHome. */
    private static final float RADIUS = 26, EDGE = 26, NAME = 32, SMALL_NAME = 28, SIGN = 72, ICON = 96, BAR = 6, SHADE = 72;

    private final float unit, textUnit;
    private final boolean rtl;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(), smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Rect box = new Rect();
    private final RectF bar = new RectF();

    private Drawable banner, icon, sign;
    private Bitmap picture;
    private String name = "", shown = "";
    private int color, ink, percent, barColor;
    private float textX, textY;

    TileView(Context context, float unit, float textScale, boolean rtl, Typeface font) {
        super(context);
        this.unit = unit;
        this.textUnit = unit * textScale;
        this.rtl = rtl;
        text.setTypeface(font);
        setFocusable(true);
        setClickable(true);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), RADIUS * unit);
            }
        });
    }

    void app(String label, Drawable banner, Drawable icon) {
        set(label, banner, banner == null ? icon : null, null, null, PLAIN, 0, 0);
    }

    void own(String label, Drawable sign, int color, int plainSign) {
        set(label, null, null, sign, null, color, 0, 0);
        if (sign != null && color == PLAIN) sign.setTint(plainSign);
    }

    void card(String label, Bitmap picture, Drawable sign, int percent, int barColor) {
        set(label, null, null, picture == null ? sign : null, picture, PLAIN, percent, barColor);
    }

    private void set(String label, Drawable banner, Drawable icon, Drawable sign, Bitmap picture, int color, int percent, int barColor) {
        name = label;
        setContentDescription(label);
        this.banner = banner;
        this.icon = icon;
        this.sign = sign;
        this.picture = picture;
        this.color = color;
        this.percent = percent;
        this.barColor = barColor;
        ink = isLight(color) ? DARK_TEXT : TEXT;
        if (sign != null) sign.setTint(ink);
        fit();
        invalidate();
    }

    /** Whether dark letters are easier to read on this colour than light ones. */
    static boolean isLight(int color) {
        return 0.299 * (color >> 16 & 255) + 0.587 * (color >> 8 & 255) + 0.114 * (color & 255) > 130;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        fit();
    }

    /** All that depends on the size is worked out here and not while drawing. */
    private void fit() {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        if (banner != null) {
            int bw = banner.getIntrinsicWidth(), bh = banner.getIntrinsicHeight();
            float scale = bw <= 0 || bh <= 0 ? 0 : Math.max((float) w / bw, (float) h / bh);
            int dw = scale == 0 ? w : Math.round(bw * scale), dh = scale == 0 ? h : Math.round(bh * scale);
            banner.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        }
        float edge = EDGE * unit;
        text.setTextSize((icon != null ? SMALL_NAME : NAME) * textUnit);
        text.setColor(ink);
        shown = TextUtils.ellipsize(name, text, w - 2 * edge, TextUtils.TruncateAt.END).toString();
        float wide = text.measureText(shown);
        textX = icon != null ? (w - wide) / 2 : rtl ? w - edge - wide : edge;
        boolean hasBar = percent > 0;
        textY = h - (icon != null ? 18 : hasBar ? 34 : 22) * unit - text.descent() * 0.6f;
        if (icon != null) {
            int size = Math.round(ICON * unit), top = Math.max(0, Math.round((textY + text.ascent() - size) / 2));
            icon.setBounds((w - size) / 2, top, (w - size) / 2 + size, top + size);
        }
        if (sign != null) {
            int size = Math.round(SIGN * unit), left = Math.round(rtl ? w - edge - size : edge);
            sign.setBounds(left, Math.round(edge * 0.8f), left + size, Math.round(edge * 0.8f) + size);
        }
        if (picture != null) {
            float scale = Math.max((float) w / picture.getWidth(), (float) h / picture.getHeight());
            if (upright()) {
                // A game's cover: whole, at the far side of the name, on the plain tile.
                int dw = Math.round((float) h * picture.getWidth() / picture.getHeight());
                box.set(rtl ? 0 : w - dw, 0, rtl ? dw : w, h);
                shown = TextUtils.ellipsize(name, text, w - dw - 1.5f * edge, TextUtils.TruncateAt.END).toString();
                if (rtl) textX = w - edge - text.measureText(shown);
            } else {
                int dw = Math.round(picture.getWidth() * scale), dh = Math.round(picture.getHeight() * scale);
                box.set((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
                // A film's picture often has its own title there: almost solid from the top of the name down, so that it cannot be read through it.
                float top = textY + text.ascent() - 4 * unit, from = Math.max(0, top - SHADE * unit);
                shade.setShader(new LinearGradient(0, from, 0, h, new int[]{0x000B1D17, 0x8C0B1D17, 0xED0B1D17, 0xF50B1D17},
                        new float[]{0, (top - from) * 0.55f / (h - from), (top - from) / (h - from), 1}, Shader.TileMode.CLAMP));
            }
        }
    }

    private boolean upright() {
        return picture.getWidth() < picture.getHeight() * 1.2f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (banner == null || banner.getOpacity() != PixelFormat.OPAQUE) canvas.drawColor(color);
        if (banner != null) {
            banner.draw(canvas);
            return;
        }
        if (picture != null) {
            canvas.drawBitmap(picture, null, box, smooth);
            if (!upright()) canvas.drawRect(0, 0, w, h, shade);
        }
        if (icon != null) icon.draw(canvas);
        if (sign != null) sign.draw(canvas);
        canvas.drawText(shown, textX, textY, text);
        if (percent <= 0) return;
        float edge = EDGE * unit, top = h - 18 * unit, high = BAR * unit, wide = w - 2 * edge, done = wide * percent / 100;
        bar(canvas, edge, wide, top, high, 0x59FFFFFF);
        bar(canvas, rtl ? edge + wide - done : edge, done, top, high, barColor);
    }

    private void bar(Canvas canvas, float left, float wide, float top, float high, int color) {
        fill.setColor(color);
        bar.set(left, top, left + wide, top + high);
        canvas.drawRoundRect(bar, high / 2, high / 2, fill);
    }

    /** Nothing in it lies on something else that a fade would show through. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
