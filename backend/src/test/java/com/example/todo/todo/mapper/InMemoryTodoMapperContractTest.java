package com.example.todo.todo.mapper;

class InMemoryTodoMapperContractTest extends TodoMapperContract {

    private final InMemoryTodoMapper mapper = new InMemoryTodoMapper();

    @Override
    TodoMapper mapper() {
        return mapper;
    }
}
