package com.heroes.gpt;

/** Localized, sanitized summary; never includes endpoint URLs, prompts or error bodies. */
final class RelayFailureMessage {
    private RelayFailureMessage() {}
    static String format(int attempted, boolean deadline, NetworkFailure.Kind kind, boolean arabic) {
        String intro = arabic ? "تعذّر الحصول على رد بعد تجربة " + attempted + " من المزوّدات."
                : "No response after trying " + attempted + " providers.";
        String hint;
        switch (kind) {
            case DNS: case CONNECTION: case TIMEOUT:
                hint = arabic ? "آخر محاولة واجهت مشكلة اتصال أو مهلة؛ تحقق من الإنترنت وDNS." : "The last attempt had a connection or timeout issue; check your network and DNS."; break;
            case TLS:
                hint = arabic ? "تعذّر الاتصال الآمن في آخر محاولة؛ تحقق من الوقت والشبكة." : "The last secure connection failed; check your device time and network."; break;
            case AUTH: case QUOTA:
                hint = arabic ? "آخر مزوّد غير متاح حاليًا؛ تحقق من إعدادات المزوّدات وحاول مجددًا." : "The last provider is unavailable; check provider settings and try again."; break;
            default:
                hint = arabic ? "تحقق من إعدادات المزوّدات وحاول مجددًا." : "Check provider settings and try again.";
        }
        if (deadline) hint += arabic ? " انتهت مهلة المحاولة قبل تجربة كل البدائل." : " The time budget ended before every alternative was tried.";
        return intro + " " + hint;
    }
}
