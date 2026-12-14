package com.example.todo.todo.web;

import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.service.TodoService;
import jakarta.validation.Valid;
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

/** The HTTP API of the design contract. Errors are thrown and rendered by core.error.GlobalExceptionHandler. */
@RestController
@RequestMapping("/api/todos")
public class TodoController {

    private final TodoService service;

    public TodoController(TodoService service) {
        this.service = service;
    }

    @GetMapping
    public List<TodoResponse> list() {
        return service.list().stream().map(TodoResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TodoResponse create(@RequestBody CreateTodoRequest request) {
        return TodoResponse.of(service.create(request.parseTitle()));
    }

    @PatchMapping("/{id}")
    public TodoResponse update(@PathVariable long id, @Valid @RequestBody UpdateTodoRequest request) {
        return TodoResponse.of(service.update(new TodoId(id), request.version(), request.parseChange()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @RequestParam long version) {
        service.delete(new TodoId(id), version);
    }
}
