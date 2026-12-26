package com.carsoreo.forestsaver;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorSpace;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads the photos in a thread of its own into two bitmaps, which take turns: one is seen, the other is filled. There are never
 * more than these two, about 8 MB each. The next photo may only be asked for when the one before the last is no longer drawn.
 */
final class PhotoReader {

    /** Called in the main thread. */
    interface Listener {
        /** Null for both when there is no photo, or none but the one that was read last. */
        void onRead(String name, Bitmap photo);
    }

    private static final int TRIES = 5;

    private final Cache cache;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService thread = Executors.newSingleThreadExecutor(r -> new Thread(r, "saver-photos"));

    /** Only touched in the main thread. */
    private boolean ended;

    // Only touched in the reader's thread
    private final Order order = new Order(new Random());
    private final Bitmap[] bitmaps = new Bitmap[2];
    private int free;
    private String last;

    PhotoReader(Cache cache, Listener listener) {
        this.cache = cache;
        this.listener = listener;
    }

    void next() {
        thread.execute(() -> {
            for (int i = 0; i < TRIES; i++) {
                List<String> names = cache.names();
                String name = order.next(names);
                if (name == null || name.equals(last)) break;
                Bitmap photo = read(cache.file(name));
                if (photo == null) continue;
                bitmaps[free] = photo;
                free = 1 - free;
                last = name;
                photo.prepareToDraw();          // on its way to the graphics memory before it has to move
                tell(name, photo);
                return;
            }
            tell(null, null);
        });
    }

    private void tell(String name, Bitmap photo) {
        main.post(() -> {
            if (!ended) listener.onRead(name, photo);
        });
    }

    /** Gives the memory back. Nothing may draw the photos any more. */
    void quit() {
        ended = true;
        thread.execute(() -> {
            for (int i = 0; i < bitmaps.length; i++) drop(i);
        });
        thread.shutdown();
    }

    private Bitmap read(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        int width = options.outWidth, height = options.outHeight;
        if (width <= 0 || height <= 0) {
            file.delete();              // broken: it is fetched again with the next look at the server
            return null;
        }
        int sample = Sample.size(width, height, PhotoPage.WIDTH, PhotoPage.HEIGHT);
        long bytes = 4L * ((width + sample - 1) / sample) * ((height + sample - 1) / sample);
        if (bitmaps[free] != null && bitmaps[free].getAllocationByteCount() < bytes) drop(free);

        Bitmap photo = decode(file, sample, bitmaps[free]);
        if (photo == null) {            // the old bitmap does not fit after all, or there is no room: once more without it
            drop(free);
            photo = decode(file, sample, null);
        }
        return photo;
    }

    /** Null when it does not work out, for whatever reason: Android does not tell which. */
    private static Bitmap decode(File file, int sample, Bitmap into) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inMutable = true;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB);
        options.inBitmap = into;
        try {
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (IllegalArgumentException | OutOfMemoryError e) {
            return null;
        }
    }

    private void drop(int i) {
        if (bitmaps[i] != null) bitmaps[i].recycle();
        bitmaps[i] = null;
    }
}
