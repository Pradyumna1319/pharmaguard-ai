import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { ErrorBoundary } from '../components/ErrorBoundary';
import type { Catalog, DocumentDetail } from '../api/types';
import { Comparison } from '../features/compare/ComparePage';
import { matchesDocument, splitIntoSegments } from '../features/review/highlight';
import { ReviewPage } from '../features/review/ReviewPage';

/** A made-up catalog with one field of every type: the screen must not depend on the real one. */
const catalog: Catalog = {
  sections: [{ id: 's', label: 'Everything' }],
  fields: [
    { id: 'a', label: 'Name', section: 's', type: 'string' },
    { id: 'b', label: 'Years', section: 's', type: 'integer' },
    { id: 'c', label: 'Amount', section: 's', type: 'number' },
    { id: 'd', label: 'When', section: 's', type: 'date' },
    { id: 'e', label: 'Kind', section: 's', type: 'coded', options: [{ code: 'x', label: 'Option X' }] },
    { id: 'f', label: 'Kinds', section: 's', type: 'coded_multi', options: [{ code: 'y', label: 'Option Y' }] },
    { id: 'g', label: 'Items', section: 's', type: 'string_list' },
  ],
};

const text = 'Ann was 40. Later: aged 41. Took 5 on 2026-03-02.';
const quote = (words: string) => ({ quote: words, start: text.indexOf(words), end: text.indexOf(words) + words.length });
const sure = (value: string | number | string[], words: string) =>
  ({ status: 'extracted' as const, value, confidence: 'high' as const, provenance: [quote(words)] });

const detail: DocumentDetail = {
  id: 'X1', title: 'A report', text, reviews: {},
  output: {
    flags: [],
    cases: [
      {
        case_index: 0, label: 'First',
        fields: {
          a: sure('Ann', 'Ann was'),
          b: { status: 'conflict', provenance: [quote('was 40'), quote('aged 41')], note: 'Two ages' },
          c: sure(5, 'Took 5'),
          d: sure('2026-03-02', 'on 2026-03-02'),
          e: sure('x', 'Later'),
          f: sure(['y'], 'Later'),
          g: sure(['one', 'two'], 'Took 5'),
        },
      },
      { case_index: 1, label: 'Second', fields: {} },
    ],
  },
};

const activeText = () => [...document.querySelectorAll('mark.active')].map((mark) => mark.textContent).join('');

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  window.location.hash = '';
});

describe('review screen', () => {
  it('renders every catalog type from the catalog', () => {
    render(<ReviewPage catalog={catalog} document={detail} />);

    expect((screen.getByLabelText('Name') as HTMLInputElement).value).toBe('Ann');
    expect((screen.getByLabelText('When') as HTMLInputElement).type).toBe('date');
    expect((screen.getByLabelText('Option X') as HTMLInputElement).checked).toBe(true);
    expect((screen.getByLabelText('Option Y') as HTMLInputElement).type).toBe('checkbox');
    expect(screen.getByText('two')).toBeTruthy();
  });

  it('highlights both sides of a conflict', () => {
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Years'));

    expect(activeText()).toBe('Awas 40Baged 41');
  });

  it('selects a field when its quote is clicked', () => {
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(document.querySelector('mark')!);

    expect(document.querySelector('.field-row.selected .label')?.textContent).toBe('Name');
  });

  it('filters to risky fields and switches case', () => {
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Needs check 1'));
    expect(document.querySelectorAll('.field-row')).toHaveLength(1);

    fireEvent.click(screen.getByText('All'));
    fireEvent.click(screen.getByRole('tab', { name: /Second/ }));
    expect(screen.getAllByText('No result for this field.')).toHaveLength(7);
  });

  it('shows a document without a case on purpose', () => {
    render(<ReviewPage catalog={catalog} document={{ ...detail, output: { flags: ['no_adverse_event'], cases: [] } }} />);

    expect(screen.getByText('No case in this document')).toBeTruthy();
    expect(screen.getByText('no adverse event')).toBeTruthy();
  });

  it('shows loading, then an error with a way to retry', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    render(<App />);
    expect(screen.getAllByRole('status').length).toBeGreaterThan(0);

    expect((await screen.findAllByText('Cannot reach the server.')).length).toBeGreaterThan(0);
    expect(screen.getAllByRole('button', { name: 'Retry' }).length).toBeGreaterThan(0);
  });
});

/** A server that records each decision and answers with the reviews so far. */
function fakeServer() {
  const calls: { url: string; body: { action: string; value?: unknown } }[] = [];
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => {
    const body = JSON.parse(String(init.body));
    calls.push({ url, body });
    const field = url.split('/').pop()!;
    const reviews = body.action === 'reset' ? {} : { '0': { [field]: body } };
    return new Response(JSON.stringify({ ...detail, reviews }), { status: 200 });
  }));
  return calls;
}

