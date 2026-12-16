import { Link, createFileRoute, useRouter, type ErrorComponentProps } from '@tanstack/react-router';
import { useState, type FormEvent } from 'react';
import {
  createTodo,
  deleteTodo,
  listTodos,
  updateTodo,
  type ApiError,
  type ApiResult,
} from '../api/client';
import type { Todo } from '../domain/todo';
import { TODO_FILTERS, matchesFilter, parseTodoFilter, type TodoFilter } from '../domain/todoFilter';
import { parseTodoTitle, todoTitleErrorMessage, type TodoTitle } from '../domain/todoTitle';

export const Route = createFileRoute('/')({
  validateSearch: (search: Record<string, unknown>): { filter: TodoFilter } => ({
    filter: parseTodoFilter(search['filter']),
  }),
  loader: async () => {
    const result = await listTodos();
    if (!result.ok) throw new Error(result.error.detail);
    return result.value;
  },
  component: TodoPage,
  pendingComponent: () => <p className="muted">読み込み中…</p>,
  errorComponent: TodoLoadError,
});

const FILTER_LABELS: Record<TodoFilter, string> = { all: 'すべて', open: '未完了', done: '完了' };

type RunWrite = (write: () => Promise<ApiResult<unknown>>) => Promise<boolean>;

function describeFailure(error: ApiError): { text: string; reload: boolean } {
  switch (error.code) {
    case 'TODO_VERSION_CONFLICT':
      return {
        text: '他の人がこのTODOを先に変更しました。最新の一覧を読み込み直したので、内容を確認してもう一度操作してください。',
        reload: true,
      };
    case 'TODO_ALREADY_DONE':
      return {
        text: '完了したTODOのタイトルは変えられません。先に未完了に戻してください。',
        reload: true,
      };
    case 'TODO_NOT_FOUND':
      return { text: 'このTODOはすでに削除されています。一覧を読み込み直しました。', reload: true };
    case 'TODO_TITLE_INVALID':
    case 'REQUEST_INVALID':
    case 'UNEXPECTED':
      return { text: error.detail, reload: false };
    default: {
      const _exhaustive: never = error;
      return _exhaustive;
    }
  }
}

function TodoPage() {
  const todos = Route.useLoaderData();
  const { filter } = Route.useSearch();
  const router = useRouter();
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const runWrite: RunWrite = async (write) => {
    setBusy(true);
    setMessage(null);
    const result = await write();
    if (result.ok) {
      await router.invalidate();
    } else {
      const failure = describeFailure(result.error);
      setMessage(failure.text);
      if (failure.reload) await router.invalidate();
    }
    setBusy(false);
    return result.ok;
  };

  const visible = todos.filter((todo) => matchesFilter(todo, filter));

  return (
    <>
      <TitleForm
        label="新しいTODOのタイトル"
        placeholder="やることを入力"
        initial=""
        submitLabel="追加"
        busy={busy}
        onSubmit={(title) => runWrite(() => createTodo({ title }))}
      />
      {message !== null && (
        <p role="alert" className="alert">
          {message}
        </p>
      )}
      <nav className="filters" aria-label="表示の絞り込み">
        {TODO_FILTERS.map((option) => (
          <Link
            key={option}
            to="/"
            search={{ filter: option }}
            className={option === filter ? 'filter active' : 'filter'}
            aria-current={option === filter ? 'page' : undefined}
          >
            {FILTER_LABELS[option]}
          </Link>
        ))}
      </nav>
      {visible.length === 0 ? (
        <p className="muted">表示するTODOはありません。</p>
      ) : (
        <ul className="todos">
          {visible.map((todo) => (
            // The status is part of the key so an open edit form is dropped when the todo becomes done (TODO-R15).
            <TodoItem key={`${todo.id}-${todo.status}`} todo={todo} busy={busy} runWrite={runWrite} />
          ))}
        </ul>
      )}
    </>
  );
}

function TodoItem({ todo, busy, runWrite }: { todo: Todo; busy: boolean; runWrite: RunWrite }) {
  const [editing, setEditing] = useState(false);
  const done = todo.status === 'DONE';

  if (editing) {
    return (
      <li className="todo">
        <TitleForm
          label="タイトルを編集"
          initial={todo.title}
          submitLabel="保存"
          busy={busy}
          onCancel={() => setEditing(false)}
          onSubmit={async (title) => {
            const ok =
              title === todo.title ||
              (await runWrite(() => updateTodo({ id: todo.id, version: todo.version, change: { title } })));
            if (ok) setEditing(false);
            return ok;
          }}
        />
      </li>
    );
  }

  return (
    <li className={done ? 'todo done' : 'todo'}>
      <input
        type="checkbox"
        checked={done}
        disabled={busy}
        aria-label={`「${todo.title}」を${done ? '未完了に戻す' : '完了にする'}`}
        onChange={() =>
          void runWrite(() =>
            updateTodo({ id: todo.id, version: todo.version, change: { status: done ? 'OPEN' : 'DONE' } }),
          )
        }
      />
      <span className="title">{todo.title}</span>
      <button
        type="button"
        disabled={busy || done}
        title={done ? '完了したTODOのタイトルは変えられません' : undefined}
        onClick={() => setEditing(true)}
      >
        編集
      </button>
      <button
        type="button"
        className="danger"
        disabled={busy}
        onClick={() => void runWrite(() => deleteTodo({ id: todo.id, version: todo.version }))}
      >
        削除
      </button>
    </li>
  );
}

function TitleForm({
  label,
  placeholder,
  initial,
  submitLabel,
  busy,
  onSubmit,
  onCancel,
}: {
  label: string;
  placeholder?: string;
  initial: string;
  submitLabel: string;
  busy: boolean;
  onSubmit: (title: TodoTitle) => Promise<boolean>;
  onCancel?: () => void;
}) {
  const [draft, setDraft] = useState(initial);
  const parsed = parseTodoTitle(draft);
  const showError = parsed.kind === 'error' && draft.length > 0;

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (parsed.kind === 'error') return;
    if (await onSubmit(parsed.title)) setDraft(initial);
  }

  return (
    <form className="title-form" onSubmit={(event) => void handleSubmit(event)}>
      <div className="row">
        <input
          aria-label={label}
          placeholder={placeholder}
          value={draft}
          autoFocus={onCancel !== undefined}
          aria-invalid={showError}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Escape') onCancel?.();
          }}
        />
        <button type="submit" disabled={busy || parsed.kind === 'error'}>
          {submitLabel}
        </button>
        {onCancel !== undefined && (
          <button type="button" onClick={onCancel}>
            キャンセル
          </button>
        )}
      </div>
      {showError && <p className="field-error">{todoTitleErrorMessage(parsed.error)}</p>}
    </form>
  );
}

function TodoLoadError({ error }: ErrorComponentProps) {
  const router = useRouter();
  return (
    <div role="alert" className="alert">
      <p>TODO一覧を読み込めませんでした。{error instanceof Error ? error.message : ''}</p>
      <button type="button" onClick={() => void router.invalidate()}>
        再読み込み
      </button>
    </div>
  );
}
