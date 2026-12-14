package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TodoUnitTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant LATER = Instant.parse("2026-01-02T00:00:00Z");
    private static final Todo OPEN_V0 = Todo.create(new TodoId(1), new TodoTitle("a"), CREATED);

    @Test
    void newTodoIsOpenAtVersionZero() {
        assertThat(OPEN_V0)
                .isEqualTo(new Todo(new TodoId(1), new TodoTitle("a"), TodoStatus.OPEN, 0, CREATED, CREATED));
    }

    @Test
    void retitleKeepsStatusAndIncrementsVersion() {
        Todo next = OPEN_V0.apply(new TodoChange(Optional.of(new TodoTitle("b")), Optional.empty()), LATER);
        assertThat(next).isEqualTo(new Todo(new TodoId(1), new TodoTitle("b"), TodoStatus.OPEN, 1, CREATED, LATER));
    }

    @Test
    void statusChangesBothWaysAndKeepsTitle() {
        Todo done = OPEN_V0.apply(new TodoChange(Optional.empty(), Optional.of(TodoStatus.DONE)), LATER);
        Todo reopened = done.apply(new TodoChange(Optional.empty(), Optional.of(TodoStatus.OPEN)), LATER);
        assertThat(done).isEqualTo(new Todo(new TodoId(1), new TodoTitle("a"), TodoStatus.DONE, 1, CREATED, LATER));
        assertThat(reopened.status()).isEqualTo(TodoStatus.OPEN);
        assertThat(reopened.version()).isEqualTo(2);
    }
}
