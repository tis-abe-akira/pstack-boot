import type { Todo } from './todo';

export const TODO_FILTERS = ['all', 'open', 'done'] as const;
export type TodoFilter = (typeof TODO_FILTERS)[number];

export function parseTodoFilter(raw: unknown): TodoFilter {
  return TODO_FILTERS.find((filter) => filter === raw) ?? 'all';
}

export function matchesFilter(todo: Todo, filter: TodoFilter): boolean {
  switch (filter) {
    case 'all':
      return true;
    case 'open':
      return todo.status === 'OPEN';
    case 'done':
      return todo.status === 'DONE';
    default: {
      const _exhaustive: never = filter;
      return _exhaustive;
    }
  }
}
