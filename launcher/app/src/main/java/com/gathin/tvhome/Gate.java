package com.gathin.tvhome;

/**
 * Whether the pass may go to the box's address. Home asks by itself every few seconds, and while the box is off another device can have got
 * that address. So whoever answers there first shows that he knows the pass (GoOn.proof), and again in another network, at another address,
 * after a silence and after an hour. As in the phone app of the remote. No Android in here.
 */
final class Gate {
    /** SILENT: nobody answers. STRANGER: somebody does who does not know the pass. */
    enum Answer { OPEN, SILENT, STRANGER }

    interface Proof {
        /** Null when nobody answers. */
        Boolean of(Object network, String place, String pass);
    }

    /** Longer than from one question of Home to the next: while it asks, nothing has to be shown again. */
    static final long GAP = 30_000, LASTS = 3_600_000;

    private Object network;
    private String place, pass;
    private long since, heard;
    private boolean open;

    /** Waits for the network when it has to be shown anew. */
    synchronized Answer ask(Object network, String place, String pass, long at, Proof proof) {
        if (open && at - since < LASTS && at - heard < GAP && place.equals(this.place) && pass.equals(this.pass) && network.equals(this.network)) return Answer.OPEN;
        open = false;
        Boolean knows = proof.of(network, place, pass);
        if (knows == null) return Answer.SILENT;
        if (!knows) return Answer.STRANGER;
        this.network = network;
        this.place = place;
        this.pass = pass;
        since = heard = at;
        open = true;
        return Answer.OPEN;
    }

    /** The box has answered. */
    synchronized void heard(long at) {
        heard = at;
    }

    /** It has not: whoever answers next has to show it again. */
    synchronized void shut() {
        open = false;
    }
}
