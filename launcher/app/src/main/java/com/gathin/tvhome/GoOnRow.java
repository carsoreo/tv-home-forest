package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The cards between the clock and the dock: the last film and the last game of the box, or what is on there (docs/continue.md).
 * GoOnAsk asks for them.
 */
final class GoOnRow implements GoOnAsk.Shown {

    interface Home {
        void focusDock();

        void focusTopButtons();

        /** The cards need the place of the line of one's own under the clock. */
        void coverLine(boolean cover);
    }

    private static final int PICTURE_W = 256;
    /** The second line's size in item_go_on.xml, for which the width there is made. */
    private static final float UNDER_SP = 18;

    private final Context context;
    private final Home home;
    private final ViewGroup row;
    private final boolean animations, reducedMotion;
    /** Asks the box; what it says comes to cards, starting and picture below. */
    final GoOnAsk ask;

    private List<GoOn.Card> cards = new ArrayList<>();
    private boolean resumed, wanted = true, fits, overLine, seen;
    /** The room for a card's text. */
    private int textWidth;

    GoOnRow(ViewGroup row, boolean animations, boolean reducedMotion, GoOnAsk.Inputs inputs, Home home) {
        context = row.getContext();
        this.row = row;
        this.home = home;
        this.animations = animations;
        this.reducedMotion = reducedMotion;
        ask = new GoOnAsk(context, PICTURE_W, 0, false, inputs, this);
        for (int i = 0; i < 2; i++) LayoutInflater.from(context).inflate(R.layout.item_go_on, row);
        for (int i = 0; i < row.getChildCount(); i++) {
            View view = row.getChildAt(i);
            fit(view);
            view.setOnClickListener(v -> ask.press((GoOn.Card) v.getTag()));
            view.setOnKeyListener(this::onKey);
            Press.on(view, animations && !reducedMotion);
            // A name that is too long for the card runs past once while the card has the focus.
            TextView name = view.findViewById(R.id.goOnName);
            view.setOnFocusChangeListener((v, focused) -> {
                name.setEllipsize(focused && animations && !reducedMotion ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
                name.setSelected(focused);
            });
        }
    }

    /** As much wider and higher as the TV's text is larger, as far as two of them fit beside each other. */
    private void fit(View view) {
        DisplayMetrics screen = context.getResources().getDisplayMetrics();
        TextView name = view.findViewById(R.id.goOnName), under = view.findViewById(R.id.goOnUnder);
        ViewGroup.MarginLayoutParams card = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        ViewGroup.MarginLayoutParams text = (ViewGroup.MarginLayoutParams) ((View) name.getParent()).getLayoutParams();
        int beside = view.getPaddingLeft() + view.getPaddingRight() + view.findViewById(R.id.goOnPicture).getLayoutParams().width
                + text.getMarginStart() + text.getMarginEnd();
        int most = (screen.widthPixels - (int) (80 * screen.density)) / 2 - card.getMarginEnd();
        card.width = Math.min(most, beside + Math.round((card.width - beside) * under.getTextSize() / (UNDER_SP * screen.density)));
        textWidth = card.width - beside;
        ViewGroup.LayoutParams all = row.getLayoutParams();
        all.height = Math.max(all.height, name.getLineHeight() + under.getLineHeight() + (int) (16 * screen.density));
    }

    /** Home came to the front. */
    void start() {
        resumed = true;
        ask.start();
    }

    void stop() {
        resumed = false;
        ask.stop();
    }

    // ---- what is seen ----------------------------------------------------------------------------

    @Override
    public void cards(List<GoOn.Card> fresh) {
        if (fresh.isEmpty()) cards = fresh;     // they keep their names while they fade
        else bind(fresh);
        update();
    }

    @Override
    public void starting(GoOn.Card card) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View view = row.getChildAt(i);
            if (view.getTag() == card) ((TextView) view.findViewById(R.id.goOnUnder)).setText(R.string.go_on_starting);
        }
    }

    @Override
    public void picture(GoOn.Card card) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View view = row.getChildAt(i);
            GoOn.Card shown = (GoOn.Card) view.getTag();
            if (shown == null || !shown.picture.equals(card.picture)) continue;
            showPicture(view, shown);
            if (!seen || !animations) continue;
            View picture = view.findViewById(R.id.goOnPicture);
            picture.setAlpha(0f);
            picture.animate().alpha(1f).setDuration(150).start();
        }
    }

    /** With the dock, as the lava lamp: the rows of apps scroll up over this place. */
    void show(boolean show) {
        wanted = show;
        update();
    }

    /** The room between what stands under the clock, with and without the line of one's own, and the name above the dock, in the parent's pixels. */
    void place(int underLine, int underClock, int bottom) {
        int height = row.getLayoutParams().height, top = GoOn.top(underLine, underClock, bottom, height);
        fits = top >= 0;
        overLine = fits && top != underLine;
        row.setTranslationY(top + (bottom - top - height) / 2f);
        update();
    }

    private void update() {
        boolean show = wanted && fits && !cards.isEmpty();
        home.coverLine(show && overLine);
        if (show == seen) return;
        seen = show;
        if (!show && row.hasFocus()) home.focusDock();
        row.animate().cancel();
        if (show) row.setVisibility(View.VISIBLE);
        if (!animations || !resumed) {
            row.setAlpha(show ? 1f : 0f);
            if (!show) row.setVisibility(View.INVISIBLE);
            return;
        }
        if (show && !reducedMotion) rise();
        // In with the lava lamp, out a little quicker.
        row.animate().alpha(show ? 1f : 0f).setDuration(show ? 180 : 120).setInterpolator(new DecelerateInterpolator(2f))
                .withEndAction(() -> {
                    if (!seen) row.setVisibility(View.INVISIBLE);
                }).start();
    }

    /** The cards come up into their place, one shortly after the other. */
    private void rise() {
        float from = 6 * context.getResources().getDisplayMetrics().density;
        for (int i = 0; i < row.getChildCount(); i++) {
            View view = row.getChildAt(i);
            view.setTranslationY(from);
            view.animate().translationY(0f).setStartDelay(i * 40L).setDuration(180).setInterpolator(new DecelerateInterpolator(2f)).start();
        }
    }

    private void bind(List<GoOn.Card> fresh) {
        if (seen && animations && !cards.isEmpty() && !fresh.isEmpty() && !cards.get(0).nameOnBox().equals(fresh.get(0).nameOnBox())) {
            // Another thing in the same place: a short dip, as the name above the dock has.
            row.setAlpha(0.4f);
            row.animate().alpha(1f).setDuration(150).setInterpolator(new DecelerateInterpolator(2f)).start();
        }
        cards = fresh;
        for (int i = 0; i < row.getChildCount(); i++) {
            View view = row.getChildAt(i);
            GoOn.Card card = i < fresh.size() ? fresh.get(i) : null;
            if (card == null) {
                if (view.isFocused()) home.focusDock();
                view.setVisibility(View.GONE);
                view.setTag(null);
                continue;
            }
            view.setTag(card);
            view.setVisibility(View.VISIBLE);
            ((TextView) view.findViewById(R.id.goOnName)).setText(card.name);
            TextView under = view.findViewById(R.id.goOnUnder);
            under.setText(GoOn.fitting(ask.under(card, true), textWidth, under.getPaint()::measureText));
            showPicture(view, card);
        }
    }

    private void showPicture(View view, GoOn.Card card) {
        ImageView picture = view.findViewById(R.id.goOnPicture);
        Bitmap known = ask.picture(card);
        if (known != null) {
            // A film's picture is as wide as the frame; a game's cover is any shape and shown whole.
            picture.setScaleType(card.isGame() ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            picture.setImageBitmap(known);
            return;
        }
        picture.setScaleType(ImageView.ScaleType.CENTER);
        picture.setImageResource(card.isGame() ? R.drawable.ic_game : R.drawable.ic_film);
    }

    // ---- the remote ------------------------------------------------------------------------------

    /** Up from the dock. False when there is no card to go to. */
    boolean focus() {
        return seen && row.getChildAt(0).requestFocus();
    }

    private boolean onKey(View view, int key, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        int at = row.indexOfChild(view);
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP:
                home.focusTopButtons();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                home.focusDock();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                View next = row.getChildAt(at + (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1));
                if (next != null && next.getVisibility() == View.VISIBLE) next.requestFocus();
                return true;
            default:
                return false;
        }
    }
}
