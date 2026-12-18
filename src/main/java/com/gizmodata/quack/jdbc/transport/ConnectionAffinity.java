package com.gizmodata.quack.jdbc.transport;

import java.net.HttpCookie;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps one logical Quack connection on one server replica behind a load
 * balancer: the cookies the balancer sets ({@code Set-Cookie}) are returned on
 * every later request of the connection, and the connection id is exposed as
 * {@code X-Quack-Connection-Id} for proxies that hash on a header.
 *
 * <p>The jar belongs to a single transport, so it is never shared between
 * connections and never persisted. Domain, Path, Secure, HttpOnly and SameSite
 * are ignored: there is one origin and one path. A cookie's own expiry
 * (Max-Age or Expires) is honored; a cookie without one lives as long as the
 * connection.
 */
final class ConnectionAffinity {

    static final String CONNECTION_ID_HEADER = "X-Quack-Connection-Id";
    static final int MAX_COOKIES = 20;
    static final int MAX_COOKIE_BYTES = 4096;
    /** About 300 years; keeps {@code now + maxAge * 1000} from overflowing. */
    static final long MAX_AGE_CAP_SECONDS = 300L * 365 * 24 * 3600;

    private record Cookie(String value, long expiresAtMillis) {}

    private final Map<String, Cookie> cookies = new LinkedHashMap<>();

    /** Stores every {@code Set-Cookie} value of a response, 2xx or not. */
    synchronized void absorb(List<String> setCookieValues, long nowMillis) {
        for (String header : setCookieValues) {
            if (header == null || hasControlCharacters(header)) continue;
            List<HttpCookie> parsed;
            try {
                parsed = HttpCookie.parse(header);
            } catch (IllegalArgumentException e) {
                continue;
            }
            for (HttpCookie cookie : parsed) {
                String name = cookie.getName();
                String value = cookie.getValue() == null ? "" : cookie.getValue();
                if (name.isEmpty() || name.length() + value.length() > MAX_COOKIE_BYTES) continue;
                long maxAge = cookie.getMaxAge();
                if (maxAge == 0) {
                    cookies.remove(name);
                    continue;
                }
                long expires = maxAge < 0 ? Long.MAX_VALUE
                        : nowMillis + Math.min(maxAge, MAX_AGE_CAP_SECONDS) * 1000;
                if (cookies.containsKey(name) || cookies.size() < MAX_COOKIES) {
                    cookies.put(name, new Cookie(value, expires));
                }
            }
        }
    }

    /**
     * The {@code Cookie} header for the next request, or {@code null} when
     * there is nothing to send. Pairs from a static header (extra headers) are
     * kept unless a stored cookie has the same name: the balancer's value is
     * the fresh one.
     */
    synchronized String cookieHeader(String staticCookie, long nowMillis) {
        for (Iterator<Cookie> it = cookies.values().iterator(); it.hasNext(); ) {
            if (it.next().expiresAtMillis() <= nowMillis) it.remove();
        }
        if (cookies.isEmpty()) return null;
        List<String> pairs = new ArrayList<>();
        if (staticCookie != null) {
            for (String pair : staticCookie.split(";")) {
                String trimmed = pair.trim();
                if (trimmed.isEmpty()) continue;
                int eq = trimmed.indexOf('=');
                String name = (eq < 0 ? trimmed : trimmed.substring(0, eq)).trim();
                if (!cookies.containsKey(name)) pairs.add(trimmed);
            }
        }
        for (Map.Entry<String, Cookie> entry : cookies.entrySet()) {
            pairs.add(entry.getKey() + "=" + entry.getValue().value());
        }
        return String.join("; ", pairs);
    }

    synchronized int size() {
        return cookies.size();
    }

    private static boolean hasControlCharacters(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c < 0x20 && c != '\t') || c == 0x7F) return true;
        }
        return false;
    }
}
