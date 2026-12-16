package com.example.todo.todo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import com.example.todo.todo.exception.TodoAlreadyDoneException;
import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import com.example.todo.todo.mapper.InMemoryTodoMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** TODO-R3 to R10 through the service, including the race the bug model of the TLA+ spec shows. */
class TodoServiceUnitTest {

    private static final Instant T0 = Instant.parse("2026-03-04T05:06:07Z");

    private final InMemoryTodoMapper mapper = new InMemoryTodoMapper();
    private final TodoService service = new TodoService(mapper, Clock.fixed(T0, ZoneOffset.UTC));

    private Todo created(String title) {
        return service.create(TodoTitle.of(title));
    }

    private static TodoChange retitle(String title) {
        return new TodoChange.Retitle(TodoTitle.of(title));
    }

    private static TodoChange status(TodoStatus status) {
        return new TodoChange.SetStatus(status);
    }

    @Test
    void createdTodoIsOpenAtVersionZeroWithTheClockTime() {
        Todo todo = created("  first ");

        assertThat(todo.title().value()).isEqualTo("first");
        assertThat(todo.status()).isEqualTo(TodoStatus.OPEN);
        assertThat(todo.version()).isZero();
        assertThat(todo.createdAt()).isEqualTo(T0);
        assertThat(todo.updatedAt()).isEqualTo(T0);
    }

    @Test
    void idsAreNewAndNeverReusedAfterADelete() {
        Todo a = created("a");
        service.delete(a.id(), 0);
        Todo b = created("b");

        assertThat(b.id().value()).isGreaterThan(a.id().value());
    }

    @Test
    void listReturnsTodosByIdWithoutTheDeletedOnes() {
        Todo a = created("a");
        Todo b = created("b");
        Todo c = created("c");
        service.delete(b.id(), 0);

        assertThat(service.list()).containsExactly(a, c);
    }

    @Test
    void listOfNothingIsEmpty() {
        assertThat(service.list()).isEmpty();
    }

    @Test
    void acceptedChangeStoresTheNextRowAndReturnsIt() {
        Todo todo = created("old");

        Todo changed = service.update(todo.id(), 0, retitle("new"));

        assertThat(changed.title().value()).isEqualTo("new");
        assertThat(changed.version()).isEqualTo(1);
        assertThat(service.list()).containsExactly(changed);
    }

    @Test
    void changesChainWhenEachUsesTheVersionItRead() {
        Todo todo = created("t");

        Todo first = service.update(todo.id(), 0, retitle("one"));
        Todo second = service.update(todo.id(), 1, status(TodoStatus.DONE));

        assertThat(second.version()).isEqualTo(2);
        assertThat(second.title()).isEqualTo(first.title());
        assertThat(second.status()).isEqualTo(TodoStatus.DONE);
    }

    @Test
    void updateOfAMissingTodoIsNotFoundWhateverTheVersion() {
        assertThatThrownBy(() -> service.update(new TodoId(99), 5, retitle("x")))
                .isInstanceOfSatisfying(
                        TodoNotFoundException.class,
                        e -> assertThat(e.messageArgs()).containsExactly(99L));
    }

