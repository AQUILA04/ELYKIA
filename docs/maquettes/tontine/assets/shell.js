/* Coquille commune des maquettes Tontine : colonne des modules, en-tête, menu du module, bandeau « simuler le profil ».
   Chaque page déclare <body data-page="…" data-crumb="…"> et son contenu dans <div id="page">.
   Les blocs propres à un profil portent data-only="GES SEC CR SEC MAG ADM". Chiffres fictifs. */
(function () {
  var PROFILES = {
    GES: { label: 'Gestionnaire', name: 'Afi Mensah', initials: 'AM' },
    CR: { label: 'Chef de recouvrement', name: 'Kodjo Amegah', initials: 'KA' },
    SEC: { label: 'Secrétaire', name: 'Ama Dossou', initials: 'AD' },
    MAG: { label: 'Magasinier', name: 'Yao Gbadoé', initials: 'YG' },
    ADM: { label: 'Administrateur', name: 'Komla Agbeko', initials: 'KA' }
  };
  var RAIL = [
    ['home', 'Accueil', 'Accueil', ['GES', 'CR', 'SEC', 'MAG', 'ADM']],
    ['receipt_long', 'Ventes', 'Ventes & Recouvrement', ['GES', 'CR', 'SEC', 'ADM']],
    ['savings', 'Tontine', 'Tontine', ['GES', 'CR', 'SEC', 'MAG', 'ADM'], true],
    ['groups', 'Clients', 'Clients & Services en ligne', ['GES', 'SEC', 'ADM']],
    ['inventory_2', 'Stock', 'Stock & Logistique', ['GES', 'MAG', 'ADM']],
    ['account_balance_wallet', 'Finance', 'Finance & Caisse', ['GES', 'SEC', 'ADM']],
    ['apartment', 'Équipe', 'Organisation & Équipe', ['GES', 'ADM']],
    ['monitoring', 'Pilotage', 'Pilotage & Rapports', ['GES', 'ADM']]
  ];
  // [id, libellé, icône, fichier, profils, badge, badge orange]
  var MENU = [
    ['', [['dashboard', 'Vue d’ensemble', 'dashboard', '01-tableau-de-bord.html', 'GES CR SEC MAG ADM']]],
    ['Sessions & membres', [
      ['sessions', 'Sessions', 'event_repeat', '02-sessions.html', 'GES CR SEC ADM'],
      ['membres', 'Membres', 'groups', '03-membres.html', 'GES CR SEC ADM'],
      ['adhesion', 'Nouvelle adhésion', 'person_add', '05-adhesion.html', 'GES CR SEC']
    ]],
    ['Cotisations', [
      ['collectes', 'Collectes', 'savings', '06-collectes.html', 'GES CR SEC ADM'],
      ['saisie', 'Saisir une collecte', 'add_card', '07-saisie-collecte.html', 'GES CR SEC'],
      ['carnets', 'Contrôle de carnet', 'fact_check', '08-carnets.html', 'GES CR'],
      ['part', 'Part société', 'percent', '09-part-societe.html', 'GES CR ADM', '3', true]
    ]],
    ['Commandes & remises', [
      ['commandes', 'Commandes', 'shopping_bag', '10-commandes.html', 'GES CR SEC ADM', '12', true],
      ['remises', 'Remises', 'local_shipping', '11-remises.html', 'GES SEC MAG ADM'],
      ['stock', 'Stock tontine', 'inventory_2', '12-stock-tontine.html', 'GES MAG ADM']
    ]],
    ['À traiter', [
      ['atraiter', 'Demandes et rejets', 'inbox', '13-a-traiter.html', 'GES CR SEC ADM', '4', true]
    ]],
    ['Contrôle', [
      ['cloture', 'Clôture de session', 'event_available', '14-cloture-session.html', 'GES CR ADM']
    ]],
    ['Réglages', [
      ['parametres', 'Paramètres', 'settings', '15-parametres.html', 'GES ADM'],
      ['outils', 'Outils d’administration', 'build', '16-outils.html', 'ADM']
    ]]
  ];

  function readProfile() {
    var q = (location.search.match(/[?&]profil=(GES|CR|SEC|MAG|ADM)/) || [])[1];
    if (q) { try { localStorage.setItem('ely-maquette-tontine-profil', q); } catch (e) {} return q; }
    try { var s = localStorage.getItem('ely-maquette-tontine-profil'); if (PROFILES[s]) return s; } catch (e) {}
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

  // Périmètre : profils GLOBAL (gestionnaire, administrateur) = toutes les agences ; TERRAIN (secrétaire, caissier) = agence du compte
  var GLOBAL = P === 'GES' || P === 'ADM';
  var u = PROFILES[P];
  var top = '<header class="topbar"><nav class="crumbs" aria-label="Fil d’Ariane">' +
    '<a href="#"><span class="ms s16" aria-hidden="true">home</span> Accueil</a><span class="ms s16" aria-hidden="true">chevron_right</span>' +
    (crumb ? '<a href="01-tableau-de-bord.html">Tontine</a><span class="ms s16" aria-hidden="true">chevron_right</span><b>' + esc(crumb) + '</b>' : '<b>Tontine</b>') +
    '</nav><div class="top-actions">' +
    (GLOBAL ? '<button type="button" class="btn btn-ghost" title="Profil GLOBAL : choix de l’agence"><span class="ms s18" aria-hidden="true">apartment</span>Toutes les agences<span class="ms s18" aria-hidden="true">expand_more</span></button>'
      : '<span class="scope" title="Profil TERRAIN : agence imposée par le compte"><span class="ms s18" aria-hidden="true">lock</span>Agence Lomé Centre</span>') +
    '<button type="button" class="icon-btn" aria-label="Notifications"><span class="ms" aria-hidden="true">notifications</span><span class="dot">5</span></button>' +
    '<div class="user"><span class="avatar">' + u.initials + '</span><span><strong>' + u.name + '</strong><small>' + u.label + '</small></span></div>' +
    '</div></header>';

  var sub = '<aside class="subnav" aria-label="Menu du module Tontine"><div class="subnav-head"><span class="surtitle">Menu du module</span>' +
    '<span class="subnav-title"><span class="ms" aria-hidden="true">savings</span>Tontine</span></div>' +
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
  // Écran hors du périmètre du profil : le serveur refuse, l'écran l'explique (ely-empty-state)
  var entry = null;
  MENU.forEach(function (sec) { sec[1].forEach(function (i) { if (i[0] === page) entry = i; }); });
  if (entry && entry[4].split(' ').indexOf(P) < 0) {
    content.innerHTML = '<section class="card pad" style="display:flex;flex-direction:column;align-items:center;gap:10px;padding:48px 20px;text-align:center">' +
      '<span class="ms" style="font-size:40px;color:var(--ely-text-subtle)" aria-hidden="true">lock</span><h2>Cet écran n’est pas dans votre périmètre</h2>' +
      '<p class="muted" style="margin:0;max-width:520px">Profil ' + esc(PROFILES[P].label) + ' : il vous manque la permission nécessaire. Le serveur refuse aussi la lecture des données, pas seulement l’écran.</p>' +
      '<a class="btn btn-primary" href="01-tableau-de-bord.html">Vue d’ensemble</a></section>';
  }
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
      try { localStorage.setItem('ely-maquette-tontine-profil', b.dataset.profil); } catch (e) {}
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

  // Onglets simples : <div data-tabs> <button data-tab="x"> … <section data-pane="x"> (un data-pane vide marque seulement un tableau paginé dans un onglet)
  Array.prototype.forEach.call(document.querySelectorAll('[data-tabs]'), function (group) {
    var btns = group.querySelectorAll('[data-tab]');
    var scope = group.closest('[data-tab-scope]') || document;
    function show(id) {
      Array.prototype.forEach.call(btns, function (b) { b.classList.toggle('on', b.dataset.tab === id); });
      Array.prototype.forEach.call(scope.querySelectorAll('[data-pane]'), function (p) { if (p.dataset.pane) p.style.display = p.dataset.pane === id ? '' : 'none'; });
    }
    Array.prototype.forEach.call(btns, function (b) { b.addEventListener('click', function () { show(b.dataset.tab); }); });
    var initial = (location.hash || '').slice(1);
    show(group.querySelector('[data-tab="' + initial + '"]') ? initial : btns[0].dataset.tab);
  });
})();
