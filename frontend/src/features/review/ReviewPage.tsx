import { useEffect, useRef, useState } from 'react';
import { api } from '../../api/client';
import { actionsFor } from './actions';
import type { Catalog, CaseResult, DocumentDetail, FieldValue, ReviewAction } from '../../api/types';
import { flagLabel, Message } from '../../components/states';
import { Badge, FieldRow } from './FieldRow';
import type { Span } from './highlight';
import { byRisk, statusKindOf, needsCheck, fieldResultOf, countByStatus } from './risk';
import type { CaseReviews } from './risk';
import type { Selection } from './SourcePane';
import { SourcePane } from './SourcePane';

/** Catalog fields in the order they appear on screen: by section, then as listed. */
const ordered = (catalog: Catalog) =>
  catalog.sections.flatMap((section) => catalog.fields.filter((field) => field.section === section.id));

function spansOf(item: CaseResult | undefined, catalog: Catalog): Span[] {
  if (!item) return [];
  return ordered(catalog).flatMap((field) =>
    (fieldResultOf(item, field.id).provenance ?? []).map((quote, quoteIndex) => ({ ...quote, fieldId: field.id, quoteIndex })));
}

/** Scrolls one pane only, leaving the rest of the page still. */
function scrollWithinPane(pane: HTMLElement | null, selector: string, ratio: number) {
  const target = pane?.querySelector<HTMLElement>(selector);
  if (!pane || !target || !pane.scrollTo) return;
  const offset = target.getBoundingClientRect().top - pane.getBoundingClientRect().top;
  const still = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  pane.scrollTo({ top: pane.scrollTop + offset - pane.clientHeight * ratio, behavior: still ? 'auto' : 'smooth' });
}

