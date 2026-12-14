import type { Span } from './highlight';
import { splitIntoSegments } from './highlight';

export interface Selection {
  fieldId: string;
  quoteIndex: number;
}

/** The document as text nodes only, never as HTML. */
export function SourcePane({ text, spans, selection, conflict, onSelect }:
  { text: string; spans: Span[]; selection?: Selection; conflict: boolean; onSelect: (s: Selection) => void }) {
  if (!text) {
    return <p className="hint">This document has no text to show. It could only be provided as an image.</p>;
  }
  return (
    <pre className="source">
      {splitIntoSegments(text, spans).map((part) => {
        if (part.spans.length === 0) return <span key={part.start}>{part.text}</span>;
        const active = part.spans.find((span) => span.fieldId === selection?.fieldId);
        const target = active ?? part.spans[0];
        return (
          <mark key={part.start} className={active ? 'active' : undefined}
            data-quote={active?.quoteIndex}
            onClick={() => onSelect({ fieldId: target.fieldId, quoteIndex: target.quoteIndex })}>
            {conflict && active && active.start === part.start && (
              <span className="quote-letter" aria-hidden="true">{'ABCD'[active.quoteIndex]}</span>
            )}
            {part.text}
          </mark>
        );
      })}
    </pre>
  );
}
