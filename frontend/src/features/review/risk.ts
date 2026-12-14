import type { CaseResult, CatalogField, FieldResult, Review } from '../../api/types';

export type CaseReviews = Record<string, Review>;

export type Kind = 'high' | 'medium' | 'low' | 'conflict' | 'unknown';

export const BADGE: Record<Kind, { glyph: string; word: string }> = {
  high: { glyph: '|||', word: 'High' },
  medium: { glyph: '||.', word: 'Medium' },
  low: { glyph: '|..', word: 'Low' },
  conflict: { glyph: '!!', word: 'Conflict' },
  unknown: { glyph: '?', word: 'Not stated' },
};

/** The order in which risky fields deserve attention. */
const RISK_ORDER: Kind[] = ['conflict', 'low', 'medium'];

export function fieldResultOf(item: CaseResult, fieldId: string): FieldResult {
  return item.fields[fieldId] ?? { status: 'unknown', note: 'No result for this field.' };
}

export function statusKindOf(result: FieldResult): Kind {
  if (result.status !== 'extracted') return result.status;
  return result.confidence ?? 'high';
}

/** A field the reviewer has decided on no longer asks for attention. */
export function needsCheck(result: FieldResult, review?: Review): boolean {
  return !review && RISK_ORDER.includes(statusKindOf(result));
}

export function byRisk(item: CaseResult, fields: CatalogField[], reviews: CaseReviews): CatalogField[] {
  const rank = (field: CatalogField) =>
    reviews[field.id] ? -1 : RISK_ORDER.indexOf(statusKindOf(fieldResultOf(item, field.id)));
  return fields.filter((field) => rank(field) >= 0).sort((a, b) => rank(a) - rank(b));
}

/** Counts of the fields still to be reviewed. */
export function countByStatus(item: CaseResult, fields: CatalogField[], reviews: CaseReviews): Record<Kind, number> {
  const counts: Record<Kind, number> = { high: 0, medium: 0, low: 0, conflict: 0, unknown: 0 };
  fields.filter((field) => !reviews[field.id]).forEach((field) => counts[statusKindOf(fieldResultOf(item, field.id))]++);
  return counts;
}
