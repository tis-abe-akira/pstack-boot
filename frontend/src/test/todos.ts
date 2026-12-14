import { parseTodo } from '../api/client';
import type { Todo } from '../domain/todo';
import { parseTodoTitle, type TodoTitle } from '../domain/todoTitle';

export type TodoJson = {
  id: number;
  title: string;
  status: 'OPEN' | 'DONE';
  version: number;
  createdAt: string;
  updatedAt: string;
};

export function todoJson(overrides: Partial<TodoJson> & Pick<TodoJson, 'id'>): TodoJson {
  return {
    title: `TODO ${overrides.id}`,
    status: 'OPEN',
    version: 0,
    createdAt: '2026-12-01T09:00:00Z',
    updatedAt: '2026-12-01T09:00:00Z',
    ...overrides,
  };
}

export function todo(overrides: Partial<TodoJson> & Pick<TodoJson, 'id'>): Todo {
  const parsed = parseTodo(todoJson(overrides));
  if (parsed === null) throw new Error('invalid test todo');
  return parsed;
}

export function title(input: string): TodoTitle {
  const parsed = parseTodoTitle(input);
  if (parsed.kind === 'error') throw new Error(`invalid test title: ${parsed.error}`);
  return parsed.title;
}

export function jsonResponse(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
}

export function problem(status: number, code: string, detail: string): Response {
  return jsonResponse(
    status,
    { type: 'about:blank', title: 'Error', status, detail, code },
    'application/problem+json',
  );
}
