export const TODO_TITLE_MAX_CODE_POINTS = 100;

export type TodoTitle = string & { readonly __brand: 'TodoTitle' };

export type TodoTitleError = 'EMPTY' | 'TOO_LONG' | 'CONTROL_CHAR';

export type TodoTitleResult =
  | { readonly kind: 'ok'; readonly title: TodoTitle }
  | { readonly kind: 'error'; readonly error: TodoTitleError };

const CONTROL_CHAR = /\p{Cc}/u;

// Java Character.isWhitespace: Unicode space separators except the no-break ones, plus a few ASCII controls.
const WS = '(?:[\\t\\n\\v\\f\\r\\u001C-\\u001F]|(?![\\u00A0\\u2007\\u202F])[\\p{Zs}\\p{Zl}\\p{Zp}])';
const SURROUNDING_WHITESPACE = new RegExp(`^${WS}+|${WS}+$`, 'gu');

/** Same result as the backend's String.strip(), so both sides accept and reject the same titles. */
export function stripTitle(input: string): string {
  return input.replace(SURROUNDING_WHITESPACE, '');
}

function checkTrimmed(trimmed: string): TodoTitleError | null {
  if (trimmed.length === 0) return 'EMPTY';
  if (CONTROL_CHAR.test(trimmed)) return 'CONTROL_CHAR';
  if ([...trimmed].length > TODO_TITLE_MAX_CODE_POINTS) return 'TOO_LONG';
  return null;
}

export function isTodoTitle(value: string): value is TodoTitle {
  return value === stripTitle(value) && checkTrimmed(value) === null;
}

export function parseTodoTitle(input: string): TodoTitleResult {
  const trimmed = stripTitle(input);
  if (isTodoTitle(trimmed)) return { kind: 'ok', title: trimmed };
  return { kind: 'error', error: checkTrimmed(trimmed) ?? 'EMPTY' };
}

export function todoTitleErrorMessage(error: TodoTitleError): string {
  switch (error) {
    case 'EMPTY':
      return 'タイトルを入力してください。';
    case 'TOO_LONG':
      return `タイトルは${TODO_TITLE_MAX_CODE_POINTS}文字以内で入力してください。`;
    case 'CONTROL_CHAR':
      return 'タイトルに制御文字は使えません。';
    default: {
      const _exhaustive: never = error;
      return _exhaustive;
    }
  }
}
