package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LavaTest {
    private static final int BIG = 0xFFFF616B, SMALL = 0xFFFAED8F;

    @Test public void lavaStaysInsideTheLampAndNeverVanishes() {
        stays(new Lava());
        stays(Lava.wide());
    }

    private static void stays(Lava lava) {
        int[] px = new int[lava.cols * lava.rows];
        for (int s = 0; s < 3000; s += 7) {
            lava.move(s);
            lava.render(px, BIG, SMALL);
            int filled = 0;
            for (int i = 0; i < px.length; i++) {
                boolean in = px[i] >>> 24 >= 127;
                if (in) filled++;
                int c = i % lava.cols, r = i / lava.cols;
                if (c == 0 || r == 0 || c == lava.cols - 1 || r == lava.rows - 1) assertEquals(0, px[i] >>> 24);
            }
            assertTrue("t=" + s + " filled " + filled, filled > px.length / 8 && filled < px.length * 2 / 3);
        }
    }

    @Test public void coloursStayBetweenTheTwo() {
        Lava lava = new Lava();
        int[] px = new int[lava.cols * lava.rows];
        lava.move(12);
        lava.render(px, BIG, SMALL);
        for (int p : px) {
            if (p >>> 24 < 127) continue;
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            assertTrue(r >= 0xF9 && g >= 0x60 && g <= 0xED && b >= 0x6A && b <= 0x8F);
        }
    }

    @Test public void noStainsInsideTheBigBlobs() {
        noStains(new Lava());
        noStains(Lava.wide());
    }

    private static void noStains(Lava lava) {
        int[] px = new int[lava.cols * lava.rows];
        StringBuilder stains = new StringBuilder();
        for (float t = 0; t < 3000; t += 0.5f) {
            lava.move(t);
            lava.render(px, BIG, SMALL);
            // Follow every patch that is not plain coral: it has to reach the edge of the lava somewhere.
            boolean[] seen = new boolean[px.length];
            for (int i = 0; i < px.length; i++) {
                if (seen[i] || !tinted(px[i])) continue;
                boolean atEdge = false;
                java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<>();
                todo.add(i);
                seen[i] = true;
                while (!todo.isEmpty()) {
                    int at = todo.poll();
                    for (int n : new int[]{at - 1, at + 1, at - lava.cols, at + lava.cols}) {
                        if (px[n] >>> 24 < 127) atEdge = true;
                        else if (tinted(px[n]) && !seen[n]) { seen[n] = true; todo.add(n); }
                    }
                }
                if (!atEdge) stains.append(t).append(' ');
            }
        }
        assertEquals("stains at", "", stains.toString());
    }

    @Test public void thePictureCoversTheLargestBlobAndGrowsOutOfNothing() {
        Lava lava = Lava.wide();
        int stride = lava.cols + 3;
        int[] px = new int[lava.cols * lava.rows];
        byte[] cut = new byte[stride * lava.rows];
        for (int s = 0; s < 3000; s += 7) {
            lava.move(s);
            lava.render(px, BIG, SMALL);
            lava.movePicture(s);
            lava.pictureTo(cut, stride, 1);
            int large = 0;
            for (int i = 0; i < px.length; i++) {
                int c = i % lava.cols, r = i / lava.cols;
                boolean in = (cut[r * stride + c] & 255) >= 127;
                if (in) large++;
                if (c == 0 || r == 0 || c == lava.cols - 1 || r == lava.rows - 1) assertEquals(0, cut[r * stride + c]);
            }
            assertTrue("t=" + s + " " + large, large > px.length / 4 && large < px.length * 3 / 5);
            assertTrue("the middle of the largest blob", (cut[(int) (lava.y[0] / 10) * stride + (int) (lava.x[0] / 10)] & 255) >= 127);
        }
        lava.pictureTo(cut, stride, 0);
        for (byte b : cut) assertEquals(0, b);
    }

    private static boolean tinted(int p) {
        return p >>> 24 >= 127 && (p >> 8 & 255) > 0x61 + 14;
    }
}
