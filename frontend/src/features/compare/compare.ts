import type { CaseResult, CatalogField, FieldResult } from '../../api/types';
import { fieldResultOf } from '../review/risk';

export type Verdict = 'match' | 'differ' | 'one' | 'neither';

/** Case, order and spacing do not make two values different. */
const comparable = (result: FieldResult) => {
  if (result.status !== 'extracted' || result.value === undefined) return undefined;
  const items = Array.isArray(result.value) ? result.value : [result.value];
  return items.map((item) => String(item).trim().toLowerCase()).sort().join('|');
};

export function compareFields(left: FieldResult, right: FieldResult): Verdict {
  const [a, b] = [comparable(left), comparable(right)];
  if (a === undefined && b === undefined) return 'neither';
  if (a === undefined || b === undefined) return 'one';
  return a === b ? 'match' : 'differ';
}

/** A report may hold several cases; compare the pair that agrees on the most fields. */
export function closestPair(left: CaseResult[], right: CaseResult[], fields: CatalogField[]) {
  const score = (a: CaseResult, b: CaseResult) =>
    fields.filter((field) => compareFields(fieldResultOf(a, field.id), fieldResultOf(b, field.id)) === 'match').length;
  const pairs = left.flatMap((a) => right.map((b) => ({ a, b, matches: score(a, b) })));
  return pairs.sort((x, y) => y.matches - x.matches)[0];
}
