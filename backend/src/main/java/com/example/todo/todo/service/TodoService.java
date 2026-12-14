package com.example.todo.todo.service;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoTitle;
import com.example.todo.todo.domain.TodoWritePolicy;
import com.example.todo.todo.exception.TodoVersionConflictException;
import com.example.todo.todo.mapper.TodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use cases of specs/todo/requirements.md. A write is TodoSafe.tla's Check (read, then the pure policy) followed
 * by Write (one CAS statement); a CAS that matches no row means another write got in between, so it is a conflict.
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
        return mapper.findAll().stream().map(TodoRow::toTodo).toList();
    }

    @Transactional
    public Todo create(TodoTitle title) {
        Todo todo = Todo.create(new TodoId(mapper.nextId()), title, clock.instant());
        mapper.insert(TodoRow.of(todo));
        return todo;
    }

    @Transactional
    public Todo update(TodoId id, long expectedVersion, TodoChange change) {
        Todo next =
                TodoWritePolicy.requireWritable(find(id), id, expectedVersion).apply(change, clock.instant());
        if (mapper.updateIfVersion(TodoRow.of(next), expectedVersion) == 0) {
            throw new TodoVersionConflictException(id, expectedVersion);
        }
        return next;
    }

    @Transactional
    public void delete(TodoId id, long expectedVersion) {
        TodoWritePolicy.requireWritable(find(id), id, expectedVersion);
        if (mapper.deleteIfVersion(id.value(), expectedVersion) == 0) {
            throw new TodoVersionConflictException(id, expectedVersion);
        }
    }

    private Optional<Todo> find(TodoId id) {
        return mapper.findById(id.value()).map(TodoRow::toTodo);
    }
}
