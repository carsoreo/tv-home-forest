package com.gathin.tvhome;

import android.animation.AnimatorInflater;
import android.view.KeyEvent;
import android.view.View;

/** The answer to a press: what is pressed gives way a little until OK is let go. */
final class Press {
    static final float SCALE = 0.97f;
    static final int DOWN_MS = 100, UP_MS = 140;

    private Press() { }

    static void on(View view, boolean motion) {
        view.setStateListAnimator(motion ? AnimatorInflater.loadStateListAnimator(view.getContext(), R.animator.press) : null);
    }

    static boolean isOk(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }
}
