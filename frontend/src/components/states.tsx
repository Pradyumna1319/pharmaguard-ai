export function Loading({ label }: { label: string }) {
  return (
    <div role="status" aria-label={label}>
      {[70, 90, 55, 80, 65, 85].map((width, i) => <div key={i} className="skeleton" style={{ width: `${width}%` }} />)}
    </div>
  );
}

export function Message({ icon, title, children }: { icon: string; title: string; children?: React.ReactNode }) {
  return (
    <div className="message">
      <div className="icon" aria-hidden="true">{icon}</div>
      <h3>{title}</h3>
      {children}
    </div>
  );
}

export function Failure({ error, retry }: { error: string; retry: () => void }) {
  return (
    <div role="alert">
      <Message icon="!" title="Could not load">
        <p>{error}</p>
        <button type="button" className="button" onClick={retry}>Retry</button>
      </Message>
    </div>
  );
}

export const flagLabel = (flag: string) => flag.replaceAll('_', ' ');
