package com.carsoreo.forestsaver;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Every photo once in a random order, then again in another; never the same twice in a row. It is given the names that are
 * there at each step, so photos that arrive or go in the middle of a round are no problem.
 */
final class Order {

    private final Random random;
    private final Set<String> shown = new HashSet<>();
    private String last;

    Order(Random random) {
        this.random = random;
    }

    /** The next name, or null when there is none. With a single photo it is that one each time. */
    String next(Collection<String> present) {
        List<String> left = new ArrayList<>(present);
        left.removeAll(shown);
        if (left.isEmpty()) {
            shown.clear();
            left.addAll(present);
            if (left.size() > 1) left.remove(last);
        }
        if (left.isEmpty()) return null;
        last = left.get(random.nextInt(left.size()));
        shown.add(last);
        return last;
    }
}
