package com.heroes.gpt;

/**
 * v32: what the Google sign-in said, in words. Pure Java so the wording is unit tested.
 *
 * The numbers are Google Play services status codes (CommonStatusCodes and
 * GoogleSignInStatusCodes).
 */
final class GoogleSignInText {
    static final int NETWORK_ERROR = 7;
    static final int INTERNAL_ERROR = 8;
    static final int DEVELOPER_ERROR = 10;
    static final int TIMEOUT = 15;
    static final int CANCELED = 16;
    static final int API_NOT_CONNECTED = 17;
    static final int SIGN_IN_CANCELLED = 12501;
    static final int SIGN_IN_FAILED = 12500;

    /** Why a sign-in did not finish. */
    enum Kind { CANCELLED, NETWORK, NOT_REGISTERED, NO_PLAY_SERVICES, OTHER }

    private GoogleSignInText() { }

    static Kind kind(int statusCode) {
        switch (statusCode) {
            case CANCELED:
            case SIGN_IN_CANCELLED:
                return Kind.CANCELLED;
            case NETWORK_ERROR:
            case TIMEOUT:
                return Kind.NETWORK;
            case DEVELOPER_ERROR:
            case SIGN_IN_FAILED:
                return Kind.NOT_REGISTERED;
            case API_NOT_CONNECTED:
                return Kind.NO_PLAY_SERVICES;
            default:
                return Kind.OTHER;
        }
    }

    /** True when the message should offer the package name and SHA-1 for copying. */
    static boolean showsRegistration(Kind kind) {
        return kind == Kind.NOT_REGISTERED || kind == Kind.OTHER;
    }

    static String message(Kind kind, int statusCode, String service, boolean ar, String pkg, String sha1) {
        switch (kind) {
            case CANCELLED:
                return ar ? "أُلغي تسجيل الدخول." : "Sign-in was cancelled.";
            case NETWORK:
                return ar ? "تعذّر الوصول إلى Google. تحقق من الاتصال ثم أعد المحاولة."
                        : "Google could not be reached. Check the connection and try again.";
            case NO_PLAY_SERVICES:
                return ar
                        ? "خدمات Google Play غير متوفرة أو غير محدّثة على هذا الهاتف، لذلك لا يمكن عرض قائمة حسابات Google."
                        : "Google Play services is missing or out of date on this phone, so the Google account list cannot be shown.";
            case NOT_REGISTERED:
                return (ar
                        ? "رفض Google هذا التطبيق (الرمز " + statusCode + "). يحدث هذا عندما لا يكون التطبيق مسجّلًا في "
                        + "Google Cloud بهذه القيم، أو عندما تكون واجهة " + service + " غير مفعّلة في المشروع:"
                        : "Google refused this app (code " + statusCode + "). This happens when the app is not registered in "
                        + "Google Cloud with these values, or when the " + service + " API is not enabled in that project:")
                        + registration(ar, pkg, sha1);
            default:
                if (statusCode == INTERNAL_ERROR) {
                    return (ar
                            ? "تعذّر إكمال تسجيل الدخول بسبب خطأ داخلي من خدمات Google (الرمز 8). تحقق من الاتصال وتحديث خدمات Google Play، ثم أعد المحاولة. إن استمر الخطأ، تحقّق أيضًا من إعداد OAuth في Google Cloud:"
                            : "Google Play services reported an internal sign-in error (code 8). Check your connection and update Google Play services, then try again. If it persists, also check the OAuth configuration in Google Cloud:")
                            + registration(ar, pkg, sha1);
                }
                return (ar
                        ? "لم يكتمل تسجيل الدخول (الرمز " + statusCode + "). إن تكرر ذلك فتأكد من تسجيل التطبيق في Google Cloud بهذه القيم:"
                        : "Sign-in did not finish (code " + statusCode + "). If it keeps happening, check that the app is registered in Google Cloud with these values:")
                        + registration(ar, pkg, sha1);
        }
    }

    private static String registration(boolean ar, String pkg, String sha1) {
        String sha = sha1 == null || sha1.isEmpty() ? (ar ? "(تعذّرت قراءته)" : "(could not be read)") : sha1;
        return "\n\n" + (ar ? "نوع العميل: Android" : "Client type: Android")
                + "\nPackage name: " + pkg
                + "\nSHA-1: " + sha;
    }
}
