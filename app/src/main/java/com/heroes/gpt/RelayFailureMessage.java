package com.heroes.gpt;

/** Localized, sanitized summary; never includes endpoint URLs, prompts or error bodies. */
final class RelayFailureMessage {
    private RelayFailureMessage() {}

    /**
     * @param attempted real network attempts that were made
     * @param total     providers in the relay chain
     * @param skipped   providers not tried because their host was unreachable
     * @param limited   true when the caller capped the attempts before the chain ended
     * @param kind      the dominant failure
     */
    static String format(int attempted, int total, int skipped, boolean limited,
                         NetworkFailure.Kind kind, boolean arabic) {
        if (kind == NetworkFailure.Kind.OFFLINE) {
            return arabic
                    ? "لا يوجد اتصال بالإنترنت. تحقق من Wi-Fi أو بيانات الهاتف ثم حاول مجددًا."
                    : "No internet connection. Check Wi-Fi or mobile data and try again.";
        }
        String intro;
        if (limited) {
            intro = arabic ? "تعذّر الحصول على رد بعد تجربة " + attempted + " من أصل " + total + " مزوّدًا."
                    : "No response after trying " + attempted + " of " + total + " providers.";
        } else {
            intro = arabic ? "تعذّر الحصول على رد بعد تجربة كل المزوّدات المتاحة (" + attempted + " محاولة"
                    + (skipped > 0 ? "، مع تخطّي " + skipped + " على خوادم يتعذّر الوصول إليها" : "") + ")."
                    : "No response after trying every available provider (" + attempted + " attempts"
                    + (skipped > 0 ? ", " + skipped + " skipped on unreachable hosts" : "") + ").";
        }
        String hint;
        switch (kind) {
            case DNS: case CONNECTION: case TIMEOUT:
                hint = arabic ? "أغلب المحاولات واجهت مشكلة اتصال أو مهلة؛ تحقق من الإنترنت وDNS أو جرّب شبكة أخرى." : "Most attempts had a connection or timeout issue; check your network and DNS or try another network."; break;
            case TLS:
                hint = arabic ? "تعذّر الاتصال الآمن؛ تحقق من وقت الجهاز والشبكة." : "The secure connection failed; check your device time and network."; break;
            case AUTH: case QUOTA:
                hint = arabic ? "المزوّدات غير متاحة حاليًا أو بلغت حد الاستخدام؛ تحقق من إعدادات المزوّدات وحاول لاحقًا." : "Providers are unavailable or rate-limited; check provider settings and try again later."; break;
            default:
                hint = arabic ? "تحقق من إعدادات المزوّدات وحاول مجددًا." : "Check provider settings and try again.";
        }
        return intro + " " + hint;
    }
}
