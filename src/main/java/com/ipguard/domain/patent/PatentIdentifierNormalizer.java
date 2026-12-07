package com.ipguard.domain.patent;

import java.util.Locale;

public final class PatentIdentifierNormalizer {
    private PatentIdentifierNormalizer() { }

    /**
     * Produces a comparison key by trimming, uppercasing, and removing whitespace, commas,
     * hyphens, and slashes. This is only a duplicate-detection convenience; it encodes no
     * patent-office or legal identifier rule.
     */
    public static String normalize(String identifierDisplay) {
        String trimmed = identifierDisplay.trim();
        StringBuilder key = new StringBuilder(trimmed.length());
        trimmed.codePoints().filter(codePoint -> !Character.isWhitespace(codePoint)
                        && codePoint != ',' && codePoint != '-' && codePoint != '/')
                .forEach(key::appendCodePoint);
        return key.toString().toUpperCase(Locale.ROOT);
    }
}
