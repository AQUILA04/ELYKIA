export const SALE_PAGE_STYLES = `
  .sale-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
  .sale-kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 14px; }
  .sale-card {
    border: 1px solid var(--ely-border); border-radius: var(--ely-radius-md); background: var(--ely-surface-card);
    padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .sale-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
  .sale-form label, .sale-field {
    display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted);
  }
  .sale-input {
    padding: 7px 9px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
    font-size: 13px; background: var(--ely-surface-card); color: var(--ely-text);
  }
  .sale-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
  .sale-btn {
    padding: 8px 14px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border);
    background: var(--ely-surface-card); color: var(--ely-text); font-weight: 600; cursor: pointer;
  }
  .sale-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
  .sale-btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .sale-num { text-align: right; font-variant-numeric: tabular-nums; font-weight: 700; }
  .sale-muted { color: var(--ely-text-muted); font-size: 12px; }
  .sale-code { font-family: var(--ely-font-mono); color: var(--ely-text-muted); font-size: 12px; }
  .sale-row { display: flex; justify-content: space-between; gap: 12px; align-items: center; }
`;
