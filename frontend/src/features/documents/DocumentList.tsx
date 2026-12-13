import { useState } from 'react';
import type { DocumentSummary } from '../../api/types';
import { flagLabel } from '../../components/states';

function count(cases: number | null) {
  if (cases === null) return 'Not processed';
  if (cases === 0) return 'No case';
  return cases === 1 ? '1 case' : `${cases} cases`;
}

export function DocumentList({ documents, selected, duplicates, onSelect }:
  { documents: DocumentSummary[]; selected?: string; duplicates: Set<string>; onSelect: (id: string) => void }) {
  const [query, setQuery] = useState('');
  const wanted = query.trim().toLowerCase();
  const shown = documents.filter((item) => `${item.id} ${item.title}`.toLowerCase().includes(wanted));

  return (
    <>
      <div className="list-head">
        <div className="eyebrow">Documents · {documents.length}</div>
        <input className="input search" type="search" placeholder="Search documents" aria-label="Search documents"
          value={query} onChange={(event) => setQuery(event.target.value)} />
      </div>
      {shown.length === 0 && <p className="hint">No document matches.</p>}
      {shown.map((item) => (
        <button key={item.id} type="button" className="document" title={item.title}
          aria-current={item.id === selected} onClick={() => onSelect(item.id)}>
          <span className="document-top"><b>{item.id}</b><span className="count">{count(item.caseCount)}</span></span>
          <span className="title">{item.title}</span>
          <span className="chips-row">
            {item.toCheck > 0 && <span className="chip attention">{item.toCheck} to check</span>}
            {duplicates.has(item.id) && <span className="chip duplicate">duplicate</span>}
            {item.flags.map((flag) => <span key={flag} className="chip">{flagLabel(flag)}</span>)}
          </span>
          {item.reviewed > 0 && (
            <span className="document-progress">
              <progress value={item.reviewed} max={item.reviewable} aria-label={`${item.id} review progress`} />
              {item.reviewed}/{item.reviewable}
            </span>
          )}
        </button>
      ))}
    </>
  );
}
