package com.example.todo.todo.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.todo.todo.domain.TodoStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Behaviour every {@link TodoMapper} must have: the SQL in TodoMapper.xml, and the in-memory stand-in. */
abstract class TodoMapperContract {

    private static final Instant T0 = Instant.parse("2026-01-02T03:04:05.123456Z");
    private static final Instant T1 = Instant.parse("2026-01-02T03:04:06.654321Z");

    abstract TodoMapper mapper();

    private TodoRow insertOpen(String title) {
        TodoRow row = new TodoRow(mapper().nextId(), title, TodoStatus.OPEN, 0, T0, T0);
        mapper().insert(row);
        return row;
    }

    private static TodoRow retitled(TodoRow row, String title) {
        return new TodoRow(row.id(), title, row.status(), row.version() + 1, row.createdAt(), T1);
    }

    @Test
    void insertedRowReadsBackUnchanged() {
        TodoRow row = insertOpen("牛乳を買う");
        assertThat(mapper().findById(row.id())).contains(row);
    }

    @Test
    void nextIdIncreases() {
        long first = mapper().nextId();
        assertThat(mapper().nextId()).isGreaterThan(first);
    }

    @Test
    void findAllOrdersById() {
        TodoRow a = insertOpen("a");
        TodoRow b = insertOpen("b");
        assertThat(mapper().findAll()).containsSubsequence(a, b);
    }

    @Test
    void updateWithTheCurrentVersionWritesTheRow() {
        TodoRow row = insertOpen("a");
        TodoRow next = retitled(row, "b");
        assertThat(mapper().updateIfVersion(next, 0)).isEqualTo(1);
        assertThat(mapper().findById(row.id())).contains(next);
    }

    @Test
    void secondWriteBasedOnTheSameReadIsRejected() {
        TodoRow row = insertOpen("a");
        assertThat(mapper().updateIfVersion(retitled(row, "first"), 0)).isEqualTo(1);
        assertThat(mapper().updateIfVersion(retitled(row, "second"), 0)).isZero();
        assertThat(mapper().findById(row.id())).map(TodoRow::title).contains("first");
    }

    @Test
    void updateOfAMissingRowMatchesNothing() {
        TodoRow ghost = new TodoRow(mapper().nextId(), "a", TodoStatus.OPEN, 1, T0, T1);
        assertThat(mapper().updateIfVersion(ghost, 0)).isZero();
        assertThat(mapper().findById(ghost.id())).isEmpty();
    }

    @Test
    void deleteWithAStaleVersionKeepsTheRow() {
        TodoRow row = insertOpen("a");
        assertThat(mapper().deleteIfVersion(row.id(), 1)).isZero();
        assertThat(mapper().findById(row.id())).contains(row);
    }

    @Test
    void deleteIsFinal() {
        TodoRow row = insertOpen("a");
        assertThat(mapper().deleteIfVersion(row.id(), 0)).isEqualTo(1);
        assertThat(mapper().findById(row.id())).isEmpty();
        assertThat(mapper().updateIfVersion(retitled(row, "b"), 0)).isZero();
        assertThat(mapper().findById(row.id())).isEmpty();
    }
}
