package com.example.todo.todo.service;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import com.example.todo.todo.domain.TodoWritePolicy;
import com.example.todo.todo.domain.WriteDecision;
import com.example.todo.todo.exception.TodoAlreadyDoneException;
import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import com.example.todo.todo.mapper.TodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the model's labels in order inside one transaction: {@code Check} (findById, then Decide and Apply) and
 * {@code Write} (one compare-and-set statement). The SELECT takes no lock, so another request can commit between
 * the two; the statement's WHERE clause is the only thing that stops it (TODO-R6).
 */
@Service
public class TodoService {

    private final TodoMapper mapper;
    private final Clock clock;

    public TodoService(TodoMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Todo> list() {
        return mapper.findAll().stream().map(TodoService::toTodo).toList();
    }

    @Transactional
    public Todo create(TodoTitle title) {
        Instant now = clock.instant();
        TodoRow row = new TodoRow(mapper.nextId(), title.value(), TodoStatus.OPEN.name(), 0, now, now);
        mapper.insert(row);
        return toTodo(row);
    }

    @Transactional
    public Todo update(TodoId id, long expectedVersion, TodoChange change) {
        Todo current = check(id, expectedVersion, change);
        Todo next = TodoWritePolicy.apply(current, change, clock.instant());
        if (mapper.updateIfVersion(toRow(next), expectedVersion) == 0) {
            throw new TodoVersionConflictException(id.value(), expectedVersion);
        }
        return next;
    }

    @Transactional
    public void delete(TodoId id, long expectedVersion) {
        check(id, expectedVersion, null);
        if (mapper.deleteIfVersion(id.value(), expectedVersion) == 0) {
            throw new TodoVersionConflictException(id.value(), expectedVersion);
        }
    }

    /** The model's Check: a null change is a delete, which a done Todo does not lock. */
    private Todo check(TodoId id, long expectedVersion, TodoChange change) {
        Optional<Todo> current = mapper.findById(id.value()).map(TodoService::toTodo);
        WriteDecision decision = change == null
                ? TodoWritePolicy.decide(current, expectedVersion)
                : TodoWritePolicy.decide(current, expectedVersion, change);
        return switch (decision) {
            case NOT_FOUND -> throw new TodoNotFoundException(id.value());
            case CONFLICT -> throw new TodoVersionConflictException(id.value(), expectedVersion);
            case LOCKED -> throw new TodoAlreadyDoneException(id.value());
            case ACCEPT -> current.orElseThrow();
        };
    }

    private static Todo toTodo(TodoRow row) {
        return new Todo(
                new TodoId(row.id()),
                new TodoTitle(row.title()),
                TodoStatus.valueOf(row.status()),
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    private static TodoRow toRow(Todo todo) {
        return new TodoRow(
                todo.id().value(),
                todo.title().value(),
                todo.status().name(),
                todo.version(),
                todo.createdAt(),
                todo.updatedAt());
    }
}
