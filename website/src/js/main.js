(function () {
  'use strict';

  var navToggle = document.getElementById('nav-toggle');
  var navClose = document.getElementById('nav-close');
  var navMenu = document.getElementById('nav-menu');
  var navOverlay = document.getElementById('nav-overlay');
  var navLinks = navMenu ? navMenu.querySelectorAll('.nav__link') : [];

  function openMenu() {
    if (!navMenu || !navOverlay || !navToggle) return;
    navMenu.classList.add('is-open');
    navOverlay.classList.add('is-open');
    navToggle.setAttribute('aria-expanded', 'true');
    document.body.style.overflow = 'hidden';
  }

  function closeMenu() {
    if (!navMenu || !navOverlay || !navToggle) return;
    navMenu.classList.remove('is-open');
    navOverlay.classList.remove('is-open');
    navToggle.setAttribute('aria-expanded', 'false');
    document.body.style.overflow = '';
  }

  if (navToggle) navToggle.addEventListener('click', openMenu);
  if (navClose) navClose.addEventListener('click', closeMenu);
  if (navOverlay) navOverlay.addEventListener('click', closeMenu);
  navLinks.forEach(function (link) {
    link.addEventListener('click', closeMenu);
  });

  var companyName = String(window.ELYKIA_COMPANY_NAME || '').trim();
  if (companyName && companyName !== 'Aménouvévé-Yaveh') {
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var nodes = [];
    while (walker.nextNode()) {
      nodes.push(walker.currentNode);
    }
    nodes.forEach(function (node) {
      if (node.nodeValue && node.nodeValue.includes('Aménouvévé-Yaveh')) {
        node.nodeValue = node.nodeValue.split('Aménouvévé-Yaveh').join(companyName);
      }
    });
    if (document.title.includes('Aménouvévé-Yaveh')) {
      document.title = document.title.split('Aménouvévé-Yaveh').join(companyName);
    }
  }

  var customerSpaceBase = String(window.ELYKIA_CUSTOMER_SPACE_URL || '').replace(/\/+$/, '');
  if (/^https?:\/\/[^\s'"<>]+$/.test(customerSpaceBase)) {
    document.querySelectorAll('[data-customer-space-path]').forEach(function (link) {
      link.setAttribute('href', customerSpaceBase + link.getAttribute('data-customer-space-path'));
    });
  }

  var sections = document.querySelectorAll('section[id]');
  var allNavLinks = document.querySelectorAll('.nav__link[href^="#"]');

  function updateActiveLink() {
    var scrollY = window.scrollY + 120;
    sections.forEach(function (section) {
      var top = section.offsetTop;
      var height = section.offsetHeight;
      var id = section.getAttribute('id');
      if (scrollY >= top && scrollY < top + height) {
        allNavLinks.forEach(function (link) {
          link.classList.toggle('nav__link--active', link.getAttribute('href') === '#' + id);
        });
      }
    });
  }
  window.addEventListener('scroll', updateActiveLink, { passive: true });

  document.querySelectorAll('a[href^="#"]').forEach(function (anchor) {
    anchor.addEventListener('click', function (e) {
      var href = this.getAttribute('href');
      if (href === '#') return;
      var target = document.querySelector(href);
      if (target) {
        e.preventDefault();
        target.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    });
  });

  function animateCounter(el, target, duration) {
    var start = performance.now();
    var isLarge = target >= 100;

    function update(now) {
      var elapsed = now - start;
      var progress = Math.min(elapsed / duration, 1);
      var eased = 1 - Math.pow(1 - progress, 3);
      var current = Math.round(eased * target);
      el.textContent = isLarge ? current.toLocaleString('fr-FR') : String(current);
      if (progress < 1) requestAnimationFrame(update);
      else el.textContent = isLarge ? target.toLocaleString('fr-FR') : String(target);
    }
    requestAnimationFrame(update);
  }

  function initCounters() {
    var statNumbers = document.querySelectorAll('.stat-number[data-target]');
    if (!statNumbers.length) return;

    if (!('IntersectionObserver' in window)) {
      statNumbers.forEach(function (el) {
        el.textContent = el.dataset.target;
      });
      return;
    }

    var obs = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          var target = parseInt(entry.target.dataset.target, 10);
          var duration = target >= 1000 ? 2000 : target >= 100 ? 1500 : 1000;
          animateCounter(entry.target, target, duration);
          obs.unobserve(entry.target);
        }
      });
    }, { threshold: 0.5 });

    statNumbers.forEach(function (el) { obs.observe(el); });
  }

  initCounters();

  var androidBtn = document.getElementById('android-download');
  var apiBase = String(window.ELYKIA_API_BASE || '').replace(/\/+$/, '');
  if (androidBtn && /^https?:\/\/[^\s'"<>]+$/.test(apiBase)) {
    androidBtn.href = apiBase + '/api/v1/customer/app/release/download';
  }
})();
