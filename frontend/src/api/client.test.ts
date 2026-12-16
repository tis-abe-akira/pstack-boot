import { describe, expect, it, vi } from 'vitest';
import { title, todo, todoJson, jsonResponse, problem } from '../test/todos';
import { createTodo, deleteTodo, listTodos, updateTodo } from './client';

function stubFetch(response: Response | Error) {
  const fetchMock = vi.fn<typeof fetch>(async () => {
    if (response instanceof Error) throw response;
    return response;
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function sentRequest(fetchMock: ReturnType<typeof stubFetch>) {
  const [url, init] = fetchMock.mock.calls[0] ?? [];
  const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
  return { url, method: init?.method, body };
}

const one = todo({ id: 1 });

describe('listTodos', () => {
  it('200: parses the list into domain todos', async () => {
    const fetchMock = stubFetch(
      jsonResponse(200, [todoJson({ id: 1 }), todoJson({ id: 2, status: 'DONE', version: 4 })]),
    );
    const result = await listTodos();
    expect(sentRequest(fetchMock)).toEqual({ url: '/api/todos', method: 'GET', body: undefined });
    expect(result).toEqual({ ok: true, value: [one, todo({ id: 2, status: 'DONE', version: 4 })] });
    if (result.ok) expect(result.value[0]?.createdAt).toEqual(new Date('2026-12-01T09:00:00Z'));
  });

  it('200 with a payload outside the contract is UNEXPECTED', async () => {
    for (const bad of [
      [{ ...todoJson({ id: 1 }), status: 'DOING' }],
      [{ ...todoJson({ id: 1 }), id: 0 }],
      [{ ...todoJson({ id: 1 }), version: -1 }],
      [{ ...todoJson({ id: 1 }), createdAt: 'yesterday' }],
      { todos: [] },
    ]) {
      stubFetch(jsonResponse(200, bad));
      expect(await listTodos()).toMatchObject({ ok: false, error: { code: 'UNEXPECTED', status: 200 } });
    }
  });

  it('a network failure is UNEXPECTED with no status', async () => {
    stubFetch(new TypeError('Failed to fetch'));
    expect(await listTodos()).toMatchObject({ ok: false, error: { code: 'UNEXPECTED', status: null } });
  });

  it('a non-problem error body is UNEXPECTED with its status', async () => {
    stubFetch(new Response('<html>Bad Gateway</html>', { status: 502 }));
    expect(await listTodos()).toEqual({
      ok: false,
      error: { code: 'UNEXPECTED', status: 502, detail: 'HTTP 502' },
    });
  });
});

describe('createTodo', () => {
  it('201: posts the title and parses the created todo', async () => {
    const fetchMock = stubFetch(jsonResponse(201, todoJson({ id: 7, title: '牛乳を買う' })));
    const result = await createTodo({ title: title('牛乳を買う') });
    expect(sentRequest(fetchMock)).toEqual({ url: '/api/todos', method: 'POST', body: { title: '牛乳を買う' } });
    expect(result).toEqual({ ok: true, value: todo({ id: 7, title: '牛乳を買う' }) });
  });

  it('400: parses the problem into TODO_TITLE_INVALID with its detail', async () => {
    stubFetch(problem(400, 'TODO_TITLE_INVALID', 'タイトルが長すぎます'));
    expect(await createTodo({ title: title('x') })).toEqual({
      ok: false,
      error: { code: 'TODO_TITLE_INVALID', detail: 'タイトルが長すぎます' },
    });
  });
});

describe('updateTodo', () => {
  it('200: sends the version it last read with the change', async () => {
    const fetchMock = stubFetch(jsonResponse(200, todoJson({ id: 1, status: 'DONE', version: 4 })));
    const result = await updateTodo({ id: one.id, version: 3, change: { status: 'DONE' } });
    expect(sentRequest(fetchMock)).toEqual({
      url: '/api/todos/1',
      method: 'PATCH',
      body: { version: 3, status: 'DONE' },
    });
    expect(result).toEqual({ ok: true, value: todo({ id: 1, status: 'DONE', version: 4 }) });
  });

  it('400: REQUEST_INVALID', async () => {
    stubFetch(problem(400, 'REQUEST_INVALID', 'version は必須です'));
    expect(await updateTodo({ id: one.id, version: 0, change: { title: title('a') } })).toEqual({
      ok: false,
      error: { code: 'REQUEST_INVALID', detail: 'version は必須です' },
    });
  });

  it('404: TODO_NOT_FOUND', async () => {
    stubFetch(problem(404, 'TODO_NOT_FOUND', 'not found'));
    expect(await updateTodo({ id: one.id, version: 0, change: { status: 'DONE' } })).toMatchObject({
      ok: false,
      error: { code: 'TODO_NOT_FOUND' },
    });
  });

  it('409: TODO_VERSION_CONFLICT', async () => {
    stubFetch(problem(409, 'TODO_VERSION_CONFLICT', 'version mismatch'));
    expect(await updateTodo({ id: one.id, version: 0, change: { status: 'DONE' } })).toEqual({
      ok: false,
      error: { code: 'TODO_VERSION_CONFLICT', detail: 'version mismatch' },
    });
  });

  it('409: TODO_ALREADY_DONE', async () => {
    stubFetch(problem(409, 'TODO_ALREADY_DONE', 'done'));
    expect(await updateTodo({ id: one.id, version: 1, change: { title: title('new') } })).toEqual({
      ok: false,
      error: { code: 'TODO_ALREADY_DONE', detail: 'done' },
    });
  });

  it('a problem with an unknown code is UNEXPECTED and keeps the detail', async () => {
    stubFetch(problem(409, 'SOMETHING_NEW', 'new rule'));
    expect(await updateTodo({ id: one.id, version: 0, change: { status: 'DONE' } })).toEqual({
      ok: false,
      error: { code: 'UNEXPECTED', status: 409, detail: 'new rule' },
    });
  });
});

describe('deleteTodo', () => {
  it('204: sends the version as a query parameter', async () => {
    const fetchMock = stubFetch(new Response(null, { status: 204 }));
    const result = await deleteTodo({ id: one.id, version: 5 });
    expect(sentRequest(fetchMock)).toEqual({ url: '/api/todos/1?version=5', method: 'DELETE', body: undefined });
    expect(result).toEqual({ ok: true, value: true });
  });

  it('409: TODO_VERSION_CONFLICT', async () => {
    stubFetch(problem(409, 'TODO_VERSION_CONFLICT', 'version mismatch'));
    expect(await deleteTodo({ id: one.id, version: 5 })).toMatchObject({
      ok: false,
      error: { code: 'TODO_VERSION_CONFLICT' },
    });
  });

  it('404: TODO_NOT_FOUND', async () => {
    stubFetch(problem(404, 'TODO_NOT_FOUND', 'gone'));
    expect(await deleteTodo({ id: one.id, version: 5 })).toMatchObject({
      ok: false,
      error: { code: 'TODO_NOT_FOUND' },
    });
  });
});
