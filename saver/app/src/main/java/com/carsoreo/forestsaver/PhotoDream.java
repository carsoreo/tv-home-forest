package com.carsoreo.forestsaver;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.text.format.DateFormat;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Random;

/**
 * Screensaver: your photos with the clock, the weather and a line of your own. It looks and moves like the screensaver of the
 * Forest theme for Kodi. All it shows comes from the app's own files; {@link Fetcher} keeps them like the server in the background.
 */
public final class PhotoDream extends DreamService {

    private static final long PHOTO_MS = 30_000;
    /** From the start of a photo's fade to the reading of the next one: all has come to rest by then. */
    private static final long READ_AFTER_MS = 5_000;
    /** Should the first photo take longer, the page comes up without it. */
    private static final long APPEAR_AFTER_MS = 1_000;
    private static final long FIRST_MOVE_MS = 310_000;
    private static final long MOVE_MS = 300_000;
    private static final long MOVE_AFTER_MS = 1_500;
    private static final int MOVE_LEFT_RIGHT = 60;
    private static final int MOVE_UP = 60;
    private static final int MOVE_DOWN = 30;
    private static final long MINUTE_MS = 60_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Runnable onDue = this::onDue;
    private PhotoPage page;
    private PhotoReader reader;
    private Fetcher fetcher;
    private Today today;

    private boolean running;
    /** Is it time for another photo? */
    private boolean due;
    private boolean reading;
    /** Nothing in the cache to show: the first start, or an empty folder on the server. */
    private boolean empty;
    private boolean shown;
    private String nextName;
    private Bitmap nextPhoto;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);   // any key wakes the TV back to where it was
        setFullscreen(true);
        setScreenBright(false);  // true would also keep the TV from going to standby by itself
        page = new PhotoPage(this);
        setContentView(page);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (page == null || running) return;
        running = true;
        // Android may take the window away and start again in the same service, in the middle of anything
        reading = false;
        nextName = null;
        nextPhoto = null;
        Cache cache = new Cache(getFilesDir());
        reader = new PhotoReader(cache, this::onRead);
        fetcher = new Fetcher(cache, SettingsActivity.address(this), new Fetcher.Listener() {
            @Override
            public void onToday(Today news) {
                handler.post(() -> {
                    if (!running) return;
                    today = news;
                    setLines();
                });
            }

            @Override
            public void onPhoto() {
                handler.post(PhotoDream.this::read);
            }
        });

        everyMinute();
        due = true;
        read();
        handler.postDelayed(page::appear, APPEAR_AFTER_MS);
        handler.postDelayed(this::move, FIRST_MOVE_MS);
        Thread thread = new Thread(fetcher, "saver-fetch");
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    /** The last picture stays until the window is gone. */
    @Override
    public void onDreamingStopped() {
        stop();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        stop();
        if (page != null) page.release();
        page = null;
        nextPhoto = null;
        if (reader != null) reader.quit();
        reader = null;
        super.onDetachedFromWindow();
    }

    private void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (fetcher != null) fetcher.stop();
        fetcher = null;
    }

    // ---- photos ----------------------------------------------------------------------------------

    /** Has the next photo read, unless it is there or on its way. */
    private void read() {
        if (!running || reading || nextPhoto != null) return;
        reading = true;
        reader.next();
    }

    private void onRead(String name, Bitmap photo) {
        reading = false;
        if (!running) return;
        nextName = name;
        nextPhoto = photo;
        if (empty != (photo == null && !shown)) {
            empty = !empty;
            setLines();
        }
        if (photo != null) {
            if (due) show();
        } else {
            page.appear();                      // nothing new to show: the clock alone, or the photo that is there
            if (due) dueIn30Seconds();
        }
    }

    private void dueIn30Seconds() {
        handler.removeCallbacks(onDue);
        handler.postDelayed(onDue, PHOTO_MS);
    }

    private void onDue() {
        due = true;
        if (nextPhoto != null) show();
        else read();
    }

    private void show() {
        String caption = nextName;
        shown = true;
        page.show(nextPhoto);
        page.appear();
        page.hideCaption();
        nextPhoto = null;
        due = false;
        reading = true;                         // not before the old photo is out of sight: its bitmap is the next one's
        handler.postDelayed(() -> page.setCaption(Lines.caption(caption)), PhotoPage.FADE_MS);
        handler.postDelayed(() -> {
            page.clearHidden();
            reading = false;
            read();
        }, READ_AFTER_MS);
        dueIn30Seconds();
    }

    // ---- text ------------------------------------------------------------------------------------

    private void everyMinute() {
        setLines();
        page.setNight(Night.is(ZonedDateTime.now().getHour()));
        handler.postDelayed(this::everyMinute, MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + 20);
    }

    private void setLines() {
        ZonedDateTime now = ZonedDateTime.now();
        List<Run> own = Lines.own(today, now);
        if (own.isEmpty() && empty) own = Lines.note(getString(SettingsActivity.address(this).isEmpty() ? R.string.no_address : R.string.no_photos));
        page.setLines(Lines.clock(now, DateFormat.is24HourFormat(this)), Lines.weather(today, now), own);
    }

    /** The text fades out, moves a little and fades in again, so that it does not burn in. */
    private void move() {
        page.fadeText(false);
        handler.postDelayed(() -> {
            page.moveText(between(-MOVE_LEFT_RIGHT, MOVE_LEFT_RIGHT), between(-MOVE_UP, MOVE_DOWN));
            page.fadeText(true);
        }, MOVE_AFTER_MS);
        handler.postDelayed(this::move, MOVE_MS);
    }

    private int between(int from, int to) {
        return from + random.nextInt(to - from + 1);
    }
}
