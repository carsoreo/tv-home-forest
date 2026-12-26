package com.gathin.tvhome;

import java.util.Arrays;

/**
 * The lava lamp's blobs, without Android: where they are at a time, and the metaball field they make together. Each
 * blob adds a soft bump to the field; where the sum passes EDGE there is lava, so blobs that come close grow a neck,
 * melt together and pinch apart. The field is computed on a coarse grid and drawn stretched; see DriftView.
 */
final class Lava {
    /** The lamp in px of a 1920x1080 screen, and a grid point every 10 of them. */
    static final float WIDTH = 720, HEIGHT = 470;
    private static final int CELL = 10;
    /** Field value at the edge of the lava; one blob alone is then as large as its radius in SHAPES. */
    static final float EDGE = 0.455f;
    /** How far a blob's field reaches, in radii. */
    private static final float REACH = 1.75f;
    /**
     * Centre x, sideways sway, radius, seconds up and down, seconds of sway, phase. The first BIG are the coral ones,
     * one of them clearly the largest. Each keeps to its own column: neighbours melt into each other's side as they pass,
     * but the middle of a small one never gets inside a big one, where its colour could only show as a stain.
     */
    private static final float[][] SHAPES = {
            {472, 12, 128, 71, 113, 0f}, {182, 12, 70, 53, 97, 2.1f},
            {80, 5, 44, 43, 79, 4f}, {298, 12, 58, 59, 101, 1.1f}, {648, 5, 36, 41, 83, 3.2f}};
    static final int BIG = 2;

    /** The lamp of a Home in rows: wider, and its two largest blobs always hang together. */
    private static final float[][] WIDE = {
            {330, 12, 150, 71, 113, 0f}, {500, 12, 100, 53, 97, 2.1f}, {46, 5, 30, 43, 79, 4f}, {832, 4, 28, 47, 89, 0.7f},
            {164, 8, 54, 59, 101, 1.1f}, {664, 10, 92, 61, 107, 3.2f}, {752, 6, 58, 41, 83, 5f}};
    private static final int WIDE_BIG = 4;
    /** The blob with a picture in it: circles that sway about a point instead of travelling. Centre, sway to each side, radius, seconds, phase. */
    private static final float[][] PICTURE = {
            {345, 208, 14, 12, 172, 67, 0f}, {530, 268, 16, 16, 132, 53, 2.1f}, {232, 292, 12, 14, 104, 59, 4f}};

    final int cols, rows, blobs;
    private final float width, height;
    private final float[][] shapes;
    private final int bigOnes;
    /** Centres and field reach of every blob after move(). */
    final float[] x, y, rx, ry;
    private final float[] sum, big, small, picture;

    Lava() {
        this(WIDTH, HEIGHT, SHAPES, BIG, false);
    }

    private Lava(float width, float height, float[][] shapes, int bigOnes, boolean pictures) {
        this.width = width;
        this.height = height;
        this.shapes = shapes;
        this.bigOnes = bigOnes;
        cols = (int) (width / CELL) + 1;
        rows = (int) (height / CELL) + 1;
        blobs = shapes.length;
        x = new float[blobs];
        y = new float[blobs];
        rx = new float[blobs];
        ry = new float[blobs];
        sum = new float[cols * rows];
        big = new float[cols * rows];
        small = new float[cols * rows];
        picture = pictures ? new float[cols * rows] : null;
    }

    /** The lamp of a Home in rows, with room for a picture. */
    static Lava wide() {
        return new Lava(880, HEIGHT, WIDE, WIDE_BIG, true);
    }

    boolean takesPictures() {
        return picture != null;
    }

    /** Works out the blob with the picture for this time; pictureTo gives it out. */
    void movePicture(float seconds) {
        Arrays.fill(picture, 0);
        for (float[] s : PICTURE) {
            double turn = 2 * Math.PI * seconds / s[5] + s[6];
            float cx = s[0] + s[2] * (float) Math.sin(turn), cy = s[1] + s[3] * (float) Math.sin(turn * 0.77 + 1), reach = s[4] * REACH;
            int c0 = Math.max(0, (int) ((cx - reach) / CELL)), c1 = Math.min(cols - 1, (int) ((cx + reach) / CELL) + 1);
            int r0 = Math.max(0, (int) ((cy - reach) / CELL)), r1 = Math.min(rows - 1, (int) ((cy + reach) / CELL) + 1);
            for (int r = r0; r <= r1; r++) {
                for (int c = c0; c <= c1; c++) {
                    float dx = (c * CELL - cx) / reach, dy = (r * CELL - cy) / reach, f = 1 - dx * dx - dy * dy;
                    if (f > 0) picture[r * cols + c] += f * f;
                }
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) picture[r * cols + c] *= rim(r, c);
        }
    }

