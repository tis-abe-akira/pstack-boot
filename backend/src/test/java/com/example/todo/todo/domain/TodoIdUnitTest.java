package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.core.error.ErrorCode;
import com.example.todo.core.error.RequestInvalidException;
import org.junit.jupiter.api.Test;

/** TODO-R2: an id is a positive number. */
class TodoIdUnitTest {

    @Test
    void acceptsOneAndUp() {
        assertThat(new TodoId(1).value()).isEqualTo(1);
        assertThat(new TodoId(Long.MAX_VALUE).value()).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void rejectsZeroAndNegativeAsRequestInvalid() {
        assertThatThrownBy(() -> new TodoId(0)).isInstanceOfSatisfying(RequestInvalidException.class, e -> {
            assertThat(e.errorCode()).isEqualTo(ErrorCode.REQUEST_INVALID);
            assertThat(e.messageArgs()).containsExactly("id");
        });
        assertThatThrownBy(() -> new TodoId(-1)).isInstanceOf(RequestInvalidException.class);
    }
}
