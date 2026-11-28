package com.kahvi.salon.validation;

/** Normalises phone numbers to E.164. 10-digit numbers are assumed to be US/Canada (+1). */
public final class PhoneNumbers {
    private PhoneNumbers() { }

    /** @return E.164 string, or null when the input is not a plausible phone number. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        boolean plus = trimmed.startsWith("+");
        String digits = trimmed.replaceAll("\\D", "");
        if (plus) {
            return digits.length() >= 8 && digits.length() <= 15 && digits.charAt(0) != '0' ? "+" + digits : null;
        }
        if (digits.length() == 10 && digits.charAt(0) != '0' && digits.charAt(0) != '1') return "+1" + digits;
        if (digits.length() == 11 && digits.charAt(0) == '1') return "+" + digits;
        return null;
    }

    /** Masks all but the last 4 digits, e.g. +1******3950. */
    public static String mask(String e164) {
        if (e164 == null || e164.length() < 5) return "****";
        return e164.substring(0, Math.min(2, e164.length() - 4)) + "*".repeat(e164.length() - 6) + e164.substring(e164.length() - 4);
    }
}
