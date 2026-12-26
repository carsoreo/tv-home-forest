package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WakeStartTest {
    @Test public void stepsAsideForTheAppTheTvSleptOn() {
        assertTrue(WakeStart.stepsAside("WAKE_REASON_POWER_BUTTON", false));
    }

    @Test public void staysWhenTheTvSleptOnHome() {
        assertFalse(WakeStart.stepsAside("WAKE_REASON_POWER_BUTTON", true));
    }

    @Test public void homeButtonAndOtherStartsStay() {
        assertFalse(WakeStart.stepsAside("WAKE_REASON_WAKE_KEY", false));
        assertFalse(WakeStart.stepsAside("startDockOrHome", false));
        assertFalse(WakeStart.stepsAside(null, false));
    }
}
