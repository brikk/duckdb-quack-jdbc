package com.gizmodata.quack.jdbc.transport;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConnectionAffinityTest {

    private static final long NOW = 1_700_000_000_000L;

    @Test
    void sessionCookiesLiveForTheConnectionAndAttributesAreIgnored() {
        ConnectionAffinity jar = new ConnectionAffinity();
        assertNull(jar.cookieHeader(null, NOW));
        jar.absorb(List.of("AWSALB=abc123; Path=/; Secure; HttpOnly; SameSite=None"), NOW);
        assertEquals("AWSALB=abc123", jar.cookieHeader(null, NOW));
        assertEquals("AWSALB=abc123", jar.cookieHeader(null, NOW + 365L * 24 * 3600 * 1000));
    }

    @Test
    void maxAgeAndExpiresAreHonoredAndDeletionsRemove() {
        ConnectionAffinity jar = new ConnectionAffinity();
        jar.absorb(List.of("short=1; Max-Age=60", "dated=2; Expires=Thu, 01 Jan 2099 00:00:00 GMT",
                "stale=3; Expires=Thu, 01 Jan 1970 00:00:00 GMT"), NOW);
        assertEquals("short=1; dated=2", jar.cookieHeader(null, NOW));
        assertEquals("dated=2", jar.cookieHeader(null, NOW + 61_000));
        jar.absorb(List.of("dated=; Max-Age=0"), NOW);
        assertNull(jar.cookieHeader(null, NOW));
    }

    @Test
    void laterValuesReplaceAndTheJarIsBounded() {
        ConnectionAffinity jar = new ConnectionAffinity();
        jar.absorb(List.of("a=1"), NOW);
        jar.absorb(List.of("a=2"), NOW);
        assertEquals("a=2", jar.cookieHeader(null, NOW));
        for (int i = 0; i < ConnectionAffinity.MAX_COOKIES + 5; i++) {
            jar.absorb(List.of("c" + i + "=v"), NOW);
        }
        assertEquals(ConnectionAffinity.MAX_COOKIES, jar.size());
        assertEquals("a=2", jar.cookieHeader(null, NOW).split("; ")[0], "the first cookie is never evicted");
        jar.absorb(List.of("a=3"), NOW);
        assertEquals("a=3", jar.cookieHeader(null, NOW).split("; ")[0], "an existing name still updates when full");
    }

    @Test
    void garbageIsSkipped() {
        ConnectionAffinity jar = new ConnectionAffinity();
        jar.absorb(List.of("", "novalue", "ctl=\u0001bad", "x".repeat(ConnectionAffinity.MAX_COOKIE_BYTES) + "=y",
                "=noname", "ok=1"), NOW);
        assertEquals("ok=1", jar.cookieHeader(null, NOW));
    }

    @Test
    void staticCookieHeaderIsMergedWithStoredValuesWinning() {
        ConnectionAffinity jar = new ConnectionAffinity();
        assertNull(jar.cookieHeader("tenant=acme", NOW), "nothing stored: the transport sends the static header as is");
        jar.absorb(List.of("AWSALB=srv2", "tenant=stale"), NOW);
        assertEquals("region=eu; AWSALB=srv2; tenant=stale",
                jar.cookieHeader("tenant=acme; region=eu;", NOW));
    }
}
