package com.carsoreo.forestsaver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class NightTest {

    @Test
    public void from23To7() {
        for (int hour = 0; hour < 24; hour++) assertEquals("hour " + hour, hour == 23 || hour <= 6, Night.is(hour));
    }
}
