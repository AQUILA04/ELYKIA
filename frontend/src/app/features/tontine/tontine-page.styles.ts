export const TONTINE_PAGE_STYLES = `
  .tontine-page {
    display: flex;
    flex-direction: column;
    gap: 16px;
    font-family: var(--ely-font-sans);
    color: var(--ely-text);
  }
  .tontine-kpis {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
    gap: 14px;
  }
  .tontine-card {
    border: 1px solid var(--ely-border);
    border-radius: var(--ely-radius-md);
    background: var(--ely-surface-card);
    padding: 16px;
    display: flex;
    flex-direction: column;
    gap: 12px;
  }
  .tontine-band {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 14px;
    padding: 12px 16px;
    border-radius: var(--ely-radius-md);
    border: 1px solid var(--ely-border);
    background: var(--ely-surface-page);
    font-size: 13px;
  }
  .tontine-band__spacer { margin-left: auto; }
  .tontine-split {
    display: grid;
    grid-template-columns: minmax(0, 2fr) minmax(280px, 1fr);
    gap: 16px;
  }
  @media (max-width: 960px) {
    .tontine-split { grid-template-columns: 1fr; }
  }
  .tontine-grid2 {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
    gap: 12px;
  }
  .tontine-grid3 {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
    gap: 14px;
  }
  .tontine-pipeline {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
    gap: 12px;
  }
  .tontine-pipe-col {
    border: 1px solid var(--ely-border);
    border-radius: var(--ely-radius-sm);
    background: var(--ely-surface-page);
    padding: 12px;
    display: flex;
    flex-direction: column;
    gap: 6px;
  }
  .tontine-pipe-col__head {
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-size: 12px;
    font-weight: 700;
    color: var(--ely-text-muted);
    text-transform: uppercase;
    letter-spacing: 0.03em;
  }
  .tontine-pipe-col__count {
    font-size: 22px;
    font-weight: 800;
    font-variant-numeric: tabular-nums;
    color: var(--ely-text);
  }
  .tontine-sec-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
  }
  .tontine-sec-head h2 {
    margin: 0;
    font-size: 15px;
    font-weight: 700;
  }
  .tontine-toolbar {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;
    align-items: center;
  }
  .tontine-field {
    display: flex;
    flex-direction: column;
    gap: 4px;
    font-size: 12px;
    font-weight: 600;
    color: var(--ely-text-muted);
  }
  .tontine-input {
    padding: 8px 10px;
    border: 1px solid var(--ely-border-strong);
    border-radius: var(--ely-radius-sm);
    font-size: 13px;
    background: var(--ely-surface-card);
    color: var(--ely-text);
    font-family: var(--ely-font-sans);
  }
  .tontine-actions {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
    align-items: center;
  }
  .tontine-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 8px 14px;
    border-radius: var(--ely-radius-sm);
    border: 1px solid var(--ely-border-strong);
    background: var(--ely-surface-card);
    color: var(--ely-text);
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    text-decoration: none;
    font-family: var(--ely-font-sans);
  }
  .tontine-btn:hover:not(:disabled) {
    background: var(--ely-surface-page);
  }
  .tontine-btn--primary {
    background: var(--ely-color-primary);
    border-color: var(--ely-color-primary);
    color: var(--ely-color-on-primary);
  }
  .tontine-btn--primary:hover:not(:disabled) {
    filter: brightness(1.06);
    background: var(--ely-color-primary);
  }
  .tontine-btn--danger {
    background: var(--ely-status-late);
    border-color: var(--ely-status-late);
    color: var(--ely-color-on-primary);
  }
  .tontine-btn--sm {
    padding: 5px 10px;
    font-size: 12px;
  }
  .tontine-btn:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }
  .tontine-table-wrap {
    width: 100%;
    overflow-x: auto;
  }
  .tontine-table {
    width: 100%;
    border-collapse: collapse;
    font-size: 13px;
  }
  .tontine-table th,
  .tontine-table td {
    padding: 9px 10px;
    border-bottom: 1px solid var(--ely-border);
    text-align: left;
    vertical-align: middle;
  }
  .tontine-table th {
    font-size: 11px;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--ely-text-muted);
    font-weight: 700;
  }
  .tontine-num {
    text-align: right;
    font-variant-numeric: tabular-nums;
    font-family: var(--ely-font-mono);
    font-weight: 600;
  }
  .tontine-mono {
    font-family: var(--ely-font-mono);
    font-variant-numeric: tabular-nums;
  }
  .tontine-muted {
    color: var(--ely-text-muted);
    font-size: 12px;
  }
  .tontine-link {
    color: var(--ely-color-primary);
    font-weight: 600;
    text-decoration: none;
  }
  .tontine-link:hover {
    text-decoration: underline;
  }
  .tontine-kv {
    display: flex;
    flex-direction: column;
    gap: 8px;
    margin: 0;
  }
  .tontine-kv__row {
    display: flex;
    justify-content: space-between;
    gap: 12px;
    padding-bottom: 6px;
    border-bottom: 1px dashed var(--ely-border);
    font-size: 13px;
  }
  .tontine-kv__row dt {
    color: var(--ely-text-muted);
    margin: 0;
  }
  .tontine-kv__row dd {
    margin: 0;
    font-weight: 700;
    font-family: var(--ely-font-mono);
    text-align: right;
  }
  .tontine-note {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    padding: 10px 12px;
    border-radius: var(--ely-radius-sm);
    border: 1px solid var(--ely-border);
    background: var(--ely-surface-page);
    font-size: 13px;
  }
  .tontine-check {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 10px 12px;
    border-radius: var(--ely-radius-sm);
    border: 1px solid var(--ely-border);
    background: var(--ely-surface-page);
    font-size: 13px;
  }
  .tontine-check__title { font-weight: 700; display: block; }
  .tontine-check__detail { font-size: 12px; color: var(--ely-text-muted); }
`;
