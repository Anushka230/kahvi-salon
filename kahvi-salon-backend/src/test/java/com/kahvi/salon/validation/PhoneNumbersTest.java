package com.kahvi.salon.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @Test
    void normalizesCommonUsFormats() {
        assertThat(PhoneNumbers.normalize("(630) 759-3950")).isEqualTo("+16307593950");
        assertThat(PhoneNumbers.normalize("630-759-3950")).isEqualTo("+16307593950");
        assertThat(PhoneNumbers.normalize("1 630 759 3950")).isEqualTo("+16307593950");
        assertThat(PhoneNumbers.normalize("+1 (630) 759-3950")).isEqualTo("+16307593950");
    }

    @Test
    void acceptsInternationalE164() {
        assertThat(PhoneNumbers.normalize("+44 20 7946 0958")).isEqualTo("+442079460958");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "abc", "12345", "0123456789", "+0123456789", "1234567890123456789"})
    void rejectsInvalid(String raw) {
        assertThat(PhoneNumbers.normalize(raw)).isNull();
    }

    @Test
    void masksAllButLastFour() {
        assertThat(PhoneNumbers.mask("+16307593950")).endsWith("3950").contains("*");
    }
}
