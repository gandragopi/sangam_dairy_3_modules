package com.sangam.sangamdairybackend.util;

public final class ProductIdentity {

    private ProductIdentity() {
    }

    public static String normalizeName(String name) {
        return normalizeRequired(name);
    }

    public static String normalizeCategory(String category) {
        return normalizeRequired(category);
    }

    public static String normalizePackSize(String packSize) {
        return packSize == null
                ? ""
                : trimIdentityWhitespace(packSize);
    }

    private static String normalizeRequired(String value) {

        if (value == null) {
            return null;
        }

        String normalized = trimIdentityWhitespace(value);

        return normalized.isBlank()
                ? null
                : normalized;
    }

    private static String trimIdentityWhitespace(String value) {

        int start = 0;
        int end = value.length();

        while (start < end
                && isIdentityWhitespace(value.charAt(start))) {
            start++;
        }

        while (end > start
                && isIdentityWhitespace(value.charAt(end - 1))) {
            end--;
        }

        return value.substring(start, end);
    }

    private static boolean isIdentityWhitespace(char character) {

        return character == ' '
                || character == '\t'
                || character == '\n'
                || character == '\r'
                || character == '\f'
                || character == 0x0B;
    }
}
