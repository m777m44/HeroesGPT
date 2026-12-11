package com.heroes.gpt;

import java.io.EOFException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;
import javax.net.ssl.SSLException;

/** Classifies failures without exposing URLs, request bodies or credentials. */
final class NetworkFailure {
    enum Kind { STOPPED, OFFLINE, TIMEOUT, DNS, TLS, CONNECTION, QUOTA, AUTH, NOT_FOUND, SERVER, UNKNOWN }
    private NetworkFailure() {}
    static Kind classify(Throwable failure) {
        Throwable t = failure;
        for (int depth = 0; t != null && depth < 8; depth++, t = t.getCause()) {
            String m = String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT);
            if (m.contains("generation_stopped")) return Kind.STOPPED;
            if (t instanceof SocketTimeoutException || m.contains("timed out") || m.contains("timeout")) return Kind.TIMEOUT;
            if (t instanceof UnknownHostException) return Kind.DNS;
            if (t instanceof SSLException) return Kind.TLS;
            if (t instanceof ConnectException || t instanceof NoRouteToHostException
                    || t instanceof SocketException || t instanceof EOFException) return Kind.CONNECTION;
            if (m.contains("429") || m.contains("402") || m.contains("quota") || m.contains("rate limit")
                    || m.contains("freeusagelimit") || m.contains("الحد المجاني") || m.contains("الحد اليومي")) return Kind.QUOTA;
            if (m.contains("401") || m.contains("403") || m.contains("يحتاج مفتاح")) return Kind.AUTH;
            if (m.contains("404") || m.contains("النموذج غير موجود")) return Kind.NOT_FOUND;
            if (m.contains("500") || m.contains("502") || m.contains("503") || m.contains("504")) return Kind.SERVER;
        }
        return Kind.UNKNOWN;
    }
    static boolean noRetry(Throwable error) {
        Kind kind = classify(error);
        String message = error == null ? "" : String.valueOf(error.getMessage());
        return message.startsWith("HTTP 400") || kind == Kind.AUTH
                || kind == Kind.NOT_FOUND || kind == Kind.QUOTA;
    }
    /**
     * A request may be repeated when it certainly never reached the server (DNS
     * or connect failure). Reads may also be repeated after a timeout or a reset;
     * writes may not, because the first one could have been applied.
     */
    static boolean safeToRepeat(String method, Throwable failure) {
        if (failure == null) return false;
        Kind kind = classify(failure);
        if (kind == Kind.STOPPED) return false;
        if (kind == Kind.DNS) return true;
        String message = String.valueOf(failure.getMessage()).toLowerCase(Locale.ROOT);
        if (failure instanceof ConnectException || failure instanceof NoRouteToHostException
                || message.contains("failed to connect") || message.contains("connect timed out")) return true;
        return "GET".equalsIgnoreCase(method) && (kind == Kind.TIMEOUT || kind == Kind.CONNECTION);
    }
    static String message(Throwable failure, boolean arabic) {
        switch (classify(failure)) {
            case STOPPED: return arabic ? "تم إيقاف الطلب." : "Request stopped.";
            case OFFLINE: return arabic ? "لا يوجد اتصال بالإنترنت. تحقق من Wi-Fi أو بيانات الهاتف ثم حاول مجددًا." : "No internet connection. Check Wi-Fi or mobile data and try again.";
            case TIMEOUT: return arabic ? "انتهت مهلة الاتصال بالمزوّد. حاول مجددًا." : "The provider timed out. Please try again.";
            case DNS: return arabic ? "تعذّر العثور على خادم المزوّد. تحقق من الشبكة وDNS." : "Could not find the provider server. Check your network and DNS.";
            case TLS: return arabic ? "تعذّر إنشاء اتصال آمن بالمزوّد. تحقق من الوقت والشبكة." : "Could not establish a secure connection. Check your clock and network.";
            case CONNECTION: return arabic ? "تعذّر الاتصال بالمزوّد أو انقطع الاتصال. حاول مجددًا." : "The connection to the provider failed or was interrupted. Please try again.";
            case QUOTA: return arabic ? "المزوّد غير متاح بسبب حد الاستخدام. حاول لاحقًا أو اختر مزوّدًا آخر." : "The provider's usage limit was reached. Try later or choose another provider.";
            case AUTH: return arabic ? "تعذّرت مصادقة المزوّد. تحقق من إعداداته ومفتاحه." : "Provider authentication failed. Check its settings and key.";
            case NOT_FOUND: return arabic ? "المزوّد أو النموذج المحدد غير موجود. تحقق من الإعدادات." : "The selected provider or model was not found. Check your settings.";
            case SERVER: return arabic ? "خادم المزوّد غير متاح حاليًا. حاول لاحقًا." : "The provider server is unavailable. Please try later.";
            default: return arabic ? "تعذّر إكمال الطلب. تحقق من المزوّد وحاول مجددًا." : "The request could not be completed. Check the provider and try again.";
        }
    }
    static Exception explained(Exception cause, boolean arabic) {
        return new Exception(message(cause, arabic), cause);
    }
}