export function ReviewPage({ catalog, document: doc, onReviewed, unsaved }:
  { catalog: Catalog; document: DocumentDetail; onReviewed?: () => void; unsaved?: React.MutableRefObject<boolean> }) {
  const [caseNumber, setCaseNumber] = useState(0);
  const [selection, setSelection] = useState<Selection & { from: 'field' | 'quote' }>();
  const [onlyRisk, setOnlyRisk] = useState(false);
  const [allReviews, setAllReviews] = useState(doc.reviews ?? {});
  const [editing, setEditing] = useState<string>();
  const [problem, setProblem] = useState<string>();
  // a changed but unsaved value must not disappear because the reviewer clicked elsewhere
  const ownDirty = useRef(false);
  const dirty = unsaved ?? ownDirty;

  useEffect(() => {
    const warn = (event: BeforeUnloadEvent) => { if (dirty.current) event.preventDefault(); };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
  const sourcePane = useRef<HTMLDivElement>(null);
  const fieldsPane = useRef<HTMLDivElement>(null);

  const cases = doc.output?.cases ?? [];
  const current = cases[caseNumber];
  const fields = ordered(catalog);
  const reviewsOf = (item: CaseResult): CaseReviews => allReviews[item.case_index] ?? {};
  const reviews = current ? reviewsOf(current) : {};

  const leaveEditor = () => { dirty.current = false; setEditing(undefined); setProblem(undefined); };
  const blocked = () => {
    if (dirty.current) setProblem('Save or cancel your edit first.');
    return dirty.current;
  };
  const selectField = (fieldId: string, quoteIndex = 0) => {
    if (fieldId !== editing) {
      if (blocked()) return;
      leaveEditor();
    }
    setSelection({ fieldId, quoteIndex, from: 'field' });
  };
  const selectQuote = (s: Selection) => {
    if (blocked()) return;
    leaveEditor();
    setOnlyRisk(false);
    setSelection({ ...s, from: 'quote' });
  };
  const openCase = (next: number) => {
    if (blocked()) return;
    leaveEditor();
    setCaseNumber(next);
    setSelection(undefined);
  };

  /** Saves a decision. The screen changes only once the server has accepted it. */
  const review = async (fieldId: string, action: ReviewAction, value?: FieldValue) => {
    if (!current) return false;
    try {
      const updated = await api.review(doc.id, current.case_index, fieldId, action, value);
      setAllReviews(updated.reviews);
      setProblem(undefined);
      onReviewed?.();
      // working through the risky fields: once one is decided, go to the next without being asked
      const wasRisky = needsCheck(fieldResultOf(current, fieldId), reviews[fieldId]);
      if (wasRisky && (action === 'accept' || action === 'reject')) {
        const next = byRisk(current, fields, updated.reviews[current.case_index] ?? {})[0];
        // only if the reviewer has not clicked somewhere else while it was saving
        if (next) {
          setSelection((now) => (now?.fieldId === fieldId ? { fieldId: next.id, quoteIndex: 0, from: 'field' } : now));
        }
      }
      return true;
    } catch (error) {
      setProblem((error as Error).message);
      return false;
    }
  };

  useEffect(() => {
    if (!selection) return;
    if (selection.from === 'field') {
      const exact = `mark.active[data-quote="${selection.quoteIndex}"]`;
      scrollWithinPane(sourcePane.current, sourcePane.current?.querySelector(exact) ? exact : 'mark.active', 0.3);
    }
    scrollWithinPane(fieldsPane.current, `[data-field="${CSS_ESCAPE(selection.fieldId)}"]`, 0.35);
  }, [selection]);

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const typing = event.target instanceof HTMLSelectElement || editing !== undefined;
      if (!current || typing || event.ctrlKey || event.metaKey || event.altKey) return;
      if (event.key === 'j' || event.key === 'k') {
        const list = fields.filter((f) => !onlyRisk || needsCheck(fieldResultOf(current, f.id), reviews[f.id]));
        if (list.length === 0) return;
        const at = list.findIndex((f) => f.id === selection?.fieldId);
        const step = event.key === 'j' ? 1 : -1;
        selectField(list[at < 0 ? 0 : (at + step + list.length) % list.length].id);
      } else if (event.key === 'n') {
        const list = byRisk(current, fields, reviews);
        if (list.length > 0) selectField(list[(list.findIndex((f) => f.id === selection?.fieldId) + 1) % list.length].id);
      } else if (selection && 'areu'.includes(event.key)) {
        const action = actionsFor(fieldResultOf(current, selection.fieldId), reviews[selection.fieldId])
          .find((candidate) => candidate.key === event.key);
        if (!action) return;
        event.preventDefault();
        if (action.run === 'edit') setEditing(selection.fieldId);
        else void review(selection.fieldId, action.run);
      } else if (event.key === '[' || event.key === ']') {
        openCase((caseNumber + (event.key === ']' ? 1 : cases.length - 1)) % cases.length);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  const selectedResult = current && selection ? fieldResultOf(current, selection.fieldId) : undefined;

  return (
    <>
      <div className="pane source-pane" ref={sourcePane}>
        <div className="pane-head">
          <h2>{doc.id} · {doc.title}</h2>
          <span className="legend"><span className="sample">underlined</span> cited evidence</span>
        </div>
        <SourcePane text={doc.text} spans={spansOf(current, catalog)} selection={selection}
          conflict={selectedResult?.status === 'conflict'} onSelect={selectQuote} />
      </div>
      <div className="pane fields-pane" ref={fieldsPane}>
        {!doc.output && (
          <Message icon="…" title="Not processed yet"><p>The pipeline has produced no output for this document.</p></Message>
        )}
        {doc.output && !current && <NoCase flags={doc.output.flags} />}
        {current && (
          <>
            <div className="case-header">
              {cases.length > 1 && (
                <div className="tabs" role="tablist">
                  {cases.map((item, i) => {
                    const counts = countByStatus(item, fields, reviewsOf(item));
                    return (
                      <button key={item.case_index} type="button" role="tab" aria-selected={i === caseNumber}
                        onClick={() => openCase(i)}>
                        {item.label ?? `Case ${i + 1}`}
                        <small>{counts.conflict + counts.low + counts.medium} to check · {counts.unknown} not stated</small>
                      </button>
                    );
                  })}
                </div>
              )}
              <CaseSummary item={current} label={current.label ?? `Case ${caseNumber + 1}`} catalog={catalog} reviews={reviews}
                onlyRisk={onlyRisk} onFilter={setOnlyRisk} onJump={selectField} />
              {problem && <div className="problem" role="alert">{problem}</div>}
            </div>
            {catalog.sections.map((section) => {
              const all = catalog.fields.filter((f) => f.section === section.id);
              const open = all.filter((f) => needsCheck(fieldResultOf(current, f.id), reviews[f.id]));
              const shown = onlyRisk ? open : all;
              const risky = open.length;
              if (shown.length === 0) return null;
              return (
                <section key={section.id}>
                  <div className="eyebrow"><span>{section.label}</span><span>{risky > 0 && `${risky} to check`}</span></div>
                  {shown.map((field) => (
                    <FieldRow key={`${caseNumber}-${field.id}`} field={field} result={fieldResultOf(current, field.id)}
                      text={doc.text} selected={selection?.fieldId === field.id}
                      quoteIndex={selection?.quoteIndex ?? 0} onSelect={(i) => selectField(field.id, i)}
                      review={reviews[field.id]} editing={editing === field.id}
                      onEditing={(on) => { dirty.current = false; setProblem(undefined); setEditing(on ? field.id : undefined); }}
                      onDirty={(value) => { dirty.current = value; }}
                      onReview={(action, value) => review(field.id, action, value)} />
                  ))}
                </section>
              );
            })}
            {onlyRisk && byRisk(current, fields, reviews).length === 0 && <Message icon="✓" title="Nothing needs checking" />}
          </>
        )}
      </div>
    </>
  );
}

const CSS_ESCAPE = (value: string) => value.replace(/["\\]/g, '\\$&');

function CaseSummary({ item, label, catalog, reviews, onlyRisk, onFilter, onJump }:
  { item: CaseResult; label: string; catalog: Catalog; reviews: CaseReviews; onlyRisk: boolean;
    onFilter: (value: boolean) => void; onJump: (fieldId: string) => void }) {
  const fields = ordered(catalog);
  const counts = countByStatus(item, fields, reviews);
  const done = fields.filter((f) => reviews[f.id]).length;
  return (
    <div className="case-summary">
      <h3>{label}</h3>
      <div className="progress">
        <progress value={done} max={fields.length} aria-label="Review progress" />
        <span>{done} of {fields.length} reviewed</span>
      </div>
      {(['conflict', 'low', 'medium', 'unknown'] as const).map((kind) => (
        <button key={kind} type="button" className="count-button" disabled={counts[kind] === 0}
          onClick={() => {
            const first = fields.find((f) => !reviews[f.id] && statusKindOf(fieldResultOf(item, f.id)) === kind);
            if (first) onJump(first.id);
          }}>
          <Badge kind={kind} count={counts[kind]} />
        </button>
      ))}
      <div className="segmented">
        <button type="button" aria-pressed={!onlyRisk} onClick={() => onFilter(false)}>All</button>
        <button type="button" aria-pressed={onlyRisk} onClick={() => onFilter(true)}>
          Needs check {counts.conflict + counts.low + counts.medium}
        </button>
      </div>
    </div>
  );
}

function NoCase({ flags }: { flags: string[] }) {
  if (flags.includes('unsupported_format')) {
    return (
      <Message icon="!" title="This document could not be processed">
        <p>Review it manually. It may still contain a case.</p>
      </Message>
    );
  }
  return (
    <Message icon="∅" title="No case in this document">
      <p>There are no fields to review.</p>
      <div>{flags.map((flag) => <span key={flag} className="chip">{flagLabel(flag)}</span>)}</div>
      <p className="muted">A case needs a patient, a reporter, a suspect drug and an adverse event. Read the text to confirm.</p>
    </Message>
  );
}
