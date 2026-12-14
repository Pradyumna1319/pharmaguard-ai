import type { Provenance } from '../../api/types';

export interface Span extends Provenance {
  fieldId: string;
  quoteIndex: number;
}

export interface Segment {
  text: string;
  start: number;
  spans: Span[];
}

const fold = (text: string) => text.replace(/\s+/g, ' ').trim().toLowerCase();

/** Positions count code points, not JavaScript's UTF-16 units, so the text is split by code point. */
export function matchesDocument(text: string, quote: Provenance): boolean {
  const points = Array.from(text);
  if (quote.start < 0 || quote.end > points.length || quote.start >= quote.end) return false;
  return fold(points.slice(quote.start, quote.end).join('')) === fold(quote.quote);
}

/** Cuts the text at every quote boundary, so overlapping quotes need no nested markup. */
export function splitIntoSegments(text: string, spans: Span[]): Segment[] {
  const points = Array.from(text);
  const usable = spans.filter((span) => matchesDocument(text, span));
  const cuts = [...new Set([0, points.length, ...usable.flatMap((s) => [s.start, s.end])])].sort((a, b) => a - b);
  return cuts.slice(0, -1).map((start, i) => {
    const end = cuts[i + 1];
    return {
      start,
      text: points.slice(start, end).join(''),
      spans: usable.filter((span) => span.start <= start && span.end >= end),
    };
  });
}
