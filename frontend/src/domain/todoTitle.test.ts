import fc from 'fast-check';
import { describe, expect, it } from 'vitest';
import { TODO_TITLE_MAX_CODE_POINTS, parseTodoTitle, stripTitle } from './todoTitle';

const isControl = (c: string) => /\p{Cc}/u.test(c);
const isSpace = (c: string) => /\s/u.test(c);

const titleChar = fc
  .string({ unit: 'binary', minLength: 1, maxLength: 1 })
  .filter((c) => !isControl(c) && !isSpace(c));
const controlChar = fc
  .oneof(fc.integer({ min: 0x00, max: 0x1f }), fc.integer({ min: 0x7f, max: 0x9f }))
  .map((cp) => String.fromCodePoint(cp));
const whitespace = fc.constantFrom(' ', '\t', '\n', '\r', '　', ' ');
const padding = fc.array(whitespace, { maxLength: 5 }).map((cs) => cs.join(''));
const titleOf = (min: number, max: number) =>
  fc.array(titleChar, { minLength: min, maxLength: max }).map((cs) => cs.join(''));

describe('stripTitle', () => {
  it('strips what Java String.strip() strips and keeps the no-break spaces', () => {
    expect(stripTitle('\u3000\u2003\t\u001f買い物\u2028\n')).toBe('買い物');
    expect(stripTitle('\u00a0買い物\u202f')).toBe('\u00a0買い物\u202f');
    expect(stripTitle('\u2007\ufeff')).toBe('\u2007\ufeff');
  });
});

describe('parseTodoTitle', () => {
  it('depends only on the trimmed input, and an accepted title is the trimmed input', () => {
    fc.assert(
      fc.property(fc.string({ unit: 'binary' }), (input) => {
        const result = parseTodoTitle(input);
        expect(parseTodoTitle(stripTitle(input))).toEqual(result);
        if (result.kind === 'ok') expect(result.title).toBe(stripTitle(input));
      }),
    );
  });

  it('is idempotent on accepted titles', () => {
    fc.assert(
      fc.property(fc.string({ unit: 'binary' }), (input) => {
        const result = parseTodoTitle(input);
        if (result.kind === 'ok') expect(parseTodoTitle(result.title)).toEqual(result);
      }),
    );
  });

  it('accepts 1..100 code points without control characters, ignoring surrounding whitespace', () => {
    fc.assert(
      fc.property(padding, titleOf(1, TODO_TITLE_MAX_CODE_POINTS), padding, (before, title, after) => {
        expect(parseTodoTitle(before + title + after)).toEqual({ kind: 'ok', title });
      }),
    );
  });

  it('rejects more than 100 code points as TOO_LONG', () => {
    fc.assert(
      fc.property(titleOf(TODO_TITLE_MAX_CODE_POINTS + 1, 300), (title) => {
        expect(parseTodoTitle(title)).toEqual({ kind: 'error', error: 'TOO_LONG' });
      }),
    );
  });

  it('counts code points, not UTF-16 units', () => {
    expect(parseTodoTitle('😀'.repeat(100))).toEqual({ kind: 'ok', title: '😀'.repeat(100) });
    expect(parseTodoTitle('😀'.repeat(101))).toEqual({ kind: 'error', error: 'TOO_LONG' });
  });

  it('rejects any control character inside the title', () => {
    fc.assert(
      fc.property(titleOf(1, 40), controlChar, titleOf(1, 40), (head, control, tail) => {
        expect(parseTodoTitle(head + control + tail)).toEqual({ kind: 'error', error: 'CONTROL_CHAR' });
      }),
    );
  });

  it('rejects blank input as EMPTY', () => {
    fc.assert(
      fc.property(padding, (blank) => {
        expect(parseTodoTitle(blank)).toEqual({ kind: 'error', error: 'EMPTY' });
      }),
    );
  });
});
