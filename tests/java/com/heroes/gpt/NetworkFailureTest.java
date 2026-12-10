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
        // GitHub upload retries: only repeat a request when that cannot duplicate a write.
        check(NetworkFailure.safeToRepeat("POST", new UnknownHostException("api.github.com")), "DNS failure never reached the server");
        check(NetworkFailure.safeToRepeat("POST", new java.net.ConnectException("Connection refused")), "connect failure never reached the server");
        check(NetworkFailure.safeToRepeat("PATCH", new SocketTimeoutException("failed to connect to api.github.com (port 443) after 15000ms")), "connect timeout");
        check(!NetworkFailure.safeToRepeat("POST", new SocketTimeoutException("Read timed out")), "a write is not repeated after a read timeout");
        check(NetworkFailure.safeToRepeat("GET", new SocketTimeoutException("Read timed out")), "a read may be repeated");
        check(NetworkFailure.safeToRepeat("GET", new java.io.EOFException("unexpected end of stream")), "a reset read may be repeated");
        check(!NetworkFailure.safeToRepeat("POST", new java.net.SocketException("Connection reset")), "a reset write is not repeated");
        check(!NetworkFailure.safeToRepeat("GET", new java.io.IOException("GENERATION_STOPPED")), "stop is never retried");
        check(!NetworkFailure.safeToRepeat("GET", null), "no failure");
        check(NetworkFailure.message(new Exception("x"), true) != null
                && RelayFailureMessage.format(0, 3, 0, false, NetworkFailure.Kind.OFFLINE, false).contains("No internet"), "offline text");
        System.out.println("Network failure tests passed");
    }
}
