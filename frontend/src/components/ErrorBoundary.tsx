import { Component } from 'react';
import type { ReactNode } from 'react';
import { Message } from './states';

/** Catches any error thrown while drawing the screen, so the reviewer never sees a blank page. */
export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <div role="alert">
        <Message icon="!" title="Something went wrong">
          <p>The screen could not be shown. Saved review decisions are not affected.</p>
          <button type="button" className="button" onClick={() => window.location.reload()}>Reload</button>
        </Message>
      </div>
    );
  }
}
