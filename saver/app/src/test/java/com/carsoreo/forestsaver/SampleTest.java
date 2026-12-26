package com.carsoreo.forestsaver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SampleTest {

    @Test
    public void photosAreReadNoLargerThanTheyAreWorth() {
        assertEquals(1, Sample.size(1920, 1080, 1920, 1080));
        assertEquals(1, Sample.size(800, 600, 1920, 1080));
        assertEquals(1, Sample.size(2400, 1600, 1920, 1080));
        assertEquals(2, Sample.size(3840, 2160, 1920, 1080));
        assertEquals(2, Sample.size(4000, 3000, 1920, 1080));
        assertEquals(4, Sample.size(8000, 6000, 1920, 1080));
        assertEquals(4, Sample.size(20000, 1080, 1920, 1080));      // a panorama: memory comes first
    }
}
