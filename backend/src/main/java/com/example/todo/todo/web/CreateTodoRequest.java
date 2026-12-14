package com.example.todo.todo.web;

import com.example.todo.todo.domain.TodoTitle;

public record CreateTodoRequest(String title) {

    TodoTitle parseTitle() {
        return TodoTitle.parse(title);
    }
}
