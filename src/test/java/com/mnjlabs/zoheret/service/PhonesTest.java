package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.exception.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhonesTest {

    @ParameterizedTest
    @CsvSource({"050-123-4567, +972501234567", "+972 50 1234567, +972501234567", "+972 (0)50-1234567, +972501234567",
            "00972501234567, +972501234567", "972501234567, +972501234567", "08-8551234, +97288551234",
            "+380 67 123 4567, +380671234567"})
    void oneFormForEveryWayOfTyping(String typed, String expected) {
        assertThat(Phones.normalize(typed)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123", "05012345", "050123456789", "abc", "+97250abc4567"})
    void rejectsWhatCannotBeCalled(String typed) {
        assertThatThrownBy(() -> Phones.normalize(typed)).isInstanceOf(ApiException.class);
    }
}
