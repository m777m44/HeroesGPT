package com.heroes.gpt;

import java.util.Locale;

/** Retry once without streaming only for explicitly unsupported or empty streams. */
final class StreamRetry {
    interface Attempt { String call(boolean stream) throws Exception; }
    interface HasPartial { boolean received(); }
    private StreamRetry() {}
    static String run(boolean streaming, Attempt attempt, HasPartial partial) throws Exception {
        try { return attempt.call(streaming); }
        catch (Exception failure) {
            if (!streaming || partial.received() || !isCompatibilityFailure(failure)) throw failure;
            return attempt.call(false);
        }
    }
    static boolean isCompatibilityFailure(Throwable failure) {
        for (int i = 0; failure != null && i < 6; i++, failure = failure.getCause()) {
            String m = String.valueOf(failure.getMessage()).toLowerCase(Locale.ROOT);
            if (m.contains("generation_stopped") || m.contains("429") || m.contains("quota")) return false;
            if (m.contains("استجابة بث فارغة") || m.contains("empty stream")) return true;
            if ((m.contains("stream") || m.contains("بث")) &&
                    (m.contains("unsupported") || m.contains("not support") || m.contains("not allowed")
                     || m.contains("not available") || m.contains("غير مدعوم"))) return true;
        }
        return false;
    }
}
