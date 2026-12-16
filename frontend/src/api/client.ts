import { isTodoId, isTodoStatus, type Todo, type TodoId, type TodoStatus } from '../domain/todo';
import { isTodoTitle, type TodoTitle } from '../domain/todoTitle';

const BASE = '/api/todos';

export const PROBLEM_CODES = [
  'TODO_NOT_FOUND',
  'TODO_VERSION_CONFLICT',
  'TODO_ALREADY_DONE',
  'TODO_TITLE_INVALID',
  'REQUEST_INVALID',
] as const;
export type ProblemCode = (typeof PROBLEM_CODES)[number];

export type ApiError =
  | { readonly code: ProblemCode; readonly detail: string }
  | { readonly code: 'UNEXPECTED'; readonly status: number | null; readonly detail: string };

export type ApiResult<T> =
  | { readonly ok: true; readonly value: T }
  | { readonly ok: false; readonly error: ApiError };

export type TodoChange = { readonly title: TodoTitle } | { readonly status: TodoStatus };

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isProblemCode(value: unknown): value is ProblemCode {
  return PROBLEM_CODES.some((code) => code === value);
}

function parseInstant(value: unknown): Date | null {
  if (typeof value !== 'string') return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}

export function parseTodo(raw: unknown): Todo | null {
  if (!isRecord(raw)) return null;
  const { id, title, status, version } = raw;
  const createdAt = parseInstant(raw['createdAt']);
  const updatedAt = parseInstant(raw['updatedAt']);
  if (
    typeof id !== 'number' ||
    !isTodoId(id) ||
    typeof title !== 'string' ||
    !isTodoTitle(title) ||
    !isTodoStatus(status) ||
    typeof version !== 'number' ||
    !Number.isSafeInteger(version) ||
    version < 0 ||
    createdAt === null ||
    updatedAt === null
  ) {
    return null;
  }
  return { id, title, status, version, createdAt, updatedAt };
}

export function parseApiError(status: number, body: unknown): ApiError {
  if (isRecord(body) && isProblemCode(body['code']) && typeof body['detail'] === 'string') {
    return { code: body['code'], detail: body['detail'] };
  }
  const detail = isRecord(body) && typeof body['detail'] === 'string' ? body['detail'] : `HTTP ${status}`;
  return { code: 'UNEXPECTED', status, detail };
}

async function readBody(response: Response): Promise<unknown> {
  const text = await response.text();
  if (text.length === 0) return null;
  try {
    const parsed: unknown = JSON.parse(text);
    return parsed;
  } catch {
    return null;
  }
}

const MALFORMED = 'サーバーの応答形式が想定と異なります。';

type HttpMethod = 'GET' | 'POST' | 'PATCH' | 'DELETE';

async function request<T>(
  url: string,
  { method, json }: { method: HttpMethod; json?: object },
  parse: (body: unknown) => T | null,
): Promise<ApiResult<T>> {
  const accept = { Accept: 'application/json, application/problem+json' };
  let response: Response;
  try {
    response = await fetch(
      url,
      json === undefined
        ? { method, headers: accept }
        : { method, headers: { ...accept, 'Content-Type': 'application/json' }, body: JSON.stringify(json) },
    );
  } catch {
    return { ok: false, error: { code: 'UNEXPECTED', status: null, detail: 'サーバーに接続できません。' } };
  }
  const body = await readBody(response);
  if (!response.ok) return { ok: false, error: parseApiError(response.status, body) };
  const value = parse(body);
  if (value === null) {
    return { ok: false, error: { code: 'UNEXPECTED', status: response.status, detail: MALFORMED } };
  }
  return { ok: true, value };
}

function parseTodoList(body: unknown): Todo[] | null {
  if (!Array.isArray(body)) return null;
  const todos: Todo[] = [];
  for (const item of body) {
    const todo = parseTodo(item);
    if (todo === null) return null;
    todos.push(todo);
  }
  return todos;
}

export function listTodos(): Promise<ApiResult<Todo[]>> {
  return request(BASE, { method: 'GET' }, parseTodoList);
}

export function createTodo({ title }: { title: TodoTitle }): Promise<ApiResult<Todo>> {
  return request(
    BASE,
    { method: 'POST', json: { title } },
    parseTodo,
  );
}

export function updateTodo({
  id,
  version,
  change,
}: {
  id: TodoId;
  version: number;
  change: TodoChange;
}): Promise<ApiResult<Todo>> {
  return request(
    `${BASE}/${id}`,
    { method: 'PATCH', json: { version, ...change } },
    parseTodo,
  );
}

export function deleteTodo({ id, version }: { id: TodoId; version: number }): Promise<ApiResult<true>> {
  return request(`${BASE}/${id}?version=${version}`, { method: 'DELETE' }, () => true);
}