describe('review actions', () => {
  it('accepts a field, counts it and lets it be undone', async () => {
    const calls = fakeServer();
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Years'));
    fireEvent.click(screen.getByRole('button', { name: /Keep as conflict/ }));

    expect(await screen.findByText('✓ Accepted')).toBeTruthy();
    expect(screen.getByText('1 of 7 reviewed')).toBeTruthy();
    expect(screen.getByText('Needs check 0')).toBeTruthy();
    expect(calls[0].url).toBe('/api/documents/X1/cases/0/fields/b');
    fireEvent.click(screen.getByRole('button', { name: /Undo/ }));
    expect(await screen.findByText('0 of 7 reviewed')).toBeTruthy();
  });

  it('sends an edited number as a number and keeps the model value visible', async () => {
    const calls = fakeServer();
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Amount'));
    fireEvent.click(screen.getByRole('button', { name: /Edit/ }));
    fireEvent.change(screen.getByLabelText('Amount'), { target: { value: '7' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText('✎ Edited')).toBeTruthy();
    expect(calls[0].body).toEqual({ action: 'edit', value: 7 });
    expect((screen.getByLabelText('Amount') as HTMLInputElement).value).toBe('7');
    expect(document.querySelector('s')?.textContent).toBe('5');
  });

  const offered = () => [...document.querySelectorAll('.actions button')].map((button) => button.textContent?.slice(2));

  it('offers only what makes sense for the state of the field', async () => {
    fakeServer();
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Name'));
    expect(offered()).toEqual(['Accept', 'Reject', 'Edit']);
    fireEvent.click(screen.getByText('Years'));
    expect(offered()).toEqual(['Choose value', 'Keep as conflict']);

    fireEvent.click(screen.getByText('Name'));
    fireEvent.click(screen.getByRole('button', { name: /Accept/ }));
    await screen.findByText('✓ Accepted');
    expect(offered()).toEqual(['Edit instead', 'Undo']);
  });

  it('moves to the next risky field once a risky one is decided, and stays put otherwise', async () => {
    fakeServer();
    const item = detail.output!.cases[0];
    const twoRisky: DocumentDetail = {
      ...detail,
      output: {
        flags: [],
        cases: [{ ...item, fields: { ...item.fields, c: { ...item.fields.c, confidence: 'medium' } } }],
      },
    };
    render(<ReviewPage catalog={catalog} document={twoRisky} />);
    const selected = () => document.querySelector('.field-row.selected .label')?.textContent;

    fireEvent.click(screen.getByText('Name'));
    fireEvent.click(screen.getByRole('button', { name: /Accept/ }));
    await screen.findByText('✓ Accepted');
    expect(selected()).toBe('Name');

    fireEvent.click(screen.getByText('Years'));
    fireEvent.click(screen.getByRole('button', { name: /Keep as conflict/ }));
    await waitFor(() => expect(selected()).toBe('Amount'));
  });

  it('shows only Save and Cancel while editing and keeps an unsaved change', () => {
    render(<ReviewPage catalog={catalog} document={detail} />);
    fireEvent.click(screen.getByText('Amount'));
    fireEvent.click(screen.getByRole('button', { name: /Edit/ }));
    const save = () => screen.getByRole('button', { name: 'Save' }) as HTMLButtonElement;

    expect([...document.querySelectorAll('.actions button')].map((b) => b.textContent)).toEqual(['Save', 'Cancel']);
    expect(save().disabled).toBe(true);
    fireEvent.change(screen.getByLabelText('Amount'), { target: { value: '' } });
    expect(save().disabled).toBe(true);
    fireEvent.change(screen.getByLabelText('Amount'), { target: { value: '9' } });
    expect(save().disabled).toBe(false);

    fireEvent.click(screen.getByText('Name'));
    expect(screen.getByRole('alert').textContent).toBe('Save or cancel your edit first.');
    expect((screen.getByLabelText('Amount') as HTMLInputElement).value).toBe('9');
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect((screen.getByLabelText('Amount') as HTMLInputElement).value).toBe('5');
  });

  it('accepts from the keyboard and shows why a save was refused', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('{"detail":"Years: above maximum"}', { status: 400 })));
    render(<ReviewPage catalog={catalog} document={detail} />);

    fireEvent.click(screen.getByText('Name'));
    fireEvent.keyDown(window, { key: 'a' });

    expect((await screen.findByRole('alert')).textContent).toBe('Years: above maximum');
    expect(screen.queryByText('✓ Accepted')).toBeNull();
  });
});

describe('duplicate comparison', () => {
  const other: DocumentDetail = {
    ...detail, id: 'X2',
    output: { flags: [], cases: [{ case_index: 0, fields: { a: sure('ann', 'Ann was'), c: sure(6, 'Took 5') } }] },
  };

  it('tells matching fields from differing ones and highlights both reports', () => {
    render(<Comparison catalog={catalog} group={{ document_ids: ['X1', 'X2'] }} left={detail} right={other} />);

    expect(screen.getByText('1 same')).toBeTruthy();
    expect(screen.getByText('1 differ')).toBeTruthy();
    fireEvent.click(screen.getByRole('rowheader', { name: 'Name' }));
    expect(activeText()).toBe('Ann wasAnn was');

    fireEvent.click(screen.getByRole('checkbox', { name: /Differences only/ }));
    expect(screen.queryByRole('rowheader', { name: 'Name' })).toBeNull();
  });
});

describe('unexpected errors', () => {
  it('shows a message instead of a blank page', () => {
    const quiet = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const Broken = (): React.JSX.Element => { throw new Error('boom'); };

    render(<ErrorBoundary><Broken /></ErrorBoundary>);

    expect(screen.getByRole('alert').textContent).toContain('Something went wrong');
    quiet.mockRestore();
  });
});

describe('highlighting', () => {
  it('counts code points, so an emoji does not shift the quote', () => {
    const marked = splitIntoSegments('\u{1F600} rash', [{ quote: 'rash', start: 2, end: 6, fieldId: 'a', quoteIndex: 0 }]);

    expect(marked.find((part) => part.spans.length > 0)?.text).toBe('rash');
  });

  it('does not highlight a quote that is not at its position', () => {
    expect(matchesDocument('a rash today', { quote: 'fever', start: 2, end: 6 })).toBe(false);
  });
});
