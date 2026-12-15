package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** TODO-R4, R5, R7, R10, R13: the pure operators {@code Decide} and {@code Apply} of the model. */
class TodoWritePolicyUnitTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant NOW = Instant.parse("2026-01-02T00:00:00Z");

    private static Todo todo(long version) {
        return new Todo(new TodoId(7), TodoTitle.of("title"), TodoStatus.OPEN, version, CREATED, CREATED);
    }

    @Test
    void aMissingTodoIsNotFoundWhateverTheVersion() {
        assertThat(TodoWritePolicy.decide(Optional.empty(), 0)).isEqualTo(WriteDecision.NOT_FOUND);
        assertThat(TodoWritePolicy.decide(Optional.empty(), 9)).isEqualTo(WriteDecision.NOT_FOUND);
    }

    @Test
    void anotherVersionIsAConflictInBothDirections() {
        assertThat(TodoWritePolicy.decide(Optional.of(todo(3)), 2)).isEqualTo(WriteDecision.CONFLICT);
        assertThat(TodoWritePolicy.decide(Optional.of(todo(3)), 4)).isEqualTo(WriteDecision.CONFLICT);
    }

    @Test
    void theSameVersionIsAccepted() {
        assertThat(TodoWritePolicy.decide(Optional.of(todo(3)), 3)).isEqualTo(WriteDecision.ACCEPT);
        assertThat(TodoWritePolicy.decide(Optional.of(todo(0)), 0)).isEqualTo(WriteDecision.ACCEPT);
    }

    @Test
    void retitleRaisesTheVersionByOneAndSetsUpdatedAt() {
        Todo next = TodoWritePolicy.apply(todo(3), new TodoChange.Retitle(TodoTitle.of("new")), NOW);

        assertThat(next).isEqualTo(new Todo(new TodoId(7), TodoTitle.of("new"), TodoStatus.OPEN, 4, CREATED, NOW));
    }

    @Test
    void statusChangeRaisesTheVersionByOneAndKeepsTheTitle() {
        Todo next = TodoWritePolicy.apply(todo(0), new TodoChange.SetStatus(TodoStatus.DONE), NOW);

        assertThat(next).isEqualTo(new Todo(new TodoId(7), TodoTitle.of("title"), TodoStatus.DONE, 1, CREATED, NOW));
    }

    @Test
    void theSameValueIsStillAChange() {
        Todo next = TodoWritePolicy.apply(todo(2), new TodoChange.SetStatus(TodoStatus.OPEN), NOW);

        assertThat(next.version()).isEqualTo(3);
        assertThat(next.updatedAt()).isEqualTo(NOW);
    }
}
