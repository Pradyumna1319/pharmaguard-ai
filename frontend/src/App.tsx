import { useEffect, useRef, useState } from 'react';
import { api, useLoad } from './api/client';
import { Failure, Loading, Message } from './components/states';
import { ComparePage } from './features/compare/ComparePage';
import { DocumentList } from './features/documents/DocumentList';
import { ReviewPage } from './features/review/ReviewPage';

/** The address of the comparison view. */
const COMPARE = '~duplicates';

const fromHash = () => decodeURIComponent(window.location.hash.slice(1));

export function App() {
  const catalog = useLoad(api.catalog, 'catalog');
  const documents = useLoad(api.documents, 'documents');
  const duplicates = useLoad(api.duplicates, 'duplicates');
  const [chosen, setChosen] = useState(fromHash);
  const selected = chosen || documents.data?.[0]?.id;

  useEffect(() => {
    const onHash = () => setChosen(fromHash());
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  const unsaved = useRef(false);
  const open = (id: string) => {
    if (id !== selected && unsaved.current && !window.confirm('Discard your unsaved change?')) return;
    unsaved.current = false;
    window.location.hash = encodeURIComponent(id);
    setChosen(id);
  };

  const groups = duplicates.data?.groups ?? [];
  const comparing = chosen === COMPARE;
  const inGroup = new Set(groups.flatMap((group) => group.document_ids));
  const toCheck = documents.data?.reduce((sum, item) => sum + (item.toCheck ?? 0), 0) ?? 0;

  return (
    <div className="app">
      <header className="app-header">
        <span className="logo" aria-hidden="true">✚</span>
        <h1>Case review</h1>
        {documents.data && (
          <span className="summary">{documents.data.length} documents · {toCheck} fields to check</span>
        )}
        <nav className="views" aria-label="Views">
          <button type="button" aria-current={!comparing} onClick={() => open(documents.data?.[0]?.id ?? '')}>Review</button>
          <button type="button" aria-current={comparing} onClick={() => open(COMPARE)}>
            Duplicates{groups.length > 0 && <b>{groups.length}</b>}
          </button>
        </nav>
      </header>
      <main>
        <nav className="pane list-pane" aria-label="Documents">
          {documents.error && <Failure error={documents.error} retry={documents.retry} />}
          {!documents.data && !documents.error && <Loading label="Loading documents" />}
          {documents.data && (
            <DocumentList documents={documents.data} selected={selected} duplicates={inGroup} onSelect={open} />
          )}
        </nav>
        {catalog.error ? (
          <div className="pane main-view"><Failure error={catalog.error} retry={catalog.retry} /></div>
        ) : documents.data?.length === 0 ? (
          <div className="pane main-view"><Message icon="∅" title="No documents found" /></div>
        ) : comparing && catalog.data ? (
          <div className="pane main-view">
            {duplicates.error && <Failure error={duplicates.error} retry={duplicates.retry} />}
            {!duplicates.data && !duplicates.error && <Loading label="Loading duplicates" />}
            {duplicates.data && <ComparePage catalog={catalog.data} groups={groups} />}
          </div>
        ) : selected && catalog.data ? (
          // the key resets case, selection and scroll when the document changes
          <Review key={selected} id={selected} catalog={catalog.data} onReviewed={documents.retry} unsaved={unsaved} />
        ) : (
          <div className="pane main-view">{!documents.error && <Loading label="Loading" />}</div>
        )}
      </main>
      <footer>
        <span><kbd>j</kbd> <kbd>k</kbd> next / previous field</span>
        <span><kbd>n</kbd> next to check</span>
        <span><kbd>a</kbd> accept <kbd>r</kbd> reject <kbd>e</kbd> edit <kbd>u</kbd> undo</span>
        <span><kbd>[</kbd> <kbd>]</kbd> switch case</span>
      </footer>
    </div>
  );
}

function Review({ id, catalog, onReviewed, unsaved }:
  { id: string; catalog: Parameters<typeof ReviewPage>[0]['catalog']; onReviewed: () => void;
    unsaved: React.MutableRefObject<boolean> }) {
  const document = useLoad(api.document(id), id);
  if (document.error) return <div className="pane main-view"><Failure error={document.error} retry={document.retry} /></div>;
  if (!document.data) return <div className="pane main-view"><Loading label={`Loading ${id}`} /></div>;
  return <ReviewPage catalog={catalog} document={document.data} onReviewed={onReviewed} unsaved={unsaved} />;
}
