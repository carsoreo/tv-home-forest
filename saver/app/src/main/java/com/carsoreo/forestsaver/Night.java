package com.carsoreo.forestsaver;

/** The hours in which the photos are darker. */
final class Night {

    private static final int FROM = 23;
    private static final int TO = 7;

    private Night() { }

    static boolean is(int hour) {
        return hour >= FROM || hour < TO;
    }
}
