import { RouterProvider, createMemoryHistory } from '@tanstack/react-router';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { createAppRouter } from '../router';
import { jsonResponse, problem, todoJson, type TodoJson } from '../test/todos';

type Handler = (method: string, url: string, body: unknown) => Response;

function stubServer(handler: Handler) {
  const calls: { method: string; url: string; body: unknown }[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn<typeof fetch>(async (input, init) => {
      const method = init?.method ?? 'GET';
      const url = String(input);
      const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
      calls.push({ method, url, body });
      return handler(method, url, body);
    }),
  );
  return calls;
}

function renderAt(path: string) {
  const router = createAppRouter(createMemoryHistory({ initialEntries: [path] }));
  render(<RouterProvider router={router} />);
}

describe('todo list page', () => {
  async function itemOf(text: string): Promise<HTMLElement> {
    const item = (await screen.findByText(text)).closest('li');
    if (item === null) throw new Error(`no list item for ${text}`);
    return item;
  }
  const returnBook = todoJson({ id: 2, title: '本を返す', status: 'DONE' });
  const todos: TodoJson[] = [todoJson({ id: 1, title: '牛乳を買う', version: 2 }), returnBook];

  it('renders the todos and narrows them with ?filter=', async () => {
    stubServer(() => jsonResponse(200, todos));
    renderAt('/');
    expect(await screen.findByText('牛乳を買う')).toBeInTheDocument();
    expect(screen.getByText('本を返す')).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: '「本を返す」を未完了に戻す' })).toBeChecked();

    await userEvent.click(screen.getByRole('link', { name: '完了' }));
    expect(await screen.findByRole('link', { name: '完了', current: 'page' })).toBeInTheDocument();
    expect(screen.queryByText('牛乳を買う')).not.toBeInTheDocument();
    expect(screen.getByText('本を返す')).toBeInTheDocument();
  });

  it('treats an unknown ?filter= as all', async () => {
    stubServer(() => jsonResponse(200, todos));
    renderAt('/?filter=bogus');
    expect(await screen.findByText('牛乳を買う')).toBeInTheDocument();
    expect(screen.getByText('本を返す')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'すべて', current: 'page' })).toBeInTheDocument();
  });

  it('on 409 shows the conflict message and reloads the list', async () => {
    let current = todos;
    const calls = stubServer((method) => {
      if (method === 'PATCH') {
        current = [todoJson({ id: 1, title: '牛乳とパンを買う', version: 3 }), returnBook];
        return problem(409, 'TODO_VERSION_CONFLICT', 'version mismatch');
      }
      return jsonResponse(200, current);
    });
    renderAt('/');

    await userEvent.click(await screen.findByRole('checkbox', { name: '「牛乳を買う」を完了にする' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('他の人がこのTODOを先に変更しました');
    expect(await screen.findByText('牛乳とパンを買う')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'PATCH')).toEqual({
      method: 'PATCH',
      url: '/api/todos/1',
      body: { version: 2, status: 'DONE' },
    });
    expect(calls.filter((call) => call.method === 'GET')).toHaveLength(2);
  });

  it('disables 編集 on a done todo', async () => {
    stubServer(() => jsonResponse(200, todos));
    renderAt('/');

    expect(within(await itemOf('牛乳を買う')).getByRole('button', { name: '編集' })).toBeEnabled();
    expect(within(await itemOf('本を返す')).getByRole('button', { name: '編集' })).toBeDisabled();
  });

  it('on 409 TODO_ALREADY_DONE shows the lock message, closes the form and reloads', async () => {
    let current = todos;
    const calls = stubServer((method) => {
      if (method === 'PATCH') {
        current = [todoJson({ id: 1, title: '牛乳を買う', status: 'DONE', version: 3 }), returnBook];
        return problem(409, 'TODO_ALREADY_DONE', 'done');
      }
      return jsonResponse(200, current);
    });
    renderAt('/');

    await userEvent.click(within(await itemOf('牛乳を買う')).getByRole('button', { name: '編集' }));
    const input = screen.getByRole('textbox', { name: 'タイトルを編集' });
    await userEvent.clear(input);
    await userEvent.type(input, '牛乳と卵を買う');
    await userEvent.click(screen.getByRole('button', { name: '保存' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('完了したTODOのタイトルは変えられません');
    expect(screen.queryByRole('textbox', { name: 'タイトルを編集' })).not.toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: '「牛乳を買う」を未完了に戻す' })).toBeChecked();
    expect(calls.find((call) => call.method === 'PATCH')?.body).toEqual({ version: 2, title: '牛乳と卵を買う' });
    expect(calls.filter((call) => call.method === 'GET')).toHaveLength(2);
  });

  it('shows the problem detail on 400 without reloading', async () => {
    const calls = stubServer((method) =>
      method === 'POST' ? problem(400, 'TODO_TITLE_INVALID', 'このタイトルは使えません') : jsonResponse(200, todos),
    );
    renderAt('/');
    await userEvent.type(await screen.findByRole('textbox', { name: '新しいTODOのタイトル' }), '  新しい用事 ');
    await userEvent.click(screen.getByRole('button', { name: '追加' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('このタイトルは使えません');
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({ title: '新しい用事' });
    expect(calls.filter((call) => call.method === 'GET')).toHaveLength(1);
    expect(within(screen.getByRole('list')).getAllByRole('listitem')).toHaveLength(2);
  });
});
