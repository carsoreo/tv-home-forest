package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Tells a Home start that only means "the TV was switched on" from a real one. After more than 30 s of standby
 * (config_wakeUpToLastStateTimeoutMillis) Android's power-key wake hands over to the stock launcher, which returns
 * to the last input. With the stock launcher disabled it starts Home instead, over the HDMI input or app that is
 * still in front and already reopening: input, Home, input again. The start carries its reason, so MainActivity can
 * step back behind that app before the panel lights up. Not a setting: changing the 30 s needs root.
 */
final class WakeStart {
    /** Intent.EXTRA_START_REASON (hidden API), put on every Home start by the framework. */
    static final String EXTRA_START_REASON = "android.intent.extra.EXTRA_START_REASON";
    /** PowerManager.wakeReasonToString(WAKE_REASON_POWER_BUTTON). The Home button gives another reason. */
    private static final String POWER_BUTTON = "WAKE_REASON_POWER_BUTTON";

    /** The launcher's own settings are on top of Home: still Home as far as waking goes. Main thread only. */
    static boolean settingsOnTop;

    private WakeStart() { }

    /** True while Home is the last thing on screen, standby included; saved, as the process can die in standby. */
    static void setHomeInFront(Context context, boolean inFront) {
        SharedPreferences wake = context.getSharedPreferences("wake", Context.MODE_PRIVATE);
        if (wake.getBoolean("home_in_front", false) != inFront) wake.edit().putBoolean("home_in_front", inFront).apply();
    }

    static boolean homeInFront(Context context) {
        return context.getSharedPreferences("wake", Context.MODE_PRIVATE).getBoolean("home_in_front", false);
    }

    /** @param homeWasInFront Home was on screen when the TV went to sleep: then Home is the last thing shown. */
    static boolean stepsAside(String startReason, boolean homeWasInFront) {
        return POWER_BUTTON.equals(startReason) && !homeWasInFront;
    }
}
