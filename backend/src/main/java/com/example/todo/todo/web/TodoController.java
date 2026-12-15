package com.example.todo.todo.web;

import com.example.todo.core.error.RequestInvalidException;
import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import com.example.todo.todo.service.TodoService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Turns requests into domain values in the order TODO-R13 gives: shape, then title, then the service. */
@RestController
@RequestMapping("/api/todos")
public class TodoController {

    private final TodoService service;

    public TodoController(TodoService service) {
        this.service = service;
    }

    @GetMapping
    public List<TodoResponse> list() {
        return service.list().stream().map(TodoResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TodoResponse create(@RequestBody CreateTodoRequest request) {
        if (request == null || request.title() == null) {
            throw new RequestInvalidException("title");
        }
        return TodoResponse.from(service.create(TodoTitle.of(request.title())));
    }

    @PatchMapping("/{id}")
    public TodoResponse update(@PathVariable long id, @RequestBody UpdateTodoRequest request) {
        TodoId todoId = new TodoId(id);
        long version = requireVersion(request.version());
        TodoChange change = toChange(request);
        return TodoResponse.from(service.update(todoId, version, change));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @RequestParam long version) {
        TodoId todoId = new TodoId(id);
        service.delete(todoId, requireVersion(version));
    }

    private static long requireVersion(Long version) {
        if (version == null || version < 0) {
            throw new RequestInvalidException("version");
        }
        return version;
    }

    private static TodoChange toChange(UpdateTodoRequest request) {
        boolean hasTitle = request.title() != null;
        boolean hasStatus = request.status() != null;
        if (hasTitle == hasStatus) {
            throw new RequestInvalidException(hasTitle ? "title, status" : "title or status");
        }
        if (hasTitle) {
            return new TodoChange.Retitle(TodoTitle.of(request.title()));
        }
        return new TodoChange.SetStatus(toStatus(request.status()));
    }

    private static TodoStatus toStatus(String value) {
        for (TodoStatus status : TodoStatus.values()) {
            if (status.name().equals(value)) {
                return status;
            }
        }
        throw new RequestInvalidException("status");
    }
}
