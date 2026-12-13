import type { FieldResult, FieldValue, Review, ReviewAction } from '../../api/types';

export interface Action {
  key: 'a' | 'r' | 'e' | 'u';
  /** 'edit' opens the editor; the others are saved at once. */
  run: ReviewAction;
  label: string;
}

/**
 * What a reviewer can do with a field right now. Buttons and keyboard shortcuts both come from here, so
 * they can never disagree. While a field is being edited there are no actions, only Save and Cancel.
 */
export function actionsFor(result: FieldResult, review?: Review): Action[] {
  if (review) {
    // decided already: the decision can be changed or withdrawn, not repeated
    return [
      { key: 'e', run: 'edit', label: review.action === 'edit' ? 'Edit again' : 'Edit instead' },
      { key: 'u', run: 'reset', label: 'Undo' },
    ];
  }
  if (result.status === 'conflict') {
    return [
      { key: 'e', run: 'edit', label: 'Choose value' },
      { key: 'a', run: 'accept', label: 'Keep as conflict' },
    ];
  }
  if (result.status === 'unknown') {
    return [
      { key: 'a', run: 'accept', label: 'Confirm not stated' },
      { key: 'e', run: 'edit', label: 'Add value' },
    ];
  }
  return [
    { key: 'a', run: 'accept', label: 'Accept' },
    { key: 'r', run: 'reject', label: 'Reject' },
    { key: 'e', run: 'edit', label: 'Edit' },
  ];
}

const canonical = (value: FieldValue | undefined) =>
  Array.isArray(value) ? JSON.stringify([...value].sort()) : JSON.stringify(value);

export const sameValue = (a: FieldValue | undefined, b: FieldValue | undefined) => canonical(a) === canonical(b);

/** An empty list means "none" for a free list; for anything else there is nothing to save. */
export function isBlank(value: FieldValue | undefined, emptyListAllowed: boolean): boolean {
  if (value === undefined) return true;
  if (Array.isArray(value)) return value.length === 0 && !emptyListAllowed;
  return String(value).trim() === '';
}
