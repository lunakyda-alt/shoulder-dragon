package com.example.shoulderdragon;

import java.util.ArrayDeque;
import java.util.Deque;

/** Всплывающие сообщения в углу экрана. */
public final class Notices {
    public record Notice(String title, boolean on, long born) {}

    public static final long LIFE = 2200;
    private static final Deque<Notice> LIST = new ArrayDeque<>();

    public static void add(String title, boolean on) {
        LIST.addLast(new Notice(title, on, System.currentTimeMillis()));
        while (LIST.size() > 5) LIST.removeFirst();
    }

    public static Deque<Notice> current() {
        long now = System.currentTimeMillis();
        LIST.removeIf(n -> now - n.born() > LIFE);
        return LIST;
    }
}
