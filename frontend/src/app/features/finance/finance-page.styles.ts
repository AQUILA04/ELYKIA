export const FINANCE_PAGE_STYLES = `
  .finance-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
  .finance-kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 14px; }
  .finance-card {
    border: 1px solid var(--ely-border); border-radius: var(--ely-radius-md); background: var(--ely-surface-card);
    padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .finance-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
  .finance-field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
  .finance-input {
    padding: 7px 9px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
    font-size: 13px; background: var(--ely-surface-card); color: var(--ely-text);
  }
  .finance-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .finance-btn {
    padding: 8px 14px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border);
    background: var(--ely-surface-card); color: var(--ely-text); font-weight: 600; cursor: pointer; text-decoration: none;
  }
  .finance-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
  .finance-btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .finance-num { text-align: right; font-variant-numeric: tabular-nums; font-weight: 700; }
  .finance-muted { color: var(--ely-text-muted); font-size: 12px; }
  .finance-table { width: 100%; border-collapse: collapse; }
  .finance-table th, .finance-table td { padding: 8px 10px; border-bottom: 1px solid var(--ely-border); text-align: left; }
  .finance-table th { font-size: 11px; text-transform: uppercase; letter-spacing: .04em; color: var(--ely-text-muted); }
  .finance-denom { display: grid; grid-template-columns: 72px 1fr 88px 110px; gap: 10px; align-items: center; }
  .finance-denom img { width: 72px; height: 40px; object-fit: contain; }
  .finance-code { color: var(--ely-text-muted); font-size: 11px; }
`;
