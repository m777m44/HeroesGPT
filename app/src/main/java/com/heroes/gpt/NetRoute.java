package com.heroes.gpt;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * v32: opens every outgoing connection of the app. Normally this is a plain
 * {@code URL.openConnection()}. When the phone's DNS cannot resolve the host and a public
 * resolver can (see {@link DnsFallback}), the connection goes straight to the address that
 * resolver gave, while TLS still names the real host (SNI) and the certificate is still checked
 * against the real host name. The "Host" header carries the real name as well.
 *
 * Pure Java (no Android) so it is covered by JVM tests.
 */
final class NetRoute {
    private NetRoute() { }

    static HttpURLConnection open(String url) throws IOException {
        return open(new URL(url));
    }

    static HttpURLConnection open(URL url) throws IOException {
        String protocol = url.getProtocol();
        if ("https".equals(protocol) || "http".equals(protocol)) {
            InetAddress[] found = null;
            try {
                found = DnsFallback.lookupIfSystemFails(url.getHost());
            } catch (Throwable ignored) {
                // The fallback must never be the reason a request fails.
            }
            if (found != null && found.length > 0) return direct(url, found[0]);
        }
        return (HttpURLConnection) url.openConnection();
    }

    /** A connection to {@code address} that behaves towards the server as one to {@code url}. */
    static HttpURLConnection direct(URL url, InetAddress address) throws IOException {
        final String host = url.getHost();
        URL byAddress = new URL(url.getProtocol(), address.getHostAddress(), url.getPort(), url.getFile());
        HttpURLConnection c = (HttpURLConnection) byAddress.openConnection();
        c.setRequestProperty("Host", url.getPort() > 0 && url.getPort() != url.getDefaultPort()
                ? host + ":" + url.getPort() : host);
        if (c instanceof HttpsURLConnection) {
            HttpsURLConnection secure = (HttpsURLConnection) c;
            secure.setSSLSocketFactory(new NamedFactory(HttpsURLConnection.getDefaultSSLSocketFactory(), host));
            // The connection was opened by address; the certificate must match the real name.
            secure.setHostnameVerifier((ignoredAddress, session) -> certificateIsFor(host, session));
        }
        return c;
    }

    /**
     * True when the server's certificate was issued for {@code host}. The platform's own check is
     * asked first; where the platform refuses every name it is not connecting to itself (the
     * desktop JVM does), the names in the certificate are compared here by the same rule
     * (RFC 6125: subject alternative names of type DNS, one wildcard label on the left).
     * The certificate chain itself is always checked by the platform's trust manager.
     */
    static boolean certificateIsFor(String host, SSLSession session) {
        try {
            if (HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)) return true;
        } catch (Throwable ignored) { }
        try {
            Certificate[] chain = session.getPeerCertificates();
            if (chain == null || chain.length == 0 || !(chain[0] instanceof X509Certificate)) return false;
            Collection<List<?>> names = ((X509Certificate) chain[0]).getSubjectAlternativeNames();
            if (names == null) return false;
            for (List<?> entry : names) {
                if (entry == null || entry.size() < 2 || !(entry.get(0) instanceof Integer)) continue;
                // 2 = dNSName
                if ((Integer) entry.get(0) == 2 && entry.get(1) instanceof String
                        && matchesName(host, (String) entry.get(1))) {
                    return true;
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** One certificate name against a host name: equal, or "*.rest" covering exactly one label. */
    static boolean matchesName(String host, String pattern) {
        if (host == null || pattern == null) return false;
        String h = host.trim().toLowerCase(Locale.US);
        String p = pattern.trim().toLowerCase(Locale.US);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        if (p.endsWith(".")) p = p.substring(0, p.length() - 1);
        if (h.isEmpty() || p.isEmpty() || DnsFallback.isLiteral(h)) return false;
        if (p.indexOf('*') < 0) return h.equals(p);
        if (!p.startsWith("*.") || p.indexOf('*', 1) >= 0) return false;
        String rest = p.substring(1);                       // ".example.com"
        if (rest.indexOf('.', 1) < 0) return false;         // "*.com" covers nothing
        if (!h.endsWith(rest) || h.length() == rest.length()) return false;
        String label = h.substring(0, h.length() - rest.length());
        return label.indexOf('.') < 0;
    }

    /** Creates TLS sockets that present and expect {@code host}, whatever address they connect to. */
    static final class NamedFactory extends SSLSocketFactory {
        private final SSLSocketFactory base;
        private final String host;

        NamedFactory(SSLSocketFactory base, String host) {
            this.base = base;
            this.host = host;
        }

        private Socket named(Socket s) {
            if (s instanceof SSLSocket) {
                try {
                    SSLSocket ssl = (SSLSocket) s;
                    SSLParameters p = ssl.getSSLParameters();
                    p.setServerNames(Collections.<SNIServerName>singletonList(new SNIHostName(host)));
                    ssl.setSSLParameters(p);
                } catch (Throwable ignored) {
                    // The socket was already created for the host name; this only repeats it.
                }
            }
            return s;
        }

        @Override public String[] getDefaultCipherSuites() { return base.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return base.getSupportedCipherSuites(); }

        @Override public Socket createSocket(Socket s, String ignoredAddress, int port, boolean autoClose)
                throws IOException {
            return named(base.createSocket(s, host, port, autoClose));
        }

        @Override public Socket createSocket() throws IOException {
            return named(base.createSocket());
        }

        @Override public Socket createSocket(String address, int port) throws IOException {
            Socket plain = new Socket(address, port);
            return named(base.createSocket(plain, host, port, true));
        }

        @Override public Socket createSocket(String address, int port, InetAddress local, int localPort)
                throws IOException {
            Socket plain = new Socket(address, port, local, localPort);
            return named(base.createSocket(plain, host, port, true));
        }

        @Override public Socket createSocket(InetAddress address, int port) throws IOException {
            Socket plain = new Socket(address, port);
            return named(base.createSocket(plain, host, port, true));
        }

        @Override public Socket createSocket(InetAddress address, int port, InetAddress local, int localPort)
                throws IOException {
            Socket plain = new Socket(address, port, local, localPort);
            return named(base.createSocket(plain, host, port, true));
        }
    }
}
