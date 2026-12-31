package com.errorpurifier.domain.cache.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensitiveDataSanitizerTest {

    private final SensitiveDataSanitizer sanitizer = new SensitiveDataSanitizer();

    @Test
    void masksCredentialsButKeepsDiagnosticContext() {
        String sanitized = sanitizer.sanitize("""
                java.sql.SQLException: access denied password=local-secret
                Authorization: Bearer token-value-1234567890
                jdbc:mariadb://db/app?user=alice&password=db-secret
                apiKey: AIza123456789012345678901234567890
                """);

        assertThat(sanitized).contains("java.sql.SQLException", "password=[REDACTED]", "Authorization: Bearer [REDACTED]");
        assertThat(sanitized).doesNotContain("local-secret", "token-value-1234567890", "db-secret", "AIza123456789012345678901234567890");
    }

    @Test
    void masksPrivateKeyBlock() {
        String sanitized = sanitizer.sanitize("""
                -----BEGIN PRIVATE KEY-----
                fake-private-material
                -----END PRIVATE KEY-----
                java.lang.IllegalStateException: failed
                """);

        assertThat(sanitized).contains("[REDACTED]", "java.lang.IllegalStateException");
        assertThat(sanitized).doesNotContain("fake-private-material");
    }

    @Test
    void masksQuotedAndStructuredCredentials() {
        String source = """
                password="hunter2"
                password: "yaml-secret"
                {"password":"json-secret","Authorization":"Basic dXNlcjpwYXNzL3dvcmQ="}
                Authorization: "Bearer quoted-header-token"
                message="Bearer quoted-generic-token"
                java.lang.IllegalArgumentException: diagnostic context
                """;

        String sanitized = sanitizer.sanitize(source);

        assertThat(sanitized).contains(
                "password=\"[X]\"",
                "password: \"[REDACTED]\"",
                "{\"password\":\"[REDACTED]\",\"Authorization\":\"Basic [REDACTED]\"}",
                "Authorization: \"Bearer [REDACTED]\"",
                "message=\"Bearer [REDACTED]\"",
                "java.lang.IllegalArgumentException: diagnostic context"
        );
        assertThat(sanitized).doesNotContain(
                "hunter2", "yaml-secret", "json-secret", "dXNlcjpwYXNzL3dvcmQ=",
                "quoted-header-token", "quoted-generic-token"
        );
    }

    @Test
    void masksUnterminatedPrivateKeyFromBeginDelimiterToEndOfInput() {
        String sanitized = sanitizer.sanitize("""
                before key
                -----BEGIN PRIVATE KEY-----
                unterminated-private-material
                """);

        assertEquals("before key\n[REDACTED]", sanitized);
        assertThat(sanitized).doesNotContain("unterminated-private-material");
    }

    @Test
    void preservesNonSecretJdbcParametersAndGenericDelimiters() {
        String sanitized = sanitizer.sanitize("""
                jdbc:mariadb://db/app?user=alice&password=database-secret&ssl=true&charset=utf8#fragment
                password=generic-secret&ssl=true/path#anchor
                """);

        assertThat(sanitized).contains(
                "jdbc:mariadb://db/app?user=[X]&password=[REDACTED]&ssl=true&charset=utf8#fragment",
                "password=[REDACTED]&ssl=true/path#anchor"
        );
        assertThat(sanitized).doesNotContain("alice", "database-secret", "generic-secret");
    }

    @Test
    void neverExpandsPayloadWhenSecretsAreShorterThanRedactionMarker() {
        String unit = "password=x ";
        String source = unit.repeat(1_000_000 / unit.length() + 1).substring(0, 1_000_000);

        String sanitized = sanitizer.sanitize(source);

        assertTrue(sanitized.length() <= source.length());
        assertEquals(source.length(), sanitized.length());
        assertThat(sanitized).doesNotContain("password=x");
    }

    @Test
    void handlesOneMillionCharacterAdversarialPrivateKeyPrefixesInLinearTime() {
        String unit = "-----BEGIN NOT_A_PRIVATE_KEY ";
        String source = unit.repeat(1_000_000 / unit.length() + 1).substring(0, 1_000_000);

        assertTimeout(Duration.ofSeconds(5), () -> {
            String sanitized = sanitizer.sanitize(source);
            assertEquals(source, sanitized);
        });
    }

    @Test
    void masksWholeSecretsIncludingEscapesAndSeparators() {
        String input = """
                {"password":"first/second #third &more\\"tail","ok":true}
                secret='ab cd/#ef&gh' password=abc#suffix api_key=abc/def== pwd=abc&def
                password="unterminated with spaces
                java.lang.IllegalStateException: retained
                """;
        String masked = sanitizer.sanitize(input);
        assertEquals("""
                {"password":"[REDACTED]","ok":true}
                secret='[REDACTED]' password=[REDACTED] api_key=[X] pwd=[X]
                password="[REDACTED]
                java.lang.IllegalStateException: retained
                """, masked);
        assertEquals(masked, sanitizer.sanitize(masked));
        assertTrue(masked.length() <= input.length());
    }

    @Test
    void masksPrettyPrintedValuesAndPreservesUnrelatedLines() {
        for (String newline : new String[]{"\n", "\r\n"}) {
            String json = "{\"password\":" + newline + "  \"DEMO_SUFFIX\"}";
            assertEquals("{\"password\":" + newline + "  \"[REDACTED]\"}", sanitizer.sanitize(json));
            assertEquals("password:" + newline + "  '[REDACTED]'",
                    sanitizer.sanitize("password:" + newline + "  'first / next'"));
            String empty = "password:" + newline + "java.lang.IllegalStateException: diagnostic";
            assertEquals(empty, sanitizer.sanitize(empty));
        }
        assertEquals("password=[REDACTED]", sanitizer.sanitize("password=abc}DEMO_SUFFIX"));
        assertEquals("{\"password\":[X]}", sanitizer.sanitize("{\"password\":123}"));
    }
}
