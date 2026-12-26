package com.carsoreo.forestsaver;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One line of text in several colours with a small hard shadow, as Kodi draws it. Sizes are pixels of the 1920 x 1080 page. */
@SuppressLint("ViewConstructor")
final class TextLine extends View {

    private static final int SHADOW = 0xB0000000;

    private final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
    private final int width;
    private final int size;
    private final boolean atRight;
    private List<Run> given = Collections.emptyList();
    private List<Run> shown = Collections.emptyList();
    private float length;

    TextLine(Context context, Typeface font, int size, float spacing, int width, boolean atRight) {
        super(context);
        this.width = width;
        this.size = size;
        this.atRight = atRight;
        paint.setTypeface(font);
        paint.setTextSize(size);
        paint.setLetterSpacing(spacing);
    }

    /** From the top of this view to the line the letters stand on. */
    int baseline() {
        return size;
    }

    void set(List<Run> line) {
        if (line.equals(given)) return;
        given = line;
        shown = new ArrayList<>();
        length = 0;
        for (Run run : line) {
            float left = width - length;
            String text = TextUtils.ellipsize(run.text, paint, left, TextUtils.TruncateAt.END).toString();
            if (!text.isEmpty()) shown.add(new Run(text, run.color));
            length += paint.measureText(text);
            if (!text.equals(run.text)) break;      // the line is full
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(width + 1, size + size / 2);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float start = atRight ? width - length : 0;
        draw(canvas, start + 1, baseline() + 1, true);
        draw(canvas, start, baseline(), false);
    }

    private void draw(Canvas canvas, float x, float y, boolean shadow) {
        for (Run run : shown) {
            paint.setColor(shadow ? SHADOW : run.color);
            canvas.drawText(run.text, x, y, paint);
            x += paint.measureText(run.text);
        }
    }
}
