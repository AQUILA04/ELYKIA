/**
 * Styles communs des écrans v2 du stock (réception, demandes, préparation, retours, transferts,
 * tableau de bord). Uniquement des jetons `--ely-*` : aucune couleur en dur.
 */
export const STOCK_V2_PAGE_STYLES = `
  .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
  .stock-v2-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
  .stock-v2-kpis { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
  .stock-v2-row-actions { display: flex; gap: 6px; flex-wrap: wrap; }
  .stock-v2-filters { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
  .stock-v2-filter {
    padding: 6px 12px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm);
    background: var(--ely-surface-card); color: var(--ely-text-muted); font-size: 12px; font-weight: 600; cursor: pointer;
  }
  .stock-v2-filter--active { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
  .stock-v2-filter .stock-v2-count { margin-left: 6px; font-family: var(--ely-font-mono); opacity: .8; }
  .stock-v2-card {
    border: 1px solid var(--ely-border); border-radius: var(--ely-radius-md, 8px); background: var(--ely-surface-card);
    padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .stock-v2-card h3 { margin: 0; font-size: 14px; color: var(--ely-color-primary); }
  .stock-v2-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 12px; }
  .stock-v2-form label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
  .stock-v2-input, .stock-v2-select {
    padding: 7px 9px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
    font-size: 13px; background: var(--ely-surface-card); color: var(--ely-text);
  }
  .stock-v2-qty {
    width: 80px; padding: 5px 7px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
    font-family: var(--ely-font-mono); font-size: 12px; text-align: right;
  }
  .stock-v2-text {
    min-width: 160px; padding: 5px 7px; border: 1px solid var(--ely-border-strong);
    border-radius: var(--ely-radius-sm); font-size: 12px;
  }
  .stock-v2-muted { color: var(--ely-text-muted); font-size: 12px; }
  .stock-v2-gap { color: var(--ely-color-warn, var(--ely-text)); font-weight: 700; }
  .stock-v2-footer { display: flex; justify-content: flex-end; gap: 8px; }
  .ely-btn {
    padding: 7px 14px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
    border: 1px solid var(--ely-border-strong); background: var(--ely-surface-card); color: var(--ely-text);
  }
  .ely-btn:disabled { opacity: .55; cursor: not-allowed; }
  .ely-btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
  .ely-btn--sm { padding: 4px 10px; font-size: 11px; }
  @media (max-width: 900px) { .stock-v2-kpis { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
`;
