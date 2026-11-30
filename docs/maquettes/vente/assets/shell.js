/* Coquille commune des maquettes Ventes : colonne des modules, en-tête, menu du module, bandeau « simuler le profil ».
   Chaque page déclare <body data-page="…" data-crumb="…"> et son contenu dans <div id="page">.
   Les blocs propres à un profil portent data-only="GES CR CAI SEC". Chiffres fictifs. */
(function () {
  var PROFILES = {
    GES: { label: 'Gestionnaire', name: 'Afi Mensah', initials: 'AM' },
    CR: { label: 'Chef de recouvrement', name: 'Yao Kpodar', initials: 'YK' },
    CAI: { label: 'Caissier', name: 'Essi Lawson', initials: 'EL' },
    SEC: { label: 'Secrétaire', name: 'Ama Dossou', initials: 'AD' }
  };
  var RAIL = [
    ['home', 'Accueil', 'Accueil', ['GES', 'CR', 'CAI', 'SEC']],
    ['receipt_long', 'Ventes', 'Ventes & Recouvrement', ['GES', 'CR', 'CAI', 'SEC'], true],
    ['savings', 'Tontine', 'Tontine', ['GES', 'CR', 'SEC']],
    ['groups', 'Clients', 'Clients & Services en ligne', ['GES', 'CR', 'SEC']],
    ['inventory_2', 'Stock', 'Stock & Logistique', ['GES']],
    ['account_balance_wallet', 'Finance', 'Finance & Caisse', ['GES', 'CAI', 'SEC']],
    ['apartment', 'Équipe', 'Organisation & Équipe', ['GES']],
    ['monitoring', 'Pilotage', 'Pilotage & Rapports', ['GES', 'CR']]
  ];
  // [id, libellé, icône, fichier, profils, badge, badge orange]
  var MENU = [
    ['', [['dashboard', 'Vue d’ensemble', 'dashboard', '01-tableau-de-bord.html', 'GES CR CAI SEC']]],
    ['Ventes', [
      ['ventes', 'Liste des ventes', 'receipt_long', '02-ventes.html', 'GES CR SEC'],
      ['nouvelle', 'Nouvelle vente à crédit', 'add_card', '04-nouvelle-vente.html', 'GES SEC'],
      ['distribution', 'Suivi de la distribution', 'local_mall', '13-distribution.html', 'GES CR', '7', true],
      ['commandes', 'Commandes', 'shopping_basket', '07-commandes.html', 'GES SEC', '9'],
      ['articles', 'Articles vendus', 'category', '#', 'GES']
    ]],
    ['Caisse', [
      ['caisse', 'Point de vente', 'point_of_sale', '05-caisse.html', 'GES CAI SEC'],
      ['sessions', 'Sessions de caisse', 'lock_clock', '06-sessions-caisse.html', 'GES CAI', '3', true]
    ]],
    ['À traiter', [
      ['traiter', 'Remises, annulations, litiges', 'inbox', '08-a-traiter.html', 'GES', '14', true]
    ]],
    ['Recouvrement', [
      ['portefeuille', 'Portefeuille et balance âgée', 'stacked_bar_chart', '09-portefeuille.html', 'GES CR'],
      ['retards', 'Retards et relances', 'schedule', '10-retards.html', 'GES CR', '186', true],
      ['recouvrements', 'Recouvrements', 'payments', '#', 'GES CR'],
      ['carnet', 'Écarts de carnet', 'rule', '#', 'GES CR', '4'],
      ['dettes', 'Dettes', 'request_quote', '#', 'GES'],
      ['transferts', 'Transfert ventes', 'swap_horiz', '#', 'GES CR'],
      ['ancien', 'Ancien portefeuille', 'history', '#', 'GES CR']
    ]],
    ['Contrôle', [
      ['cloture', 'Clôture du jour', 'event_available', '11-cloture.html', 'GES']
    ]],
    ['Réglages', [
      ['parametres', 'Paramètres des ventes', 'settings', '12-parametres.html', 'GES']
    ]]
  ];

  function readProfile() {
    var q = (location.search.match(/[?&]profil=(GES|CR|CAI|SEC)/) || [])[1];
    if (q) { try { localStorage.setItem('ely-maquette-vente-profil', q); } catch (e) {} return q; }
    try { var s = localStorage.getItem('ely-maquette-vente-profil'); if (PROFILES[s]) return s; } catch (e) {}
    return document.body.dataset.profile || 'GES';
  }
  var P = readProfile();
  var page = document.body.dataset.page || '';
  var crumb = document.body.dataset.crumb || '';
  var esc = function (s) { return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); };

  var rail = '<nav class="rail" aria-label="Modules"><div class="logo" aria-label="Logo de l’entreprise">E</div>' +
    RAIL.filter(function (r) { return r[3].indexOf(P) >= 0; }).map(function (r) {
      return '<a class="rail-item' + (r[4] ? ' active' : '') + '" href="' + (r[4] ? '01-tableau-de-bord.html' : '#') + '" title="' + esc(r[2]) + '"><span class="ms" aria-hidden="true">' + r[0] + '</span><span>' + esc(r[1]) + '</span></a>';
    }).join('') +
    '<div class="rail-bottom"><a class="rail-item" href="#" title="Elykia IA"><span class="ms" aria-hidden="true">auto_awesome</span><span>Elykia IA</span></a>' +
    '<a class="rail-item" href="#" title="Guide d’utilisation"><span class="ms" aria-hidden="true">help</span><span>Guide</span></a></div></nav>';

  var sim = '<div class="simbar"><span>Maquette — simuler le profil :</span>' +
    Object.keys(PROFILES).map(function (k) {
      return '<button type="button" class="chip' + (k === P ? ' on' : '') + '" data-profil="' + k + '">' + PROFILES[k].label + '</button>';
    }).join('') + '<a href="index.html" style="margin-left:auto;font-size:12px;font-weight:600">Sommaire des maquettes</a></div>';

  var u = PROFILES[P];
  var top = '<header class="topbar"><nav class="crumbs" aria-label="Fil d’Ariane">' +
    '<a href="#"><span class="ms s16" aria-hidden="true">home</span> Accueil</a><span class="ms s16" aria-hidden="true">chevron_right</span>' +
    (crumb ? '<a href="01-tableau-de-bord.html">Ventes &amp; Recouvrement</a><span class="ms s16" aria-hidden="true">chevron_right</span><b>' + esc(crumb) + '</b>' : '<b>Ventes &amp; Recouvrement</b>') +
    '</nav><div class="top-actions">' +
    '<button type="button" class="btn btn-ghost"><span class="ms s18" aria-hidden="true">apartment</span>' + (P === 'GES' ? 'Toutes les agences' : 'Agence Lomé Centre') + '<span class="ms s18" aria-hidden="true">expand_more</span></button>' +
    '<button type="button" class="icon-btn" aria-label="Notifications"><span class="ms" aria-hidden="true">notifications</span><span class="dot">5</span></button>' +
    '<div class="user"><span class="avatar">' + u.initials + '</span><span><strong>' + u.name + '</strong><small>' + u.label + '</small></span></div>' +
    '</div></header>';

  var sub = '<aside class="subnav" aria-label="Menu du module Ventes et Recouvrement"><div class="subnav-head"><span class="surtitle">Menu du module</span>' +
    '<span class="subnav-title"><span class="ms" aria-hidden="true">receipt_long</span>Ventes &amp; Recouvrement</span></div>' +
    MENU.map(function (sec) {
      var items = sec[1].filter(function (i) { return i[4].split(' ').indexOf(P) >= 0; });
      if (!items.length) return '';
      return '<div>' + (sec[0] ? '<span class="nav-cap">' + esc(sec[0]) + '</span>' : '') + items.map(function (i) {
        var on = i[0] === page;
        return '<a class="nav-item' + (on ? ' active' : '') + '" href="' + i[3] + '"' + (on ? ' aria-current="page"' : '') + '><span class="ms" aria-hidden="true">' + i[2] + '</span>' + esc(i[1]) +
          (i[5] ? '<span class="badge' + (i[6] ? ' warn' : '') + '">' + i[5] + '</span>' : '') + '</a>';
      }).join('') + '</div>';
    }).join('') + '</aside>';

  var content = document.getElementById('page');
  var shell = document.createElement('div');
  shell.className = 'shell';
  shell.innerHTML = rail + '<main class="content">' + sim + top + '</main>' + sub;
  document.body.insertBefore(shell, content);
  shell.querySelector('main').appendChild(content);

  Array.prototype.forEach.call(document.querySelectorAll('[data-only]'), function (el) {
    if (el.getAttribute('data-only').split(' ').indexOf(P) >= 0) el.classList.add('vis');
  });
  Array.prototype.forEach.call(document.querySelectorAll('[data-profil]'), function (b) {
    b.addEventListener('click', function () {
      try { localStorage.setItem('ely-maquette-vente-profil', b.dataset.profil); } catch (e) {}
      location.search = '?profil=' + b.dataset.profil;
    });
  });

  // ely-paginator : <div class="table-wrap" data-paged="348" data-size="20"> → pied « 1–20 sur 348 » (pagination serveur)
  Array.prototype.forEach.call(document.querySelectorAll('[data-paged]'), function (wrap) {
    var total = parseInt(wrap.dataset.paged, 10) || 0;
    var size = parseInt(wrap.dataset.size || '20', 10);
    var pages = Math.max(1, Math.ceil(total / size));
    var shown = Math.min(size, total);
    var fmt = function (n) { return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' '); };
    var nums = [];
    for (var i = 1; i <= pages; i++) {
      if (i <= 3 || i === pages) nums.push(i);
      else if (nums[nums.length - 1] !== '…') nums.push('…');
    }
    var html = '<span class="range"><b>1–' + shown + '</b> sur <b>' + fmt(total) + '</b></span>' +
      '<span class="size">Lignes par page <select aria-label="Lignes par page">' + [20, 50, 100].map(function (s) {
        return '<option' + (s === size ? ' selected' : '') + '>' + s + '</option>';
      }).join('') + '</select></span>' +
      '<span class="pages"><button type="button" class="pg" disabled aria-label="Page précédente">‹</button>' +
      nums.map(function (n) { return n === '…' ? '<span class="gap">…</span>' : '<button type="button" class="pg' + (n === 1 ? ' on' : '') + '">' + n + '</button>'; }).join('') +
      '<button type="button" class="pg"' + (pages === 1 ? ' disabled' : '') + ' aria-label="Page suivante">›</button></span>';
    var footer = document.createElement('div');
    footer.className = 'pager';
    footer.setAttribute('role', 'navigation');
    footer.setAttribute('aria-label', 'Pagination');
    footer.innerHTML = html;
    if (wrap.hasAttribute('data-pane')) wrap.appendChild(footer);
    else wrap.parentNode.insertBefore(footer, wrap.nextSibling);
  });

  // Onglets simples : <div data-tabs> <button data-tab="x"> … <section data-pane="x">
  Array.prototype.forEach.call(document.querySelectorAll('[data-tabs]'), function (group) {
    var btns = group.querySelectorAll('[data-tab]');
    var scope = group.closest('[data-tab-scope]') || document;
    function show(id) {
      Array.prototype.forEach.call(btns, function (b) { b.classList.toggle('on', b.dataset.tab === id); });
      Array.prototype.forEach.call(scope.querySelectorAll('[data-pane]'), function (p) { p.style.display = p.dataset.pane === id ? '' : 'none'; });
    }
    Array.prototype.forEach.call(btns, function (b) { b.addEventListener('click', function () { show(b.dataset.tab); }); });
    var initial = (location.hash || '').slice(1);
    show(group.querySelector('[data-tab="' + initial + '"]') ? initial : btns[0].dataset.tab);
  });
})();
