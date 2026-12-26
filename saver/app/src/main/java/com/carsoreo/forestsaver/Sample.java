package com.carsoreo.forestsaver;

/** How a photo that is larger than the screen is read, so that it does not take more memory than it is worth. */
final class Sample {

    /** 16 MB as a bitmap; a photo of the screen's size has 2 million. */
    private static final long MOST_PIXELS = 4_000_000;

    private Sample() { }

    /** 1 for the whole picture, 2 for half its width and height, and so on: the largest that still fills the screen. */
    static int size(int width, int height, int screenWidth, int screenHeight) {
        int sample = 1;
        while (width / (sample * 2) >= screenWidth && height / (sample * 2) >= screenHeight
                || (long) (width / sample) * (height / sample) > MOST_PIXELS) sample *= 2;
        return sample;
    }
}
