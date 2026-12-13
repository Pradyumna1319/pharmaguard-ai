export type FieldType = 'string' | 'integer' | 'number' | 'date' | 'coded' | 'coded_multi' | 'string_list';

export interface CatalogOption {
  code: string;
  label: string;
}

export interface CatalogField {
  id: string;
  label: string;
  section: string;
  type: FieldType;
  options?: CatalogOption[];
}

export interface Catalog {
  sections: { id: string; label: string }[];
  fields: CatalogField[];
}

export interface Provenance {
  quote: string;
  start: number;
  end: number;
}

export type Status = 'extracted' | 'unknown' | 'conflict';
export type Confidence = 'high' | 'medium' | 'low';
export type FieldValue = string | number | string[];

export interface FieldResult {
  status: Status;
  value?: FieldValue;
  confidence?: Confidence;
  provenance?: Provenance[];
  note?: string;
}

export interface CaseResult {
  case_index: number;
  label?: string;
  fields: Record<string, FieldResult>;
}

export interface DocumentSummary {
  id: string;
  title: string;
  caseCount: number | null;
  flags: string[];
  reviewed: number;
  reviewable: number;
  toCheck: number;
}

export interface DuplicateGroup {
  document_ids: string[];
  confidence?: Confidence;
  reason?: string;
}

export type ReviewAction = 'accept' | 'reject' | 'edit' | 'reset';

/** A reviewer's decision. The model's result stays as it was. */
export interface Review {
  action: Exclude<ReviewAction, 'reset'>;
  value?: FieldValue;
}

/** case index, then field id */
export type Reviews = Record<string, Record<string, Review>>;

export interface DocumentDetail {
  id: string;
  title: string;
  text: string;
  output: { flags: string[]; cases: CaseResult[] } | null;
  reviews: Reviews;
}
