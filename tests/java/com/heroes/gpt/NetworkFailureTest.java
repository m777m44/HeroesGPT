package com.heroes.gpt;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLHandshakeException;

public final class NetworkFailureTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        Exception source = new UnknownHostException("internal.example?secret=abc");
        Exception displayed = NetworkFailure.explained(source, true);
        check(displayed.getCause() == source, "original exception retained as cause");
        check(NetworkFailure.classify(displayed) == NetworkFailure.Kind.DNS, "unwrap DNS");
        check(!displayed.getMessage().contains("java.lang.Exception"), "no nested exception label");
        check(!displayed.getMessage().contains("secret"), "do not expose private details");
        check(!displayed.getMessage().contains("جارٍ إعادة"), "no claim of active retry after failure");
        check(NetworkFailure.classify(new SocketTimeoutException()) == NetworkFailure.Kind.TIMEOUT, "timeout");
        check(NetworkFailure.classify(new SSLHandshakeException("certificate")) == NetworkFailure.Kind.TLS, "TLS");
        check(NetworkFailure.classify(new Exception("HTTP 429")) == NetworkFailure.Kind.QUOTA, "rate limit");
        check(NetworkFailure.classify(new Exception("HTTP 401")) == NetworkFailure.Kind.AUTH, "auth");
        check(NetworkFailure.noRetry(new Exception("HTTP 429 quota")), "quota should fail fast for relay");
        check(NetworkFailure.noRetry(new Exception("HTTP 401")), "auth should not be retried");
        check(NetworkFailure.noRetry(new Exception("HTTP 400 bad request")), "invalid request should not retry");
        check(!NetworkFailure.noRetry(new SocketTimeoutException()), "network timeouts remain retryable");
        check(NetworkFailure.classify(new Exception("GENERATION_STOPPED")) == NetworkFailure.Kind.STOPPED, "cancellation");
        check(NetworkFailure.classify(new IllegalArgumentException("bad input")) == NetworkFailure.Kind.UNKNOWN, "unknown is not network");
        System.out.println("Network failure tests passed");
    }
}
