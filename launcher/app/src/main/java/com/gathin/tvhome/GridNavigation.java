package com.gathin.tvhome;

/** Physical left/right boundaries for a grid whose first column follows its reading direction. */
final class GridNavigation {
    private GridNavigation() { }

    static boolean atHorizontalEdge(int position, int count, int columns, boolean rtl, boolean left) {
        boolean towardStart = left != rtl;
        if (towardStart) return position % columns == 0;
        return position % columns == columns - 1 || position == count - 1;
    }

    /**
     * How much of the rows above a tile to keep on screen when it scrolls in from below: whole rows, as many as leave
     * room for the tile, so that the first row under the clock is never cut through. Row 0 can be higher (the dock).
     */
    static int keptAbove(int row, int needed, int room, int rowHeight, int firstRowHeight) {
        int kept = 0;
        for (int above = row - 1; above >= 0; above--) {
            int height = above == 0 ? firstRowHeight : rowHeight;
            if (kept + height + needed > room) break;
            kept += height;
        }
        return kept;
    }
}
