package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.core.error.ErrorCode;
import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** One test per outcome of TodoSafe.tla Decide: accept, conflict, notfound. */
class TodoWritePolicyUnitTest {

    private static final TodoId ID = new TodoId(7);
    private static final Todo AT_VERSION_3 =
            new Todo(ID, new TodoTitle("a"), TodoStatus.OPEN, 3, Instant.EPOCH, Instant.EPOCH);

    @Test
    void acceptsTheVersionTheClientRead() {
        assertThat(TodoWritePolicy.requireWritable(Optional.of(AT_VERSION_3), ID, 3))
                .isEqualTo(AT_VERSION_3);
    }

    @Test
    void rejectsAnOlderOrNewerVersionAsConflict() {
        for (long stale : new long[] {2, 4}) {
            assertThatThrownBy(() -> TodoWritePolicy.requireWritable(Optional.of(AT_VERSION_3), ID, stale))
                    .isInstanceOfSatisfying(TodoVersionConflictException.class, ex -> {
                        assertThat(ex.errorCode()).isEqualTo(ErrorCode.TODO_VERSION_CONFLICT);
                        assertThat(ex.messageArgs()).containsExactly(7L, stale);
                    });
        }
    }

    @Test
    void rejectsAMissingTodoAsNotFound() {
        assertThatThrownBy(() -> TodoWritePolicy.requireWritable(Optional.empty(), ID, 3))
                .isInstanceOfSatisfying(TodoNotFoundException.class, ex -> {
                    assertThat(ex.errorCode()).isEqualTo(ErrorCode.TODO_NOT_FOUND);
                    assertThat(ex.messageArgs()).containsExactly(7L);
                });
    }
}
