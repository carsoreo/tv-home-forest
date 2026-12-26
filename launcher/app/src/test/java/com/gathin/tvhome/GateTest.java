package com.gathin.tvhome;

import static com.gathin.tvhome.Gate.Answer.OPEN;
import static com.gathin.tvhome.Gate.Answer.SILENT;
import static com.gathin.tvhome.Gate.Answer.STRANGER;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GateTest {
    private final Gate gate = new Gate();
    private Boolean knows = true;
    private int proofs;

    private void ask(Gate.Answer answer, int proofs, Object network, String place, String pass, long at) {
        assertEquals(answer, gate.ask(network, place, pass, at, (n, p, w) -> {
            this.proofs++;
            return knows;
        }));
        assertEquals("proofs so far", proofs, this.proofs);
    }

    @Test public void onceWhileHomeGoesOnAsking() {
        for (long at = 0; at < Gate.LASTS; at += 20_000) {
            ask(OPEN, 1, "wifi", "a", "x", at);
            gate.heard(at);
        }
        ask(OPEN, 2, "wifi", "a", "x", Gate.LASTS);
    }

    @Test public void againWhenAnythingIsNotAsBefore() {
        ask(OPEN, 1, "wifi", "a", "x", 0);
        ask(OPEN, 2, "wifi", "b", "x", 0);
        ask(OPEN, 3, "cable", "b", "x", 0);
        ask(OPEN, 4, "cable", "b", "y", 0);
        ask(OPEN, 4, "cable", "b", "y", 0);
    }

    @Test public void againAfterASilence() {
        ask(OPEN, 1, "wifi", "a", "x", 0);
        ask(OPEN, 2, "wifi", "a", "x", Gate.GAP);
        gate.shut();
        ask(OPEN, 3, "wifi", "a", "x", Gate.GAP);
    }

    @Test public void closedStaysClosed() {
        knows = null;
        ask(SILENT, 1, "wifi", "a", "x", 0);
        knows = false;
        ask(STRANGER, 2, "wifi", "a", "x", 0);
        gate.heard(0);
        ask(STRANGER, 3, "wifi", "a", "x", 0);
        knows = true;
        ask(OPEN, 4, "wifi", "a", "x", 0);
    }

    @Test public void theOldOneIsNotLetInWhenANewPlaceFails() {
        ask(OPEN, 1, "wifi", "a", "x", 0);
        knows = false;
        ask(STRANGER, 2, "wifi", "b", "x", 0);
        ask(STRANGER, 3, "wifi", "a", "x", 0);
    }
}
