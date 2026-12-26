package com.carsoreo.forestsaver;

import java.util.Objects;

/** A piece of a line in one colour. */
final class Run {

    final String text;
    final int color;

    Run(String text, int color) {
        this.text = text;
        this.color = color;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Run && ((Run) o).text.equals(text) && ((Run) o).color == color;
    }

    @Override
    public int hashCode() {
        return Objects.hash(text, color);
    }

    @Override
    public String toString() {
        return String.format("%08X %s", color, text);
    }
}
