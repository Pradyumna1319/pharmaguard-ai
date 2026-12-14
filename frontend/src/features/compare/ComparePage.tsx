import { useState } from 'react';
import { api, useLoad } from '../../api/client';
import type { Catalog, CaseResult, DocumentDetail, DuplicateGroup, FieldResult, CatalogField } from '../../api/types';
import { Failure, Loading, Message } from '../../components/states';
import { describe } from '../../fields/FieldControl';
import type { Span } from '../review/highlight';
import { fieldResultOf } from '../review/risk';
import { SourcePane } from '../review/SourcePane';
import { closestPair, compareFields } from './compare';
import type { Verdict } from './compare';

const VERDICT: Record<Verdict, string> = { match: '= Same', differ: '≠ Differs', one: '½ Only one', neither: '– Not stated' };

export function ComparePage({ catalog, groups }: { catalog: Catalog; groups: DuplicateGroup[] }) {
  if (groups.length === 0) {
    return <Message icon="∅" title="No duplicates found"><p>No two reports describe the same case.</p></Message>;
  }
  return (
    <div className="compare">
      {groups.map((group) => <Pair key={group.document_ids.join()} catalog={catalog} group={group} />)}
    </div>
  );
}

function Pair({ catalog, group }: { catalog: Catalog; group: DuplicateGroup }) {
  const [first, second] = group.document_ids;
  const left = useLoad(api.document(first), first);
  const right = useLoad(api.document(second), second);
  const failed = left.error ? left : right.error ? right : undefined;
  if (failed?.error) return <Failure error={failed.error} retry={failed.retry} />;
  if (!left.data || !right.data) return <Loading label="Loading comparison" />;
  return <Comparison catalog={catalog} group={group} left={left.data} right={right.data} />;
}

export function Comparison({ catalog, group, left, right }:
  { catalog: Catalog; group: DuplicateGroup; left: DocumentDetail; right: DocumentDetail }) {
  const [field, setField] = useState<string>();
  const [onlyDifferences, setOnlyDifferences] = useState(false);
  const pair = closestPair(left.output?.cases ?? [], right.output?.cases ?? [], catalog.fields);
  if (!pair) return <Message icon="…" title="Nothing to compare"><p>One of the reports has no case.</p></Message>;

  const rows = catalog.sections.flatMap((section) => catalog.fields.filter((f) => f.section === section.id))
    .map((f) => ({ field: f, a: fieldResultOf(pair.a, f.id), b: fieldResultOf(pair.b, f.id) }))
    .map((row) => ({ ...row, verdict: compareFields(row.a, row.b) }));
  const count = (kind: Verdict) => rows.filter((row) => row.verdict === kind).length;
  const shown = onlyDifferences ? rows.filter((row) => row.verdict === 'differ' || row.verdict === 'one') : rows;

  return (
    <article className="card pair">
      <header className="pair-head">
        <h2>{left.id} and {right.id} describe the same case</h2>
        {group.confidence && <span className={`badge ${group.confidence}`}>{group.confidence} confidence</span>}
        {group.reason && <p>{group.reason}</p>}
        <div className="pair-stats">
          <span className="verdict match">{count('match')} same</span>
          <span className="verdict differ">{count('differ')} differ</span>
          <span className="verdict one">{count('one')} only in one</span>
          <label><input type="checkbox" checked={onlyDifferences}
            onChange={(event) => setOnlyDifferences(event.target.checked)} /> Differences only</label>
        </div>
      </header>
      <table>
        <thead><tr><th>Field</th><th>{left.id}</th><th>{right.id}</th><th>Result</th></tr></thead>
        <tbody>
          {shown.map((row) => (
            <tr key={row.field.id} tabIndex={0} className={`${row.verdict}${field === row.field.id ? ' selected' : ''}`}
              onClick={() => setField(row.field.id)}
              onKeyDown={(event) => { if (event.key === 'Enter') setField(row.field.id); }}>
              <th scope="row">{row.field.label}</th>
              <td><Value field={row.field} result={row.a} /></td>
              <td><Value field={row.field} result={row.b} /></td>
              <td><span className={`verdict ${row.verdict}`}>{VERDICT[row.verdict]}</span></td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="hint">Select a row to highlight its evidence in both reports.</p>
      <div className="sources">
        <Report document={left} item={pair.a} fieldId={field} />
        <Report document={right} item={pair.b} fieldId={field} />
      </div>
    </article>
  );
}

function Value({ field, result }: { field: CatalogField; result: FieldResult }) {
  if (result.status === 'conflict') return <em>Conflict</em>;
  return result.status === 'extracted' ? <>{describe(field, result.value)}</> : <em>Not stated</em>;
}

function Report({ document: report, item, fieldId }: { document: DocumentDetail; item: CaseResult; fieldId?: string }) {
  const spans: Span[] = Object.entries(item.fields).flatMap(([id, result]) =>
    (result.provenance ?? []).map((quote, quoteIndex) => ({ ...quote, fieldId: id, quoteIndex })));
  return (
    <section className="report">
      <h3>{report.id} · {report.title}</h3>
      <SourcePane text={report.text} spans={spans} conflict={false} onSelect={() => undefined}
        selection={fieldId ? { fieldId, quoteIndex: 0 } : undefined} />
    </section>
  );
}
