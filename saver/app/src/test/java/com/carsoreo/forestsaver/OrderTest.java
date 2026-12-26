package com.carsoreo.forestsaver;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OrderTest {

    private static final List<String> FIVE = Arrays.asList("a", "b", "c", "d", "e");

    @Test
    public void everyPhotoOncePerRoundAndNeverTwiceInARow() {
        for (int seed = 0; seed < 200; seed++) {
            Order order = new Order(new Random(seed));
            String last = null;
            for (int round = 0; round < 4; round++) {
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < FIVE.size(); i++) {
                    String name = order.next(FIVE);
                    assertNotEquals(last, name);
                    seen.add(name);
                    last = name;
                }
                assertEquals(new HashSet<>(FIVE), seen);
            }
        }
    }

    @Test
    public void theOrderIsNotAlwaysTheSame() {
        Set<List<String>> orders = new HashSet<>();
        for (int seed = 0; seed < 50; seed++) {
            Order order = new Order(new Random(seed));
            List<String> round = new ArrayList<>();
            for (int i = 0; i < FIVE.size(); i++) round.add(order.next(FIVE));
            orders.add(round);
        }
        assertTrue(orders.size() > 20);
    }

    @Test
    public void photosMayArriveAndGoInTheMiddleOfARound() {
        Order order = new Order(new Random(1));
        assertEquals("a", order.next(Collections.singletonList("a")));
        assertEquals("b", order.next(Arrays.asList("a", "b")));
        assertEquals("c", order.next(Arrays.asList("b", "c")));      // a is gone, b was shown
    }

    @Test
    public void oneOrNone() {
        Order order = new Order(new Random(1));
        assertNull(order.next(Collections.emptyList()));
        assertEquals("a", order.next(Collections.singletonList("a")));
        assertEquals("a", order.next(Collections.singletonList("a")));
        assertNull(order.next(Collections.emptyList()));
    }
}
