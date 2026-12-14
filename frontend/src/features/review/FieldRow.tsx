import { useEffect, useState } from 'react';
import type { CatalogField, FieldResult, FieldValue, Review, ReviewAction } from '../../api/types';
import { describe, FieldControl, toSubmit } from '../../fields/FieldControl';
import { actionsFor, isBlank, sameValue } from './actions';
import { matchesDocument } from './highlight';
import { BADGE, statusKindOf } from './risk';

export function Badge({ kind, count }: { kind: keyof typeof BADGE; count?: number }) {
  return (
    <span className={`badge ${kind}`}>
      <i aria-hidden="true">{BADGE[kind].glyph}</i>
      {count === undefined ? BADGE[kind].word : `${count} ${BADGE[kind].word.toLowerCase()}`}
    </span>
  );
}

const DECISION = { accept: '✓ Accepted', reject: '✕ Rejected', edit: '✎ Edited' } as const;

/** What the reviewer's screen should show: their value, nothing when rejected, else the model's. */
function shownValue(result: FieldResult, review?: Review): FieldValue | undefined {
  if (review?.action === 'edit') return review.value;
  return review?.action === 'reject' ? undefined : result.value;
}

export function FieldRow({ field, result, review, text, selected, quoteIndex, editing, onSelect, onEditing, onDirty, onReview }:
  { field: CatalogField; result: FieldResult; review?: Review; text: string; selected: boolean; quoteIndex: number;
    editing: boolean; onSelect: (quoteIndex: number) => void; onEditing: (editing: boolean) => void;
    onDirty: (dirty: boolean) => void; onReview: (action: ReviewAction, value?: FieldValue) => Promise<boolean> }) {
  const kind = statusKindOf(result);
  const quotes = result.provenance ?? [];
  const broken = quotes.some((quote) => !matchesDocument(text, quote));

  return (
    <div className={`field-row ${kind}${selected ? ' selected' : ''}${review ? ` reviewed ${review.action}` : ''}`}
      tabIndex={0} data-field={field.id} aria-current={selected} onClick={() => { if (!editing) onSelect(0); }}
      onKeyDown={(event) => { if (event.key === 'Enter' && event.target === event.currentTarget) onSelect(0); }}>
      <div className="field-row-head">
        <span className="label">{field.label}</span>
        <span className="badges">
          {review && <span className={`decision ${review.action}`}>{DECISION[review.action]}</span>}
          <Badge kind={kind} />
        </span>
      </div>
      {editing ? (
        <Editor field={field} result={result} initial={shownValue(result, review)} onDirty={onDirty}
          onCancel={() => onEditing(false)}
          onSave={async (value) => {
            // saving the model's own value is agreeing with it, not editing it
            const agrees = result.status === 'extracted' && sameValue(value, result.value);
            if (await onReview(agrees ? 'accept' : 'edit', agrees ? undefined : value)) onEditing(false);
          }} />
      ) : (
        <FieldControl field={field} result={result} value={shownValue(result, review)} />
      )}
      {(review?.action === 'edit' || review?.action === 'reject') && result.status === 'extracted' && (
        <div className="note">Model: <s>{describe(field, result.value)}</s></div>
      )}
      {result.note && <div className="note">{result.note}</div>}
      {broken && <div className="warning">A quote does not match the document.</div>}
      {result.status === 'conflict' && quotes.map((quote, i) => (
        <button key={quote.start} type="button"
          className={selected && quoteIndex === i ? 'candidate selected' : 'candidate'}
          onClick={(event) => { event.stopPropagation(); if (!editing) onSelect(i); }}>
          <b>{'ABCD'[i]}</b> “{quote.quote}”
        </button>
      ))}
      {result.status !== 'conflict' && selected && quotes.map((quote) => (
        <div key={quote.start} className="quote">“{quote.quote}”</div>
      ))}
      {selected && !editing && (
        <div className="actions" onClick={(event) => event.stopPropagation()}>
          {actionsFor(result, review).map((action) => (
            <button key={action.key} type="button" className={action.run}
              onClick={() => { if (action.run === 'edit') onEditing(true); else void onReview(action.run); }}>
              <kbd>{action.key}</kbd> {action.label}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

function Editor({ field, result, initial, onSave, onCancel, onDirty }:
  { field: CatalogField; result: FieldResult; initial?: FieldValue;
    onSave: (value?: FieldValue) => Promise<void>; onCancel: () => void; onDirty: (dirty: boolean) => void }) {
  const [draft, setDraft] = useState(initial);
  const [saving, setSaving] = useState(false);
  const value = toSubmit(field.type, draft);
  const before = initial === undefined ? undefined : toSubmit(field.type, initial);
  const blank = draft === undefined || isBlank(value, field.type === 'string_list');
  const changed = draft !== initial && !sameValue(value, before);

  useEffect(() => {
    onDirty(changed);
    return () => onDirty(false);
  }, [changed]);

  const submit = async () => {
    if (blank || saving) return;
    if (!changed) return onCancel();
    setSaving(true);
    await onSave(value);
    setSaving(false);
  };

  return (
    <form onSubmit={(event) => { event.preventDefault(); void submit(); }}
      onKeyDown={(event) => { if (event.key === 'Escape') onCancel(); }}>
      <FieldControl field={field} result={result} value={draft} onChange={setDraft} />
      <div className="actions">
        <button type="submit" className="primary" disabled={blank || !changed || saving}>
          {saving ? 'Saving…' : 'Save'}
        </button>
        <button type="button" onClick={onCancel}>Cancel</button>
        <span className="muted">{changed ? (blank ? 'Enter a value' : 'Unsaved change') : 'No change yet'}</span>
      </div>
    </form>
  );
}
