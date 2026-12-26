package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateUtils;
import android.widget.Toast;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Asks the box what there is to go on with while Home is in front, and tells it what to start (docs/continue.md). What of it is seen, and
 * where, is up to GoOnRow or RowsHome. The cards are gone when the box has not confirmed them for {@link #KEEP_MS}.
 */
final class GoOnAsk {

    interface Shown {
        /** What there is now; empty when there is nothing, or nobody answers. */
        void cards(List<GoOn.Card> cards);

        /** This one was pressed. */
        void starting(GoOn.Card card);

        /** Its picture is there now. */
        void picture(GoOn.Card card);
    }

    interface Inputs {
        /** Is that input still there? */
        boolean hasInput(String inputId);

        void openInput(String inputId);
    }

    private static final long ASK_MS = 20_000, KEEP_MS = 45_000;
    private static final long WATCH_MS = 3_000;
    /** A film may take the box this long to find. */
    private static final int WATCHES = 60;

    private final Context context;
    private final Inputs inputs;
    private final Shown shown;
    /** Pictures are read as wide as this at least; with a largest width they are made to fit it. */
    private final int pictureWidth, largestWidth;
    /** Cards from an earlier visit stay until the box has answered or not: Home comes back with the same tiles, and the focus on the same one. */
    private final boolean keepsOld;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable askAgain = this::ask;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> pictures = new HashMap<>();

    /** Tests have a box of their own. */
    Supplier<GoOn> finds;
    private GoOn box;
    private String input = "";
    private List<GoOn.Card> cards = new ArrayList<>();
    /** What there was to go on with before something came on: that has no picture of its own, but may be one of these. */
    private List<GoOn.Card> before = Collections.emptyList();
    private long confirmed = -KEEP_MS;
    private int failures;
    /** Counts the visits to Home: an answer from an earlier one is not looked at. */
    private int visit;
    private boolean resumed, starting, closed;

    GoOnAsk(Context context, int pictureWidth, int largestWidth, boolean keepsOld, Inputs inputs, Shown shown) {
        this.context = context;
        this.pictureWidth = pictureWidth;
        this.largestWidth = largestWidth;
        this.keepsOld = keepsOld;
        this.inputs = inputs;
        this.shown = shown;
        finds = () -> GoOn.box(context);
    }

    // ---- when it is asked ------------------------------------------------------------------------

    /** Home came to the front. */
    void start() {
        visit++;
        resumed = true;
        starting = false;
        failures = 0;
        pictures.values().removeIf(Objects::isNull);    // those that did not come last time are asked for again
        box = finds.get();
        input = GoOn.choices(context).getString("input", "");
        if (box == null || !input.isEmpty() && !inputs.hasInput(input)) {
            cards = new ArrayList<>();
            confirmed = -KEEP_MS;
            box = null;
        }
        if (box == null || !keepsOld) tell();
        if (box != null) ask();
    }

    /** After the TV was switched on, its inputs may appear only when Home is there already. */
    void inputAdded() {
        if (resumed && box == null) start();
    }

    void stop() {
        resumed = false;
        handler.removeCallbacks(askAgain);
    }

    void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        worker.shutdown();
    }

    private void ask() {
        handler.removeCallbacks(askAgain);
        final GoOn asked = box;
        final int from = visit;
        worker.execute(() -> {
            GoOn.Answer answer = asked.last();
            handler.post(() -> {
                if (resumed && from == visit && !starting) take(answer);
            });
        });
    }

    private void take(GoOn.Answer answer) {
        if (answer.status == 200) {
            failures = 0;
            confirmed = SystemClock.elapsedRealtime();
            cards = known(answer.cards);
            boolean soon = !cards.isEmpty() && cards.get(0).starting;
            handler.postDelayed(askAgain, soon ? WATCH_MS : ASK_MS);
        } else if (answer.status <= 0 || answer.status >= 500) {
            // Off, asleep, or the Wi-Fi is not back yet after the TV woke. Or it is somebody else: then what is known of our box is not shown.
            if (answer.status == GoOn.STRANGER) confirmed = -KEEP_MS;
            handler.postDelayed(askAgain, Math.min(ASK_MS, 1_500L << Math.min(failures++, 5)));
        } else {
            confirmed = -KEEP_MS;       // the pass is not good any more, or the box does not know the question
        }
        tell();
    }

    /** What is on, with the picture that is known of the same title. All pictures that belong to nothing any more are let go. */
    private List<GoOn.Card> known(List<GoOn.Card> now) {
        if (now.isEmpty() || !now.get(0).on) before = now;
        List<GoOn.Card> all = new ArrayList<>();
        for (GoOn.Card card : now) {
            for (GoOn.Card one : before) if (card.on && card.picture.isEmpty() && one.nameOnBox().equals(card.name)) card = card.like(one);
            all.add(card);
        }
        Set<String> seen = new HashSet<>();
        for (GoOn.Card card : before) seen.add(card.picture);
        for (GoOn.Card card : all) seen.add(card.picture);
        pictures.keySet().retainAll(seen);
        return all;
    }

    private void tell() {
        shown.cards(SystemClock.elapsedRealtime() - confirmed < KEEP_MS ? cards : Collections.emptyList());
    }

    /** What stands under a card's name, the most important first. The percent only where no bar shows it. */
    List<String> under(GoOn.Card card, boolean percent) {
        List<String> parts = new ArrayList<>();
        if (card.starting || card.on) {
            parts.add(context.getString(card.starting ? R.string.go_on_starting : card.paused ? R.string.go_on_paused : R.string.go_on_now));
            return parts;
        }
        if (card.kind.equals("show")) parts.add("S" + card.season + " E" + card.episode);
        if (card.ago >= 0) {
            long now = System.currentTimeMillis(), then = now - Math.max(60, card.ago) * 1000;     // "0 minutes ago" is none
            parts.add(DateUtils.getRelativeTimeSpanString(then, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString());
        }
        // Last, as the end is left out when there is no room for all of it.
        if (percent && card.percent > 0) parts.add(NumberFormat.getPercentInstance().format(card.percent / 100.0));
        if (!card.under.isEmpty()) parts.add(card.under);
        return parts;
    }

    // ---- pictures --------------------------------------------------------------------------------

    /** The card's picture, or null; then it is asked for once, and Shown.picture says when it is there. */
    Bitmap picture(GoOn.Card card) {
        Bitmap known = pictures.get(card.picture);
        if (known != null || card.picture.isEmpty() || pictures.containsKey(card.picture) || box == null) return known;
        pictures.put(card.picture, null);
        final GoOn asked = box;
        worker.execute(() -> {
            Bitmap read = decode(asked.picture(card));
            handler.post(() -> {
                if (closed) return;         // Home would fill its tiles, and ask for the next picture where nobody works any more
                pictures.put(card.picture, read);
                if (read != null) shown.picture(card);
            });
        });
        return null;
    }

    private Bitmap decode(byte[] file) {
        if (file == null) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(file, 0, file.length, options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, options.outWidth / pictureWidth)));
        Bitmap read = BitmapFactory.decodeByteArray(file, 0, file.length, options);
        if (read == null || largestWidth == 0 || read.getWidth() <= largestWidth) return read;
        return Bitmap.createScaledBitmap(read, largestWidth, Math.max(1, Math.round((float) read.getHeight() * largestWidth / read.getWidth())), true);
    }

    // ---- what is started -------------------------------------------------------------------------

    void press(GoOn.Card card) {
        if (card == null || starting || box == null) return;
        if (card.on) {
            openInput();
            return;
        }
        starting = true;
        handler.removeCallbacks(askAgain);
        shown.starting(card);
        final GoOn asked = box;
        final int from = visit;
        worker.execute(() -> {
            GoOn.Answer[] after = new GoOn.Answer[1];
            GoOn.Start start = asked.start(card, after);
            handler.post(() -> {
                boolean here = resumed && from == visit;
                if (from == visit) starting = false;
                if (start == GoOn.Start.STARTED) {
                    if (here) {                     // somebody who has gone elsewhere meanwhile stays there
                        openInput();
                        ask();
                    }
                    watch(asked, card.nameOnBox(), 0);
                } else if (here) {
                    String why = after[0].error.isEmpty() && start == GoOn.Start.SILENT ? context.getString(R.string.go_on_silent) : after[0].error;
                    boolean seesWhy = !after[0].cards.isEmpty() && after[0].cards.get(0).on;     // the card says what is on instead
                    if (!why.isEmpty() && !seesWhy) toast(why);
                    if (start == GoOn.Start.SILENT) confirmed = -KEEP_MS;       // a card that does not work is not shown
                    take(after[0]);
                }
            });
        });
    }

    private void openInput() {
        if (input.isEmpty()) toast(context.getString(R.string.go_on_now));
        else inputs.openInput(input);
    }

    /** The input that the box is on, or "" when none is set up or it is not there. */
    String input() {
        String set = GoOn.choices(context).getString("input", "");
        return set.isEmpty() || !inputs.hasInput(set) ? "" : set;
    }

    /**
     * Has the box open its games menu or Kodi, while its input is on the way to the screen. When a game or a film is on, or something is
     * starting, the box says no and leaves it alone: then that is what the input shows.
     */
    void open(boolean kodi) {
        GoOn asked = finds.get();
        if (asked == null) return;
        worker.execute(() -> {
            GoOn.Answer answer = asked.open(kodi);
            handler.post(() -> {
                if (answer.status == 200) watch(asked, answer.jobName, 0);
                else if (answer.status == 0) toast(context.getString(R.string.go_on_silent));
                else if (answer.status != 409 && answer.status != 423 && !answer.error.isEmpty()) toast(answer.error);
            });
        });
    }

    /** The box says after a while whether it came to anything. When it did not, that is said over whatever is on the screen. */
    private void watch(GoOn asked, String name, int times) {
        if (times == WATCHES || worker.isShutdown()) return;
        handler.postDelayed(() -> worker.execute(() -> {
            GoOn.Answer answer = asked.last();
            handler.post(() -> {
                boolean ours = answer.jobName.equals(name);
                if (answer.status == 200 && !ours) return;
                if (ours && answer.jobState.equals("failed")) toast(answer.jobText);
                else if (!ours || answer.jobState.equals("working")) watch(asked, name, times + 1);
            });
        }), WATCH_MS);
    }

    private void toast(String text) {
        Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_LONG).show();
    }
}
