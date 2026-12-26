package com.carsoreo.forestsaver;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The photos and the last today.json in the app's own files, so that all is there when the server is not. */
final class Cache {

    /** Fills a file. */
    interface Writer {
        void write(FileOutputStream out) throws IOException;
    }

    private static final String UNFINISHED = ".part";

    private final File today;
    private final File photos;

    Cache(File folder) {
        today = new File(folder, "today.json");
        photos = new File(folder, "photos");
    }

    /** The photos that can be shown. */
    List<String> names() {
        List<String> names = new ArrayList<>();
        File[] files = photos.listFiles();
        if (files == null) return names;
        for (File file : files) if (Photo.isPhoto(file.getName()) && file.length() > 0) names.add(file.getName());
        return names;
    }

    File file(String name) {
        return new File(photos, name);
    }

    /** Is this photo here, and still the one the server has? */
    boolean has(Photo photo) {
        long length = file(photo.name).length();
        return length > 0 && (photo.size == 0 || photo.size == length);
    }

    void save(String name, Writer writer) throws IOException {
        photos.mkdirs();
        replace(file(name), writer);
    }

    /** Removes the photos that are no longer listed, and what a broken download left. An empty list removes nothing. */
    void clean(List<Photo> listed) {
        if (listed.isEmpty()) return;
        Set<String> keep = new HashSet<>();
        for (Photo photo : listed) keep.add(photo.name);
        File[] files = photos.listFiles();
        if (files == null) return;
        for (File file : files) if (!keep.contains(file.getName())) file.delete();
    }

    void saveToday(byte[] json) throws IOException {
        replace(today, out -> out.write(json));
    }

    /** Null when there is none. Its age is the file's. */
    Today today() {
        try (InputStream in = new FileInputStream(today)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return Today.parse(new String(out.toByteArray(), StandardCharsets.UTF_8), today.lastModified());
        } catch (IOException e) {
            return null;
        }
    }

    /** Beside it first and then in its place: whoever reads sees the old file or the new one, never half of it. */
    private static void replace(File file, Writer writer) throws IOException {
        File part = new File(file.getPath() + UNFINISHED);
        try {
            try (FileOutputStream out = new FileOutputStream(part)) {
                writer.write(out);
                out.getFD().sync();          // the TV may be unplugged at any time
            }
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            part.delete();
        }
    }
}
