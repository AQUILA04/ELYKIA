(function () {
  'use strict';

  var apiBase = String(window.ELYKIA_API_BASE || '').replace(/\/+$/, '');
  if (!/^https?:\/\/[^\s'"<>]+$/.test(apiBase)) {
    console.error('Charte entreprise : ELYKIA_API_BASE est absent ou invalide.');
    return;
  }

  var brandingUrl = apiBase + '/api/public/company/branding';

  function applyName(name) {
    if (!name) {
      return;
    }
    document.querySelectorAll('.nav__logo-text, .footer__brand strong').forEach(function (el) {
      el.textContent = name;
    });
    document.querySelectorAll('[data-company-name]').forEach(function (el) {
      el.textContent = name;
    });
    if (document.title) {
      var parts = document.title.split('—');
      document.title = parts.length > 1 ? name + ' —' + parts.slice(1).join('—') : name;
    }
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var nodes = [];
    while (walker.nextNode()) {
      nodes.push(walker.currentNode);
    }
    var previous = String(window.ELYKIA_COMPANY_NAME || 'Aménouvévé-Yaveh');
    nodes.forEach(function (node) {
      if (!node.nodeValue) {
        return;
      }
      if (node.nodeValue.includes(previous) && previous !== name) {
        node.nodeValue = node.nodeValue.split(previous).join(name);
      }
      if (node.nodeValue.includes('Aménouvévé-Yaveh') && name !== 'Aménouvévé-Yaveh') {
        node.nodeValue = node.nodeValue.split('Aménouvévé-Yaveh').join(name);
      }
    });
    window.ELYKIA_COMPANY_NAME = name;
    document.documentElement.setAttribute('data-company-name', name);
    document.documentElement.setAttribute('data-branding-source', 'api');
  }

  function applyTagline(tagline) {
    if (!tagline) {
      return;
    }
    var sub = document.querySelector('.nav__logo-sub');
    if (sub) {
      sub.textContent = tagline;
    }
  }

  function applyLogo(branding) {
    if (!branding || !branding.hasLogo || !branding.logoUrl) {
      return;
    }
    var logoPath = String(branding.logoUrl);
    var logoUrl = logoPath.indexOf('http') === 0 ? logoPath : apiBase + (logoPath.charAt(0) === '/' ? logoPath : '/' + logoPath);
    document.querySelectorAll('.nav__brand, .footer__brand').forEach(function (brand) {
      var mark = brand.querySelector('.nav__mark');
      if (!mark) {
        return;
      }
      var img = document.createElement('img');
      img.src = logoUrl;
      img.alt = branding.companyName || '';
      img.className = 'nav__mark nav__mark--logo';
      img.width = 36;
      img.height = 36;
      mark.replaceWith(img);
    });
  }

  function applyColors(branding) {
    if (!branding) {
      return;
    }
    var root = document.documentElement;
    if (branding.primaryColor) {
      root.style.setProperty('--primary', branding.primaryColor);
    }
    if (branding.secondaryColor) {
      root.style.setProperty('--primary-container', branding.secondaryColor);
    }
    if (branding.accentColor) {
      root.style.setProperty('--yellow', branding.accentColor);
    }
    if (branding.backgroundColor) {
      root.style.setProperty('--surface', branding.backgroundColor);
    }
  }

  fetch(brandingUrl, { headers: { Accept: 'application/json' } })
    .then(function (response) {
      if (!response.ok) {
        throw new Error('HTTP ' + response.status);
      }
      return response.json();
    })
    .then(function (branding) {
      if (!branding || !branding.companyName) {
        throw new Error('Réponse de charte sans nom d\'entreprise.');
      }
      applyName(String(branding.companyName).trim());
      applyTagline(branding.tagline ? String(branding.tagline).trim() : '');
      applyLogo(branding);
      applyColors(branding);
    })
    .catch(function (error) {
      document.documentElement.setAttribute('data-branding-source', 'fallback');
      console.error('Charte entreprise : lecture de /api/public/company/branding impossible.', error);
    });
})();
