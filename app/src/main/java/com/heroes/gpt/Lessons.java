package com.heroes.gpt;

import android.content.Context;
import android.content.SharedPreferences;

/** Device storage for {@link LessonBook}: what the assistant learned from its own failures. */
final class Lessons {

    private static final String PREFS = "heroes_lessons";
    private static final String KEY = "book";
    private static LessonBook cache;

    private Lessons() {}

    private static synchronized LessonBook book(Context c) {
        if (cache == null) {
            SharedPreferences sp = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            cache = LessonBook.parse(sp.getString(KEY, ""));
        }
        return cache;
    }

    static synchronized void add(Context c, String kind, String tags, String text) {
        try {
            LessonBook b = book(c);
            b.add(kind, tags, text, System.currentTimeMillis());
            c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY, b.serialize()).apply();
        } catch (Throwable ignored) { }
    }

    /** Prompt block with the lessons that fit this request, or "". */
    static synchronized String block(Context c, String context, int max) {
        try {
            return LessonBook.promptBlock(book(c).relevant(context, max));
        } catch (Throwable t) {
            return "";
        }
    }

    static synchronized int count(Context c) {
        try { return book(c).size(); } catch (Throwable t) { return 0; }
    }

    static synchronized java.util.List<LessonBook.Lesson> all(Context c) {
        try { return book(c).all(); } catch (Throwable t) { return new java.util.ArrayList<>(); }
    }

    static synchronized void clear(Context c) {
        try {
            book(c).clear();
            c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
        } catch (Throwable ignored) { }
    }
}
