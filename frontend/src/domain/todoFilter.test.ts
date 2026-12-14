import fc from 'fast-check';
import { describe, expect, it } from 'vitest';
import { todo } from '../test/todos';
import { TODO_FILTERS, matchesFilter, parseTodoFilter } from './todoFilter';

describe('parseTodoFilter', () => {
  it('keeps every valid filter', () => {
    fc.assert(
      fc.property(fc.constantFrom(...TODO_FILTERS), (filter) => {
        expect(parseTodoFilter(filter)).toBe(filter);
      }),
    );
  });

  it('falls back to "all" for anything else', () => {
    const notAFilter = fc.anything().filter((value) => !TODO_FILTERS.some((filter) => filter === value));
    fc.assert(
      fc.property(notAFilter, (value) => {
        expect(parseTodoFilter(value)).toBe('all');
      }),
    );
    expect(parseTodoFilter(undefined)).toBe('all');
    expect(parseTodoFilter('OPEN')).toBe('all');
  });

  it('is idempotent', () => {
    fc.assert(
      fc.property(fc.anything(), (value) => {
        expect(parseTodoFilter(parseTodoFilter(value))).toBe(parseTodoFilter(value));
      }),
    );
  });
});

describe('matchesFilter', () => {
  it('"all" keeps everything and "open"/"done" partition by status', () => {
    fc.assert(
      fc.property(fc.constantFrom('OPEN' as const, 'DONE' as const), (status) => {
        const item = todo({ id: 1, status });
        expect(matchesFilter(item, 'all')).toBe(true);
        expect(matchesFilter(item, 'open')).toBe(status === 'OPEN');
        expect(matchesFilter(item, 'done')).toBe(status === 'DONE');
      }),
    );
  });
});
