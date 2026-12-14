package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.core.error.ErrorCode;
import com.example.todo.core.error.RequestInvalidException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TodoIdUnitTest {

    @Test
    void acceptsOne() {
        assertThat(new TodoId(1).value()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void rejectsNonPositiveIdsAsInvalidRequests(long value) {
        assertThatThrownBy(() -> new TodoId(value)).isInstanceOfSatisfying(RequestInvalidException.class, ex -> {
            assertThat(ex.errorCode()).isEqualTo(ErrorCode.REQUEST_INVALID);
            assertThat(ex.messageArgs()).containsExactly("id");
        });
    }
}