    @Test
    void updateWithAnotherVersionIsAConflictAndChangesNothing() {
        Todo todo = created("t");
        Todo changed = service.update(todo.id(), 0, retitle("one"));

        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("two")))
                .isInstanceOfSatisfying(
                        TodoVersionConflictException.class,
                        e -> assertThat(e.messageArgs())
                                .containsExactly(todo.id().value(), 0L));
        assertThat(service.list()).containsExactly(changed);
    }

    @Test
    void deleteRemovesTheTodoAndLaterOperationsAreNotFound() {
        Todo todo = created("t");

        service.delete(todo.id(), 0);

        assertThat(service.list()).isEmpty();
        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("x"))).isInstanceOf(TodoNotFoundException.class);
        assertThatThrownBy(() -> service.delete(todo.id(), 0)).isInstanceOf(TodoNotFoundException.class);
    }

    @Test
    void deleteWithAnotherVersionIsAConflictAndKeepsTheTodo() {
        Todo todo = created("t");
        Todo changed = service.update(todo.id(), 0, retitle("one"));

        assertThatThrownBy(() -> service.delete(todo.id(), 0)).isInstanceOf(TodoVersionConflictException.class);
        assertThat(service.list()).containsExactly(changed);
    }

    @Test
    void deleteOfAMissingTodoIsNotFound() {
        assertThatThrownBy(() -> service.delete(new TodoId(5), 3)).isInstanceOf(TodoNotFoundException.class);
    }

    @Test
    void aTitleChangeOnADoneTodoIsRejectedAndChangesNothing() {
        Todo todo = created("t");
        Todo done = service.update(todo.id(), 0, status(TodoStatus.DONE));

        assertThatThrownBy(() -> service.update(todo.id(), 1, retitle("late")))
                .isInstanceOfSatisfying(
                        TodoAlreadyDoneException.class,
                        e -> assertThat(e.messageArgs())
                                .containsExactly(todo.id().value()));
        assertThat(service.list()).containsExactly(done);
    }

    @Test
    void reopeningUnlocksTheTitleAndADoneTodoCanStillBeFinishedOrDeleted() {
        Todo todo = created("t");
        service.update(todo.id(), 0, status(TodoStatus.DONE));
        service.update(todo.id(), 1, status(TodoStatus.DONE));

        Todo reopened = service.update(todo.id(), 2, status(TodoStatus.OPEN));
        Todo retitled = service.update(todo.id(), 3, retitle("again"));

        assertThat(reopened.status()).isEqualTo(TodoStatus.OPEN);
        assertThat(retitled.title().value()).isEqualTo("again");
        service.update(todo.id(), 4, status(TodoStatus.DONE));
        service.delete(todo.id(), 5);
        assertThat(service.list()).isEmpty();
    }

    @Test
    void aStaleVersionIsAConflictBeforeTheDoneLock() {
        Todo todo = created("t");
        service.update(todo.id(), 0, status(TodoStatus.DONE));

        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("late")))
                .isInstanceOf(TodoVersionConflictException.class);
    }

    /** TODO-R15, decision 15: the Todo became done between the Check and the Write, so the version differs. */
    @Test
    void aTitleChangeThatLostTheRaceToDoneIsAConflictAndTheTitleSurvives() {
        Todo todo = created("t0");
        mapper.raceBeforeNextWrite(() -> service.update(todo.id(), 0, status(TodoStatus.DONE)));

        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("late")))
                .isInstanceOf(TodoVersionConflictException.class);

        assertThat(service.list().get(0).title().value()).isEqualTo("t0");
    }

    /** The counterexample of TodoBug: c2 commits between the Check and the Write of c1. */
    @Test
    void aWriteThatLostTheRaceIsRejectedAndTheWinnersChangeSurvives() {
        Todo todo = created("t0");
        mapper.raceBeforeNextWrite(() -> service.update(todo.id(), 0, status(TodoStatus.DONE)));

        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("c1")))
                .isInstanceOf(TodoVersionConflictException.class);

        List<Todo> rows = service.list();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).title().value()).isEqualTo("t0");
        assertThat(rows.get(0).status()).isEqualTo(TodoStatus.DONE);
        assertThat(rows.get(0).version()).isEqualTo(1);
    }

    @Test
    void aDeleteThatLostTheRaceIsRejectedAndTheTodoSurvives() {
        Todo todo = created("t0");
        mapper.raceBeforeNextWrite(() -> service.update(todo.id(), 0, retitle("winner")));

        assertThatThrownBy(() -> service.delete(todo.id(), 0)).isInstanceOf(TodoVersionConflictException.class);

        assertThat(service.list()).hasSize(1);
    }

    @Test
    void aChangeAfterAConcurrentDeleteIsRejectedAndTheTodoStaysDeleted() {
        Todo todo = created("t0");
        mapper.raceBeforeNextWrite(() -> service.delete(todo.id(), 0));

        assertThatThrownBy(() -> service.update(todo.id(), 0, retitle("late")))
                .isInstanceOf(TodoVersionConflictException.class);

        assertThat(service.list()).isEmpty();
    }
}
