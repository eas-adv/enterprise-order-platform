package com.easadv.enterpriseorderplatform.customers.domain;

import java.util.Locale;
import java.util.Objects;

public final class CustomerTaxIdentifier {

    private static final int[] CNPJ_FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] CNPJ_SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    private CustomerTaxIdentifier() {
    }

    public static String normalizeAndValidate(String value, CustomerType type) {
        Objects.requireNonNull(type, "Customer type is required");
        if (value == null) {
            throw new IllegalArgumentException("Tax identifier is required");
        }

        String normalized = value.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[./\\\\s-]", "");

        boolean valid = switch (type) {
            case INDIVIDUAL -> isValidCpf(normalized);
            case LEGAL_ENTITY -> isValidCnpj(normalized);
        };

        if (!valid) {
            throw new IllegalArgumentException("Tax identifier is invalid for customer type");
        }
        return normalized;
    }

    static boolean isValidCpf(String value) {
        if (value == null || !value.matches("\\\\d{11}") || allCharactersEqual(value)) {
            return false;
        }

        int first = cpfDigit(value.substring(0, 9), 10);
        int second = cpfDigit(value.substring(0, 9) + first, 11);
        return value.charAt(9) - '0' == first && value.charAt(10) - '0' == second;
    }

    private static int cpfDigit(String digits, int initialWeight) {
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            sum += (digits.charAt(i) - '0') * (initialWeight - i);
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    static boolean isValidCnpj(String value) {
        if (value == null
                || !value.matches("[A-Z0-9]{12}[0-9]{2}")
                || allCharactersEqual(value)) {
            return false;
        }

        int first = cnpjDigit(value.substring(0, 12), CNPJ_FIRST_WEIGHTS);
        int second = cnpjDigit(value.substring(0, 12) + first, CNPJ_SECOND_WEIGHTS);
        return value.charAt(12) - '0' == first && value.charAt(13) - '0' == second;
    }

    private static int cnpjDigit(String value, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += cnpjCharacterValue(value.charAt(i)) * weights[i];
        }

        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static int cnpjCharacterValue(char character) {
        if (character >= '0' && character <= '9') {
            return character - '0';
        }
        return character - 'A' + 17;
    }

    private static boolean allCharactersEqual(String value) {
        return value.chars().distinct().count() == 1;
    }
}
