package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * The focus highlight: a solid ring just outside the zoomed tile, with a gap so it shows on tiles of any colour,
 * white and green ones included, and never tints the artwork. One instance floats over the grid and moves between tiles.
 */
public class GlassView extends View {

    private static final int GREEN = 0xFF2FA866;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private float radius;

    public GlassView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        radius = 20f * density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2.5f * density);
        ring.setColor(GREEN);
        // Cached as a texture: moving it is one draw per frame.
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    /** Another ring colour (a festival's accent, or the app's on the cinematic shelf); 0 for the normal green. */
    void setAccent(int argb) {
        ring.setColor(argb == 0 ? GREEN : 0xFF000000 | argb);
        invalidate();
    }

    void setRadius(float px) {
        radius = px;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float tile = 6f * density;   // the tile's edge: MainActivity makes this view 6dp larger on every side
        float out = 3.75f * density; // middle of the ring, a 2.5dp gap away from the tile
        rect.set(tile - out, tile - out, getWidth() - tile + out, getHeight() - tile + out);
        canvas.drawRoundRect(rect, radius + out, radius + out, ring);
    }
}
