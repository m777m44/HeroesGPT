package com.heroes.gpt;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;

/** Preserve the chosen first candidate but try distinct provider groups before siblings. */
final class RelayOrdering {
    private RelayOrdering() {}
    static <T> List<T> diversify(List<T> items, Function<T, String> group) {
        LinkedHashMap<String, ArrayDeque<T>> groups = new LinkedHashMap<>();
        for (T item : items) groups.computeIfAbsent(group.apply(item), k -> new ArrayDeque<>()).add(item);
        List<T> ordered = new ArrayList<>(items.size());
        boolean hasMore;
        do {
            hasMore = false;
            for (ArrayDeque<T> q : groups.values()) {
                T next = q.pollFirst();
                if (next != null) ordered.add(next);
                if (!q.isEmpty()) hasMore = true;
            }
        } while (hasMore);
        return ordered;
    }
}
