package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.core.error.RequestInvalidException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TodoChangeUnitTest {

    @Test
    void changingNothingIsNotARequest() {
        assertThatThrownBy(() -> new TodoChange(Optional.empty(), Optional.empty()))
                .isInstanceOf(RequestInvalidException.class);
    }

    @Test
    void titleAloneOrStatusAloneIsAChange() {
        assertThat(new TodoChange(Optional.of(new TodoTitle("a")), Optional.empty()).title())
                .contains(new TodoTitle("a"));
        assertThat(new TodoChange(Optional.empty(), Optional.of(TodoStatus.DONE)).status())
                .contains(TodoStatus.DONE);
    }
}
