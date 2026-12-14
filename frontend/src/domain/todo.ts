import type { TodoTitle } from './todoTitle';

export type TodoId = number & { readonly __brand: 'TodoId' };

export function isTodoId(value: number): value is TodoId {
  return Number.isSafeInteger(value) && value > 0;
}

export const TODO_STATUSES = ['OPEN', 'DONE'] as const;
export type TodoStatus = (typeof TODO_STATUSES)[number];

export function isTodoStatus(value: unknown): value is TodoStatus {
  return TODO_STATUSES.some((status) => status === value);
}

export type Todo = {
  readonly id: TodoId;
  readonly title: TodoTitle;
  readonly status: TodoStatus;
  readonly version: number;
  readonly createdAt: Date;
  readonly updatedAt: Date;
};
