import type { CatalogField, FieldResult, FieldType, FieldValue } from '../api/types';

interface ControlProps {
  field: CatalogField;
  value?: FieldValue;
  placeholder: string;
  /** Present only while the reviewer is editing. */
  onChange?: (value: FieldValue) => void;
}

/** Longer option lists become a dropdown. */
const MAX_RADIOS = 7;

const optionLabel = (field: CatalogField, code: string) =>
  field.options?.find((option) => option.code === code)?.label ?? code;

/** Read-only controls stay out of the tab order. */
const editable = (onChange?: unknown) => ({ readOnly: !onChange, tabIndex: onChange ? undefined : -1 });

function TextControl({ field, value, placeholder, onChange, short = false, numeric = false }:
  ControlProps & { short?: boolean; numeric?: boolean }) {
  return (
    <input className={short ? 'input input-short' : 'input'} {...editable(onChange)} aria-label={field.label}
      inputMode={numeric ? 'decimal' : undefined} value={value === undefined ? '' : String(value)}
      placeholder={placeholder} onChange={(event) => onChange?.(event.target.value)} />
  );
}

function NumberControl(props: ControlProps) {
  return <TextControl {...props} short numeric />;
}

function DateControl(props: ControlProps) {
  const value = typeof props.value === 'string' ? props.value : '';
  if (!value && !props.onChange) return <TextControl {...props} short />;
  // spelled out as well, because a date input shows the digits in the browser's own order
  const long = value && new Date(`${value}T00:00:00`).toLocaleDateString('en-GB',
    { day: 'numeric', month: 'short', year: 'numeric' });
  return (
    <div className="date">
      <input className="input" type="date" {...editable(props.onChange)} aria-label={props.field.label}
        value={value} onChange={(event) => props.onChange?.(event.target.value)} />
      <span>{long}</span>
    </div>
  );
}

function Choices({ field, selected, multiple, placeholder, onToggle }:
  { field: CatalogField; selected: string[]; multiple: boolean; placeholder: string; onToggle?: (code: string) => void }) {
  return (
    <>
      <div className={multiple ? 'options multiple' : 'options'} role="group" aria-label={field.label}>
        {field.options?.map((option) => (
          <label key={option.code}>
            <input type={multiple ? 'checkbox' : 'radio'} {...editable(onToggle)}
              checked={selected.includes(option.code)} onChange={() => onToggle?.(option.code)} />
            {option.label}
          </label>
        ))}
      </div>
      {selected.length === 0 && <div className="muted">{placeholder}</div>}
    </>
  );
}

function CodedControl({ field, value, placeholder, onChange }: ControlProps) {
  const code = typeof value === 'string' ? value : undefined;
  if ((field.options?.length ?? 0) > MAX_RADIOS) {
    return (
      <select className="input" disabled={!onChange} aria-label={field.label} value={code ?? ''}
        onChange={(event) => onChange?.(event.target.value)}>
        <option value="" disabled>{placeholder}</option>
        {field.options?.map((option) => <option key={option.code} value={option.code}>{option.label}</option>)}
      </select>
    );
  }
  return <Choices field={field} selected={code ? [code] : []} multiple={false} placeholder={placeholder}
    onToggle={onChange} />;
}

function MultiCodedControl({ field, value, placeholder, onChange }: ControlProps) {
  const selected = Array.isArray(value) ? value : [];
  const toggle = onChange && ((code: string) =>
    onChange(selected.includes(code) ? selected.filter((item) => item !== code) : [...selected, code]));
  return <Choices field={field} selected={selected} multiple placeholder={placeholder} onToggle={toggle} />;
}

function ListControl(props: ControlProps) {
  const { onChange } = props;
  if (onChange) {
    // one item per line, because a term may itself contain a comma
    return (
      <textarea className="input" rows={3} aria-label={props.field.label} placeholder="One item per line"
        value={Array.isArray(props.value) ? props.value.join('\n') : ''}
        onChange={(event) => onChange(event.target.value.split('\n'))} />
    );
  }
  if (!Array.isArray(props.value)) return <TextControl {...props} />;
  if (props.value.length === 0) {
    return <div><b>None</b> <span className="muted">stated in the document</span></div>;
  }
  return (
    <ul className="chips" aria-label={props.field.label}>
      {props.value.map((item) => <li key={item} className="chip">{item}</li>)}
    </ul>
  );
}

/** One control per catalog type. No control knows which field it is showing. */
const CONTROLS: Record<FieldType, (props: ControlProps) => React.JSX.Element> = {
  string: TextControl,
  integer: NumberControl,
  number: NumberControl,
  date: DateControl,
  coded: CodedControl,
  coded_multi: MultiCodedControl,
  string_list: ListControl,
};

export function FieldControl({ field, result, value, onChange }:
  { field: CatalogField; result: FieldResult; value?: FieldValue; onChange?: (value: FieldValue) => void }) {
  const Control = CONTROLS[field.type] ?? TextControl;
  const placeholder = result.status === 'conflict' ? 'No value chosen' : 'Not stated';
  return (
    <div className={onChange ? 'editing' : value === undefined ? 'empty-control' : undefined}>
      <Control field={field} value={value} placeholder={placeholder} onChange={onChange} />
    </div>
  );
}

/** Turns what was typed into the JSON type the field expects. The server does the validating. */
export function toSubmit(type: FieldType, draft: FieldValue | undefined): FieldValue | undefined {
  if (type === 'string_list') {
    return (Array.isArray(draft) ? draft : []).map((item) => item.trim()).filter(Boolean);
  }
  if ((type === 'integer' || type === 'number') && typeof draft === 'string') {
    const number = Number(draft);
    return draft.trim() && Number.isFinite(number) ? number : draft;
  }
  return draft;
}

export function describe(field: CatalogField, value: FieldValue | undefined): string {
  if (value === undefined) return 'no value';
  const label = (item: string) => (field.type.startsWith('coded') ? optionLabel(field, item) : item);
  if (Array.isArray(value)) return value.length ? value.map(label).join(', ') : 'none';
  return typeof value === 'string' ? label(value) : String(value);
}
