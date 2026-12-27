import { useEffect, useRef, useState } from 'react';
import { FileText, Plus, UploadCloud } from 'lucide-react';

const STAGES = [
  ['Validating document', 'Validating'],
  ['Extracting text & pages', 'Extracting'],
  ['Indexing evidence', 'Indexing'],
  ['Running coding checks', 'Analyzing'],
  ['Ready for coder review', 'Ready for review'],
];

export default function DocumentsPage({ claims, batches, setBatches, setToast }) {
  const [encounter, setEncounter] = useState(() => (claims[0] ? `${claims[0].id} · ${claims[0].patient}` : 'ENC-2026-001 · Maya R.'));
  const [selectedFiles, setSelectedFiles] = useState([]);
  const fileInputRef = useRef(null);
  const timersRef = useRef([]);

  useEffect(() => {
    if (claims.length && !claims.some(c => `${c.id} · ${c.patient}` === encounter)) {
      setEncounter(`${claims[0].id} · ${claims[0].patient}`);
    }
  }, [claims]);

  useEffect(() => () => timersRef.current.forEach(clearInterval), []);

  function onFileChange(e) {
    setSelectedFiles(Array.from(e.target.files || []));
  }

  function startBatch() {
    if (!selectedFiles.length) {
      setToast('Select at least one document to create a batch.');
      fileInputRef.current?.focus();
      return;
    }
    const batchId = 'BATCH-' + crypto.randomUUID().replaceAll('-', '').slice(0, 6).toUpperCase();
    const correlation = crypto.randomUUID().slice(0, 8);
    const files = selectedFiles.map(f => ({
      name: f.name,
      stage: 'Queued for processing',
      status: 'Queued',
    }));
    const newBatch = { id: batchId, correlation, encounter, files };
    setBatches(prev => [newBatch, ...prev]);
    setSelectedFiles([]);
    if (fileInputRef.current) fileInputRef.current.value = '';
    setToast('Batch created. Files queued in the workspace demo.');

    let step = 0;
    const timer = setInterval(() => {
      if (step >= STAGES.length) {
        clearInterval(timer);
        return;
      }
      const [stage, status] = STAGES[step];
      setBatches(prev =>
        prev.map(b =>
          b.id === batchId
            ? { ...b, files: b.files.map(f => ({ ...f, stage, status })) }
            : b
        )
      );
      step += 1;
      if (step >= STAGES.length) clearInterval(timer);
    }, 1100);
    timersRef.current.push(timer);
  }

  const allFiles = batches.flatMap(b => b.files);
  const inProgress = allFiles.filter(f => !['Ready for review', 'Failed'].includes(f.status)).length;
  const ready = allFiles.filter(f => f.status === 'Ready for review').length;

  return (
    <div className="content">
      <div className="welcome">
        <div>
          <div className="eyebrow">DOCUMENT INTAKE / ASYNC PROCESSING</div>
          <h1>Documents &amp; batches</h1>
          <p>Upload finalized encounter documentation and follow each file through analysis.</p>
        </div>
        <button className="proto-btn-primary" onClick={() => document.getElementById('batch-form')?.scrollIntoView({ behavior: 'smooth' })}>
          <Plus size={15} /> New batch
        </button>
      </div>

      <section className="stats">
        <div className="stat"><div className="stat-icon blue"><UploadCloud size={18} /></div><div className="stat-label">Files in progress</div><strong>{inProgress}</strong><div className="stat-foot">Across active batches</div></div>
        <div className="stat"><div className="stat-icon green"><FileText size={18} /></div><div className="stat-label">Ready for review</div><strong>{ready}</strong><div className="stat-foot">Evidence attached</div></div>
        <div className="stat"><div className="stat-icon orange"><FileText size={18} /></div><div className="stat-label">Recent batches</div><strong>{batches.length}</strong><div className="stat-foot">Current session</div></div>
        <div className="stat"><div className="stat-icon purple"><UploadCloud size={18} /></div><div className="stat-label">Processing model</div><strong style={{ fontSize: 16 }}>Async jobs</strong><div className="stat-foot">Status survives navigation</div></div>
      </section>

      <section className="queue-card doc-card" id="batch-form">
        <div className="queue-head">
          <div>
            <div className="section-title">Start a document batch</div>
            <p>One encounter per batch keeps evidence and claim context clear.</p>
          </div>
          <span className="sim-badge">SIMULATED</span>
        </div>
        <div className="doc-form-grid">
          <label className="doc-field">
            Encounter
            <select value={encounter} onChange={e => setEncounter(e.target.value)}>
              {claims.map(c => (
                <option key={c.id} value={`${c.id} · ${c.patient}`}>
                  {c.id} · {c.patient} ({c.payer})
                </option>
              ))}
            </select>
          </label>
          <label className="doc-field">
            Clinical documents
            <input ref={fileInputRef} type="file" multiple accept=".pdf,.txt,.docx,.png,.jpg,.jpeg" onChange={onFileChange} />
          </label>
        </div>
        <div className="doc-hint">PDF, DOCX, TXT, PNG, JPG · Demo only: file names are tracked locally; no file bytes leave your browser.</div>
        <div className="doc-preflight">
          {selectedFiles.length ? (
            <>
              <strong>{selectedFiles.length} file(s) selected</strong>
              {selectedFiles.map((f, i) => (
                <div className="doc-preflight-row" key={i}>
                  <FileText size={13} /> <span>{f.name}</span> <small>· {(f.size / 1024).toFixed(0)} KB</small>
                </div>
              ))}
            </>
          ) : (
            'Choose one or more files to see the preflight list.'
          )}
        </div>
        <div className="doc-actions">
          <button className="proto-btn-primary" onClick={startBatch}>Create batch &amp; start processing →</button>
          <span className="doc-hint-inline">You can switch back to the queue while jobs run.</span>
        </div>
      </section>

      <section className="queue-card" style={{ marginTop: 16 }}>
        <div className="queue-head">
          <div>
            <div className="section-title">Recent batches</div>
            <p>Per-document status · mock async processing</p>
          </div>
        </div>
        {batches.length ? (
          batches.map(batch => {
            const done = batch.files.every(f => f.status === 'Ready for review');
            return (
              <div className="batch-item" key={batch.id}>
                <div className="batch-head">
                  <div>
                    <strong>{batch.id}</strong>
                    <div className="batch-meta">{batch.encounter} · Correlation {batch.correlation}</div>
                  </div>
                  <span className={`batch-pill ${done ? 'done' : 'running'}`}>{done ? 'Complete' : 'Processing'}</span>
                </div>
                {batch.files.map((f, i) => (
                  <div className="batch-file-row" key={i}>
                    <span className="batch-file-name"><FileText size={13} /> {f.name}</span>
                    <span className="batch-stage">{f.stage}</span>
                    <span className={`batch-pill ${f.status === 'Ready for review' ? 'done' : 'queued'}`}>{f.status}</span>
                  </div>
                ))}
              </div>
            );
          })
        ) : (
          <div className="batch-empty">No document batches yet. Start a batch above to see its per-file job timeline.</div>
        )}
      </section>
    </div>
  );
}
