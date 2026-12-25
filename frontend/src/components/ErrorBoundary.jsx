import { Component } from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';

export default class ErrorBoundary extends Component {
  constructor(props) {
    super(props);

    this.state = {
      hasError: false,
    };
  }

  static getDerivedStateFromError() {
    return {
      hasError: true,
    };
  }

  render() {
    if (this.state.hasError) {
      return (
        <section
          className="app-error-recovery"
          role="alert"
        >
          <div className="app-error-card">
            <AlertTriangle size={40} />

            <h2>Unable to load this page</h2>

            <p>
              A temporary application or network error occurred.
              Please reload the page and try again.
            </p>

            <button
              type="button"
              className="app-error-reload"
              onClick={() => window.location.reload()}
            >
              <RefreshCw size={17} />
              Reload page
            </button>

            <small>
              You may need to sign in again after reloading.
            </small>
          </div>
        </section>
      );
    }

    return this.props.children;
  }
}
