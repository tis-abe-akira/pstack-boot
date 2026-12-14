package com.example.todo.todo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import com.example.todo.todo.mapper.InMemoryTodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TodoServiceUnitTest {

    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    private final InMemoryTodoMapper mapper = new InMemoryTodoMapper();
    private final TodoService service = new TodoService(mapper, Clock.fixed(NOW, ZoneOffset.UTC));

    private static TodoChange retitle(String title) {
        return new TodoChange(Optional.of(new TodoTitle(title)), Optional.empty());
    }

    private Optional<Todo> stored(TodoId id) {
        return mapper.findById(id.value()).map(TodoRow::toTodo);
    }

    @Test
    void createStoresAnOpenTodoAtVersionZero() {
        Todo created = service.create(new TodoTitle("a"));
        assertThat(created).isEqualTo(new Todo(new TodoId(1), new TodoTitle("a"), TodoStatus.OPEN, 0, NOW, NOW));
        assertThat(service.list()).containsExactly(created);
    }

    @Test
    void listReturnsTodosInIdOrder() {
        Todo first = service.create(new TodoTitle("a"));
        Todo second = service.create(new TodoTitle("b"));
        assertThat(service.list()).containsExactly(first, second);
    }

    @Test
    void updateWithTheReadVersionStoresAndReturnsTheNextTodo() {
        Todo created = service.create(new TodoTitle("a"));
        Todo updated = service.update(created.id(), 0, retitle("b"));
        assertThat(updated.title()).isEqualTo(new TodoTitle("b"));
        assertThat(updated.version()).isEqualTo(1);
        assertThat(stored(created.id())).contains(updated);
    }

    @Test
    void updateWithAStaleVersionIsAConflictAndChangesNothing() {
        Todo created = service.create(new TodoTitle("a"));
        Todo first = service.update(created.id(), 0, retitle("first"));
        assertThatThrownBy(() -> service.update(created.id(), 0, retitle("second")))
                .isInstanceOf(TodoVersionConflictException.class);
        assertThat(stored(created.id())).contains(first);
    }

    @Test
    void updateOfAMissingTodoIsNotFound() {
        assertThatThrownBy(() -> service.update(new TodoId(99), 0, retitle("a")))
                .isInstanceOf(TodoNotFoundException.class);
    }

    @Test
    void writeThatLandsBetweenCheckAndWriteWinsAndTheLaterOneIsAConflict() {
        Todo created = service.create(new TodoTitle("a"));
        mapper.raceBeforeNextWrite(() -> service.update(created.id(), 0, retitle("racer")));
        assertThatThrownBy(() -> service.update(created.id(), 0, retitle("slow")))
                .isInstanceOf(TodoVersionConflictException.class);
        assertThat(stored(created.id())).map(Todo::title).contains(new TodoTitle("racer"));
    }

    @Test
    void deleteWithTheReadVersionRemovesTheTodo() {
        Todo created = service.create(new TodoTitle("a"));
        service.delete(created.id(), 0);
        assertThat(stored(created.id())).isEmpty();
    }

    @Test
    void deleteWithAStaleVersionIsAConflictAndKeepsTheTodo() {
        Todo created = service.create(new TodoTitle("a"));
        assertThatThrownBy(() -> service.delete(created.id(), 1)).isInstanceOf(TodoVersionConflictException.class);
        assertThat(stored(created.id())).contains(created);
    }

    @Test
    void deleteOfAMissingTodoIsNotFound() {
        assertThatThrownBy(() -> service.delete(new TodoId(99), 0)).isInstanceOf(TodoNotFoundException.class);
    }

    @Test
    void deleteRacedByAnUpdateIsAConflictAndKeepsTheUpdate() {
        Todo created = service.create(new TodoTitle("a"));
        mapper.raceBeforeNextWrite(() -> service.update(created.id(), 0, retitle("racer")));
        assertThatThrownBy(() -> service.delete(created.id(), 0)).isInstanceOf(TodoVersionConflictException.class);
        assertThat(stored(created.id())).map(Todo::version).contains(1L);
    }
}
