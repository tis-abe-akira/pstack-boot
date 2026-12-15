package com.example.todo.todo.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * What every table behind {@link TodoMapper} must do. Run by {@code TodoMapperIntegrationTest} against H2 and by
 * {@code InMemoryTodoMapperContractTest} against the in-memory table, so the two agree.
 */
@Transactional
abstract class TodoMapperContract {

    private static final Instant T0 = Instant.parse("2026-01-02T03:04:05.123456Z");
    private static final Instant T1 = Instant.parse("2026-01-02T03:05:06.654321Z");

    abstract TodoMapper mapper();

    private TodoRow inserted(String title) {
        TodoRow row = new TodoRow(mapper().nextId(), title, "OPEN", 0, T0, T0);
        mapper().insert(row);
        return row;
    }

    @Test
    void insertedRowIsReadBackUnchanged() {
        TodoRow row = inserted("first");

        assertThat(mapper().findById(row.id())).contains(row);
    }

    @Test
    void idsNeverRepeat() {
        long first = mapper().nextId();
        long second = mapper().nextId();

        assertThat(second).isGreaterThan(first);
    }

    @Test
    void findAllReturnsRowsByIdAscending() {
        TodoRow a = inserted("a");
        TodoRow b = inserted("b");
        TodoRow c = inserted("c");

        assertThat(mapper().findAll()).containsExactly(a, b, c);
    }

    @Test
    void findByIdOfAnUnknownIdIsEmpty() {
        assertThat(mapper().findById(987_654)).isEmpty();
    }

    @Test
    void updateWithTheExpectedVersionChangesTheRow() {
        TodoRow row = inserted("old");
        TodoRow next = new TodoRow(row.id(), "new", "DONE", 1, T0, T1);

        int updated = mapper().updateIfVersion(next, 0);

        assertThat(updated).isEqualTo(1);
        assertThat(mapper().findById(row.id())).contains(next);
    }

    @Test
    void updateWithAnotherVersionTouchesNothing() {
        TodoRow row = inserted("old");
        TodoRow next = new TodoRow(row.id(), "new", "DONE", 6, T0, T1);

        int updated = mapper().updateIfVersion(next, 5);

        assertThat(updated).isZero();
        assertThat(mapper().findById(row.id())).contains(row);
    }

    @Test
    void updateOfAMissingRowTouchesNothing() {
        TodoRow ghost = new TodoRow(424_242, "ghost", "OPEN", 1, T0, T1);

        assertThat(mapper().updateIfVersion(ghost, 0)).isZero();
        assertThat(mapper().findById(424_242)).isEmpty();
    }

    @Test
    void deleteWithTheExpectedVersionRemovesTheRow() {
        TodoRow row = inserted("gone");
        TodoRow other = inserted("stays");

        int deleted = mapper().deleteIfVersion(row.id(), 0);

        assertThat(deleted).isEqualTo(1);
        assertThat(mapper().findById(row.id())).isEmpty();
        assertThat(mapper().findAll()).isEqualTo(List.of(other));
    }

    @Test
    void deleteWithAnotherVersionTouchesNothing() {
        TodoRow row = inserted("stays");

        assertThat(mapper().deleteIfVersion(row.id(), 3)).isZero();
        assertThat(mapper().findById(row.id())).contains(row);
    }

    @Test
    void deleteOfAMissingRowTouchesNothing() {
        assertThat(mapper().deleteIfVersion(424_243, 0)).isZero();
    }

    @Test
    void deletedRowCannotBeUpdatedEvenWithItsLastVersion() {
        TodoRow row = inserted("gone");
        mapper().deleteIfVersion(row.id(), 0);

        int updated = mapper().updateIfVersion(new TodoRow(row.id(), "back", "OPEN", 1, T0, T1), 0);

        assertThat(updated).isZero();
        assertThat(mapper().findById(row.id())).isEmpty();
    }
}