    /** The field of the blob with the picture as bytes, 127 at its edge. level 1 is its full size; it is smaller below, and gone at 0. */
    void pictureTo(byte[] out, int stride, float level) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) out[r * stride + c] = (byte) Math.min(255, (int) (picture[r * cols + c] * level * 127 / EDGE));
        }
    }

    void move(float seconds) {
        for (int i = 0; i < blobs; i++) {
            float[] s = shapes[i];
            // A second, slower wave shifts the first, so the pattern does not visibly repeat.
            double wave = 2 * Math.PI * seconds / s[3] + s[5] + 0.6 * Math.sin(2 * Math.PI * seconds / (s[3] * 2.7) + s[5]);
            float speed = (float) Math.cos(wave);
            float stretch = 0.94f + 0.2f * speed * speed;   // long while it rises or sinks, a little flat where it turns
            float travel = height / 2 - s[2] - 24;
            x[i] = s[0] + s[1] * (float) Math.sin(2 * Math.PI * seconds / s[4] + s[5]);
            y[i] = height / 2 - travel * (float) Math.sin(wave);
            rx[i] = s[2] / stretch * REACH;
            ry[i] = s[2] * stretch * REACH;
        }
    }

    /**
     * Fills ARGB pixels: alpha is the field (127 at the edge of the lava). The colour is the one whose blobs are
     * stronger there, with a short soft seam; averaging them instead left orange stains where blobs overlap.
     */
    void render(int[] out, int bigColor, int smallColor) {
        Arrays.fill(sum, 0);
        Arrays.fill(big, 0);
        Arrays.fill(small, 0);
        for (int i = 0; i < blobs; i++) {
            float[] side = i < bigOnes ? big : small;
            int c0 = Math.max(0, (int) ((x[i] - rx[i]) / CELL)), c1 = Math.min(cols - 1, (int) ((x[i] + rx[i]) / CELL) + 1);
            int r0 = Math.max(0, (int) ((y[i] - ry[i]) / CELL)), r1 = Math.min(rows - 1, (int) ((y[i] + ry[i]) / CELL) + 1);
            for (int r = r0; r <= r1; r++) {
                for (int c = c0; c <= c1; c++) {
                    float f = bump(i, c * CELL, r * CELL);
                    sum[r * cols + c] += f;
                    side[r * cols + c] += f;
                }
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int at = r * cols + c;
                float f = sum[at];
                if (f == 0) { out[at] = 0; continue; }
                // Merged blobs bulge: flatten them before the lamp's rim instead of cutting them off there.
                f *= rim(r, c);
                int alpha = Math.min(255, (int) (f * 127 / EDGE));
                out[at] = alpha << 24 | mix(smallColor, bigColor, side(big[at], small[at]));
            }
        }
    }

    /**
     * 0 small colour, 1 big colour, with a soft seam where the big one is between equal and far stronger. On that side,
     * so that a small blob does not blush at the tip before the two touch.
     */
    private static float side(float big, float small) {
        return ramp((big - small) / (big + small), -0.1f, 0.9f);
    }

    /** 1, and less in the three outermost points of the lamp. */
    private float rim(int r, int c) {
        int from = Math.min(Math.min(r, rows - 1 - r), Math.min(c, cols - 1 - c));
        return from < 3 ? from / 3f : 1;
    }

    /** What blob i adds to the field at a point: 1 in its middle, 0 from its reach on. */
    private float bump(int i, float px, float py) {
        float dx = (px - x[i]) / rx[i], dy = (py - y[i]) / ry[i], f = 1 - dx * dx - dy * dy;
        return f <= 0 ? 0 : f * f;
    }

    private static float ramp(float v, float from, float to) {
        float t = Math.max(0, Math.min(1, (v - from) / (to - from)));
        return t * t * (3 - 2 * t);
    }

    private static int mix(int a, int b, float t) {
        int k = (int) (t * 256);
        int rb = ((a & 0xFF00FF) * (256 - k) + (b & 0xFF00FF) * k) >>> 8 & 0xFF00FF;
        int g = ((a & 0x00FF00) * (256 - k) + (b & 0x00FF00) * k) >>> 8 & 0x00FF00;
        return rb | g;
    }
}
