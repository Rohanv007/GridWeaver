import { useState } from 'react';

function formatMegabytes(value) {
  const amount = Number(value);
  return `${amount > 0 ? '+' : ''}${amount.toFixed(2)} MB`;
}

function formatDuration(value) {
  return `${Number(value).toLocaleString()} ms`;
}

export default function BenchmarkModal() {
  const [isOpen, setIsOpen] = useState(false);
  const [isRunning, setIsRunning] = useState(false);
  const [error, setError] = useState('');
  const [results, setResults] = useState(null);

  async function runBenchmark() {
    setIsRunning(true);
    setError('');
    setResults(null);
    try {
      const response = await fetch('/api/benchmark/run?tasks=50000', { method: 'POST' });
      const body = await response.json();
      if (!response.ok) {
        throw new Error(body.error || `Benchmark failed with HTTP ${response.status}`);
      }
      if (!Array.isArray(body.results)) {
        throw new Error('The benchmark response did not contain result records.');
      }
      setResults(body.results);
    } catch (requestError) {
      setError(requestError.message || 'Unable to run the benchmark.');
    } finally {
      setIsRunning(false);
    }
  }

  const virtualResult = results?.find((result) => result.mode === 'VIRTUAL_THREADS');
  const platformResult = results?.find((result) => result.mode === 'PLATFORM_THREAD_POOL');
  const benchmarkResults = [
    { label: 'Virtual Threads', result: virtualResult },
    { label: 'Platform Thread Pool', result: platformResult },
  ];

  return (
    <>
      <button
        className="benchmark-launch"
        type="button"
        onClick={() => setIsOpen(true)}
      >
        RUN 50K BENCHMARK
      </button>
      {isOpen && (
        <div
          className="benchmark-backdrop"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !isRunning) setIsOpen(false);
          }}
        >
          <section
            className="benchmark-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="benchmark-title"
          >
            <header className="benchmark-modal__header">
              <div>
                <span className="event-log__eyebrow">CONCURRENCY COMPARISON</span>
                <h2 id="benchmark-title">50k Task Benchmark</h2>
                <p>Virtual threads vs. platform thread pool</p>
              </div>
              <button
                className="event-log__close"
                type="button"
                aria-label="Close benchmark"
                disabled={isRunning}
                onClick={() => setIsOpen(false)}
              >
                ×
              </button>
            </header>
            {!results && !error && (
              <p className="benchmark-modal__intro">
                Run 50,000 concurrent tasks and compare execution duration and JVM heap delta.
              </p>
            )}
            {error && <p className="benchmark-error" role="alert">{error}</p>}
            {results && (
              <div className="benchmark-results" aria-live="polite">
                {benchmarkResults.map(({ label, result }) => (
                  result && (
                    <article
                      className="benchmark-result"
                      key={result.mode}
                    >
                      <h3>{label}</h3>
                      <dl>
                        <div>
                          <dt>Duration</dt>
                          <dd>{formatDuration(result.durationMs)}</dd>
                        </div>
                        <div>
                          <dt>Heap delta</dt>
                          <dd>{formatMegabytes(result.heapDeltaMb)}</dd>
                        </div>
                      </dl>
                    </article>
                  )
                ))}
              </div>
            )}
            <footer className="benchmark-modal__footer">
              <button
                className="benchmark-run"
                type="button"
                disabled={isRunning}
                onClick={runBenchmark}
              >
                {isRunning ? 'RUNNING 50K TASKS…' : results || error ? 'RUN AGAIN' : 'RUN BENCHMARK'}
              </button>
            </footer>
          </section>
        </div>
      )}
    </>
  );
}
