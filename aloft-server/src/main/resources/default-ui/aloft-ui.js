/*! Aloft OS UI v1.0.0 — Progressive Web Interactions (Theme, Radix DatePicker, Live Search, NavigationView, Tabs, Menus, RichTextArea, Segmented, NumberBox, Rating, Dialog, Sheet) */
(function () {
  var MONTHS = ['January','February','March','April','May','June','July','August','September','October','November','December'];
  var SHORT_MONTHS = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
  var WEEKDAYS = ['Su','Mo','Tu','We','Th','Fr','Sa'];

  function slugify(s) {
    return (s || '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
  }

  function pad2(n) { return n < 10 ? '0' + n : String(n); }

  function parseIsoDate(s) {
    if (!s) return null;
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s.trim());
    if (!m) return null;
    return { y: parseInt(m[1], 10), m: parseInt(m[2], 10) - 1, d: parseInt(m[3], 10) };
  }

  function formatDisplay(iso) {
    var p = parseIsoDate(iso);
    if (!p) return 'Select date...';
    return SHORT_MONTHS[p.m] + ' ' + p.d + ', ' + p.y;
  }

  function renderDatePicker(host, viewYear, viewMonth) {
    var panel = host.querySelector('[data-aloft-datepicker-panel]');
    var input = host.querySelector('[data-aloft-datepicker-value]');
    if (!panel || !input) return;

    var selected = parseIsoDate(input.value);
    var now = new Date();
    var todayIso = now.getFullYear() + '-' + pad2(now.getMonth() + 1) + '-' + pad2(now.getDate());
    var y = typeof viewYear === 'number' ? viewYear : (selected ? selected.y : now.getFullYear());
    var m = typeof viewMonth === 'number' ? viewMonth : (selected ? selected.m : now.getMonth());
    host.setAttribute('data-dp-year', String(y));
    host.setAttribute('data-dp-month', String(m));

    var firstDay = new Date(y, m, 1).getDay();
    var daysInMonth = new Date(y, m + 1, 0).getDate();
    var daysInPrev = new Date(y, m, 0).getDate();

    var html = '<div class="datepicker-head">'
      + '<button type="button" class="datepicker-nav" data-aloft-dp-nav="-1" aria-label="Previous month">&#8249;</button>'
      + '<span class="datepicker-title">' + MONTHS[m] + ' ' + y + '</span>'
      + '<button type="button" class="datepicker-nav" data-aloft-dp-nav="1" aria-label="Next month">&#8250;</button>'
      + '</div><div class="datepicker-weekdays">';
    for (var w = 0; w < 7; w++) html += '<span class="datepicker-weekday">' + WEEKDAYS[w] + '</span>';
    html += '</div><div class="datepicker-grid">';

    for (var i = 0; i < 42; i++) {
      var dayNum, cellY = y, cellM = m, out = false;
      if (i < firstDay) {
        dayNum = daysInPrev - firstDay + i + 1;
        cellM = m - 1; if (cellM < 0) { cellM = 11; cellY--; }
        out = true;
      } else if (i >= firstDay + daysInMonth) {
        dayNum = i - (firstDay + daysInMonth) + 1;
        cellM = m + 1; if (cellM > 11) { cellM = 0; cellY++; }
        out = true;
      } else {
        dayNum = i - firstDay + 1;
      }
      var iso = cellY + '-' + pad2(cellM + 1) + '-' + pad2(dayNum);
      var cls = 'datepicker-day';
      if (out) cls += ' datepicker-day-out';
      if (iso === todayIso) cls += ' datepicker-day-today';
      if (input.value === iso) cls += ' datepicker-day-selected';
      html += '<button type="button" class="' + cls + '" data-aloft-dp-day="' + iso + '">' + dayNum + '</button>';
    }

    html += '</div><div class="datepicker-footer">'
      + '<button type="button" class="btn btn-soft btn-xs" data-aloft-dp-today="true">Today</button>'
      + '<button type="button" class="btn btn-ghost btn-xs" data-aloft-dp-clear="true">Clear</button>'
      + '</div>';
    panel.innerHTML = html;
  }

  function applyDateSelection(host, iso) {
    var input = host.querySelector('[data-aloft-datepicker-value]');
    var lbl = host.querySelector('[data-aloft-datepicker-label]');
    if (input) {
      input.value = iso || '';
      input.dispatchEvent(new Event('input', { bubbles: true }));
      input.dispatchEvent(new Event('change', { bubbles: true }));
    }
    if (lbl) {
      lbl.textContent = formatDisplay(iso);
      lbl.className = iso ? 'datepicker-value' : 'datepicker-placeholder';
    }
  }

  function setTheme(mode, cookieName) {
    var resolved = mode === 'dark' ? 'dark' : 'light';
    document.documentElement.setAttribute('data-theme', resolved);
    if (cookieName) {
      document.cookie = cookieName + '=' + encodeURIComponent(resolved) + '; path=/; max-age=31536000; SameSite=Lax';
    }
    document.querySelectorAll('[data-aloft-theme-control="toggle"]').forEach(function (el) {
      el.checked = resolved === 'dark';
    });
  }

  function closeAllPopovers(exceptHost) {
    document.querySelectorAll('.popover').forEach(function (host) {
      if (exceptHost && host === exceptHost) return;
      host.querySelectorAll('.popover-panel, .menu-panel').forEach(function (panel) {
        panel.classList.add('hidden');
      });
      host.querySelectorAll('[data-aloft-action="toggle-popover"],[data-aloft-action="toggle-datepicker"]').forEach(function (btn) {
        btn.setAttribute('aria-expanded', 'false');
      });
    });
  }

  function activateNavSection(navView, label) {
    if (!navView || !label) return;
    var slug = slugify(label);
    navView.setAttribute('data-active-nav', label);

    navView.querySelectorAll('[data-aloft-nav]').forEach(function (b) {
      var active = slugify(b.getAttribute('data-aloft-nav')) === slug;
      b.classList.toggle('navview-item-active', active);
      if (active) b.setAttribute('aria-current', 'page');
      else b.removeAttribute('aria-current');
    });

    var crumb = navView.querySelector('.breadcrumb-current');
    if (crumb) crumb.textContent = label;

    // Clear any search filter when explicitly switching nav categories
    var searchInp = navView.querySelector('input[data-aloft-autosuggest]');
    if (searchInp && searchInp.value) {
      searchInp.value = '';
      clearSearchFilter(navView);
    }

    var sections = navView.querySelectorAll('[id^="nav-"]');
    if (sections.length > 0) {
      var exact = navView.querySelector('#nav-' + slug);
      var showAll = !exact || slug === 'overview' || slug === 'all';
      sections.forEach(function (sec) {
        sec.classList.toggle('hidden', !showAll && sec !== exact);
        sec.querySelectorAll('.card').forEach(function (c) { c.classList.remove('hidden'); });
      });
    }

    // Sync bottom TabBar if present
    var bar = navView.querySelector('.tabbar');
    if (bar) {
      var mapLabel = slug === 'overview' ? 'gallery' : (slug === 'settings' ? 'settings' : 'components');
      bar.querySelectorAll('[data-aloft-tabbar]').forEach(function (b) {
        var bSlug = slugify(b.getAttribute('data-aloft-tabbar'));
        var isAct = bSlug === slug || bSlug === mapLabel;
        b.classList.toggle('tabbar-item-active', isAct);
        b.setAttribute('aria-selected', isAct ? 'true' : 'false');
      });
    }
  }

  function clearSearchFilter(scope) {
    if (!scope) return;
    scope.querySelectorAll('.aloft-search-empty').forEach(function (n) { n.remove(); });
    scope.querySelectorAll('.card').forEach(function (c) { c.classList.remove('hidden', 'aloft-search-hit'); });
    var activeLabel = scope.getAttribute('data-active-nav');
    if (activeLabel) {
      var slug = slugify(activeLabel);
      var exact = scope.querySelector('#nav-' + slug);
      var showAll = !exact || slug === 'overview' || slug === 'all';
      scope.querySelectorAll('[id^="nav-"]').forEach(function (sec) {
        sec.classList.toggle('hidden', !showAll && sec !== exact);
      });
    }
  }

  function applyComponentSearch(inputEl, highlightFirst) {
    var scope = inputEl.closest('.navview-content') || inputEl.closest('.navview') || document.body;
    var navView = inputEl.closest('.navview');
    var q = (inputEl.value || '').trim().toLowerCase();

    scope.querySelectorAll('.aloft-search-empty').forEach(function (n) { n.remove(); });
    if (!q) {
      clearSearchFilter(navView || scope);
      return null;
    }

    var sections = scope.querySelectorAll('[id^="nav-"]');
    var cards = scope.querySelectorAll('.card');
    var firstMatch = null;
    var matchCount = 0;

    if (sections.length > 0) {
      sections.forEach(function (sec) {
        var secCards = sec.querySelectorAll('.card');
        var secHit = false;
        if (secCards.length > 0) {
          secCards.forEach(function (card) {
            var hay = (card.textContent + ' ' + (card.id || '') + ' ' + sec.id).toLowerCase();
            var matched = hay.indexOf(q) >= 0;
            card.classList.toggle('hidden', !matched);
            card.classList.remove('aloft-search-hit');
            if (matched) {
              secHit = true;
              matchCount++;
              if (!firstMatch) firstMatch = card;
            }
          });
        } else {
          var hay = (sec.textContent + ' ' + sec.id).toLowerCase();
          secHit = hay.indexOf(q) >= 0;
          if (secHit) { matchCount++; if (!firstMatch) firstMatch = sec; }
        }
        sec.classList.toggle('hidden', !secHit);
      });
    } else if (cards.length > 0) {
      cards.forEach(function (card) {
        var matched = card.textContent.toLowerCase().indexOf(q) >= 0;
        card.classList.toggle('hidden', !matched);
        card.classList.remove('aloft-search-hit');
        if (matched) {
          matchCount++;
          if (!firstMatch) firstMatch = card;
        }
      });
    }

    if (matchCount === 0) {
      var empty = document.createElement('div');
      empty.className = 'aloft-search-empty';
      empty.textContent = 'No components match "' + inputEl.value.trim() + '". Clear the search box or press Esc to show all controls.';
      var hostPop = inputEl.closest('.popover');
      if (hostPop && hostPop.parentNode) {
        hostPop.parentNode.insertBefore(empty, hostPop.nextSibling);
      } else {
        scope.appendChild(empty);
      }
    } else if (highlightFirst && firstMatch) {
      firstMatch.classList.add('aloft-search-hit');
      firstMatch.scrollIntoView({ behavior: 'smooth', block: 'center' });
      setTimeout(function () { firstMatch.classList.remove('aloft-search-hit'); }, 1800);
    }
    return firstMatch;
  }

  function filterAutoSuggest(t, showAllWhenEmpty) {
    var host = t.closest('.popover');
    var panel = host && host.querySelector('.menu-panel');
    if (!panel) return;
    closeAllPopovers(host);
    var q = (t.value || '').trim().toLowerCase();
    var any = false;
    panel.querySelectorAll('[data-aloft-suggest-item]').forEach(function (item) {
      var match = (q.length === 0 && showAllWhenEmpty) || (q.length > 0 && item.textContent.toLowerCase().indexOf(q) >= 0);
      item.classList.toggle('hidden', !match);
      if (match) any = true;
    });
    panel.classList.toggle('hidden', !any);
  }

  document.addEventListener('change', function (e) {
    var t = e.target;
    if (!t || !t.getAttribute) return;
    var kind = t.getAttribute('data-aloft-theme-control');
    if (kind === 'toggle') {
      setTheme(t.checked ? (t.getAttribute('data-aloft-dark') || 'dark') : (t.getAttribute('data-aloft-light') || 'light'), t.getAttribute('data-aloft-theme-cookie'));
    } else if (kind === 'select') {
      var val = t.value === 'system'
        ? (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')
        : t.value;
      setTheme(val, t.getAttribute('data-aloft-theme-cookie'));
    }
  });

  document.addEventListener('click', function (e) {
    var target = e.target;
    var insidePopover = target && target.closest ? target.closest('.popover') : null;
    if (!insidePopover) {
      closeAllPopovers(null);
    }

    var el = target && target.closest ? target.closest(
      '[data-aloft-action],[data-aloft-theme-control="button"],[data-aloft-tab],[data-aloft-nav],[data-aloft-tabbar],[data-aloft-toggle],[data-aloft-seg],[data-aloft-pip],[data-aloft-star],[data-aloft-swatch],[data-aloft-suggest-item],[data-aloft-menu-item],[data-aloft-richtext-cmd],[data-aloft-dp-nav],[data-aloft-dp-day],[data-aloft-dp-today],[data-aloft-dp-clear]'
    ) : null;
    if (!el) return;

    // Radix DatePicker interactions
    var action = el.getAttribute('data-aloft-action');
    if (action === 'toggle-datepicker') {
      var dpHost = el.closest('[data-aloft-datepicker]');
      closeAllPopovers(dpHost);
      var dpPanel = dpHost && dpHost.querySelector('[data-aloft-datepicker-panel]');
      if (dpPanel) {
        var opening = dpPanel.classList.contains('hidden');
        if (opening) renderDatePicker(dpHost);
        dpPanel.classList.toggle('hidden', !opening);
        el.setAttribute('aria-expanded', opening ? 'true' : 'false');
      }
      return;
    }

    if (el.hasAttribute('data-aloft-dp-nav')) {
      var dpHost = el.closest('[data-aloft-datepicker]');
      if (dpHost) {
        var delta = parseInt(el.getAttribute('data-aloft-dp-nav'), 10) || 0;
        var y = parseInt(dpHost.getAttribute('data-dp-year'), 10);
        var m = parseInt(dpHost.getAttribute('data-dp-month'), 10) + delta;
        if (m < 0) { m = 11; y--; } else if (m > 11) { m = 0; y++; }
        renderDatePicker(dpHost, y, m);
      }
      return;
    }

    if (el.hasAttribute('data-aloft-dp-day')) {
      var dpHost = el.closest('[data-aloft-datepicker]');
      if (dpHost) {
        applyDateSelection(dpHost, el.getAttribute('data-aloft-dp-day'));
        closeAllPopovers(null);
      }
      return;
    }

    if (el.hasAttribute('data-aloft-dp-today')) {
      var dpHost = el.closest('[data-aloft-datepicker]');
      if (dpHost) {
        var now = new Date();
        var iso = now.getFullYear() + '-' + pad2(now.getMonth() + 1) + '-' + pad2(now.getDate());
        applyDateSelection(dpHost, iso);
        closeAllPopovers(null);
      }
      return;
    }

    if (el.hasAttribute('data-aloft-dp-clear')) {
      var dpHost = el.closest('[data-aloft-datepicker]');
      if (dpHost) {
        applyDateSelection(dpHost, '');
        closeAllPopovers(null);
      }
      return;
    }

    if (el.hasAttribute('data-aloft-richtext-cmd')) {
      var cmd = el.getAttribute('data-aloft-richtext-cmd');
      var rt = el.closest('.richtext');
      var ed = rt && rt.querySelector('[data-aloft-richtext-editor]');
      if (ed) {
        ed.focus();
        if (cmd === 'code') {
          var sel = window.getSelection();
          var text = sel && sel.toString() ? sel.toString() : 'code';
          document.execCommand('insertHTML', false, '<code>' + text.replace(/</g, '&lt;').replace(/>/g, '&gt;') + '</code>');
        } else {
          document.execCommand(cmd, false, null);
        }
      }
      return;
    }

    if (el.getAttribute('data-aloft-theme-control') === 'button') {
      var cur = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
      setTheme(cur, el.getAttribute('data-aloft-theme-cookie'));
      return;
    }

    if (action === 'step-dec' || action === 'step-inc') {
      var box = el.closest('.numberbox');
      var inp = box && box.querySelector('input');
      if (inp) {
        var step = parseFloat(inp.step || '1');
        var v = parseFloat(inp.value || '0') + (action === 'step-inc' ? step : -step);
        if (inp.min !== '') v = Math.max(parseFloat(inp.min), v);
        if (inp.max !== '') v = Math.min(parseFloat(inp.max), v);
        inp.value = String(v);
        inp.dispatchEvent(new Event('input', { bubbles: true }));
      }
      return;
    }

    if (action === 'toggle-popover') {
      var pop = el.closest('.popover');
      closeAllPopovers(pop);
      var panel = pop && pop.querySelector('.popover-panel,.menu-panel');
      if (panel) {
        var willOpen = panel.classList.contains('hidden');
        panel.classList.toggle('hidden', !willOpen);
        el.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
      }
      return;
    }

    if (el.hasAttribute('data-aloft-menu-item')) {
      var chosen = el.getAttribute('data-aloft-menu-item');
      var hostPop = el.closest('.popover');
      closeAllPopovers(null);
      if (hostPop) {
        hostPop.dispatchEvent(new CustomEvent('aloft:select', { bubbles: true, detail: { value: chosen } }));
      }
      return;
    }

    if (action === 'close-overlay') {
      var ov = el.closest('.dialog-backdrop,.sheet');
      if (ov) ov.classList.add('hidden');
      return;
    }

    if (action === 'close-tip') {
      var tip = el.closest('.teachingtip,.toast');
      if (tip) tip.classList.add('hidden');
      return;
    }

    if (el.hasAttribute('data-aloft-swatch')) {
      var hex = el.getAttribute('data-aloft-swatch');
      var row = el.closest('.swatch-row');
      var picker = row && row.querySelector('input[type="color"]');
      if (picker && hex) {
        picker.value = hex;
        picker.dispatchEvent(new Event('input', { bubbles: true }));
      }
      return;
    }

    if (el.hasAttribute('data-aloft-suggest-item')) {
      var val = el.getAttribute('data-aloft-suggest-item');
      var host = el.closest('.popover');
      var inp = host && host.querySelector('input[data-aloft-autosuggest]');
      var panel = host && host.querySelector('.menu-panel');
      if (panel) panel.classList.add('hidden');
      if (inp) {
        inp.value = val;
        applyComponentSearch(inp, true);
      }
      return;
    }

    if (el.hasAttribute('data-aloft-tab')) {
      var idx = el.getAttribute('data-aloft-tab');
      var tabs = el.closest('.tabs');
      if (tabs) {
        tabs.querySelectorAll('[data-aloft-tab]').forEach(function (b) {
          var active = b === el;
          b.classList.toggle('tab-active', active);
          b.setAttribute('aria-selected', active ? 'true' : 'false');
        });
        tabs.querySelectorAll(':scope > [data-aloft-panel]').forEach(function (p) {
          p.classList.toggle('hidden', p.getAttribute('data-aloft-panel') !== idx);
        });
      }
      return;
    }

    if (el.hasAttribute('data-aloft-nav')) {
      activateNavSection(el.closest('.navview'), el.getAttribute('data-aloft-nav'));
      return;
    }

    if (el.hasAttribute('data-aloft-tabbar')) {
      var barLabel = el.getAttribute('data-aloft-tabbar') || '';
      var barSlug = slugify(barLabel);
      if (barSlug === 'home') {
        if (window.Aloft && window.Aloft.router) window.Aloft.router.push('/');
        else window.location.href = '/';
        return;
      }
      var nv = el.closest('.navview');
      if (nv) {
        if (barSlug === 'gallery') activateNavSection(nv, 'Overview');
        else if (barSlug === 'components') activateNavSection(nv, 'Inputs & Forms');
        else activateNavSection(nv, barLabel);
      } else {
        var bar = el.closest('.tabbar');
        if (bar) {
          bar.querySelectorAll('[data-aloft-tabbar]').forEach(function (b) {
            var active = b === el;
            b.classList.toggle('tabbar-item-active', active);
            b.setAttribute('aria-selected', active ? 'true' : 'false');
          });
        }
      }
      return;
    }

    if (el.hasAttribute('data-aloft-toggle')) {
      var pressed = el.getAttribute('aria-pressed') === 'true';
      el.setAttribute('aria-pressed', pressed ? 'false' : 'true');
      el.classList.toggle('btn-toggle-on', !pressed);
      return;
    }

    if (el.hasAttribute('data-aloft-pip')) {
      var pips = el.closest('.pips');
      if (pips) {
        pips.querySelectorAll('[data-aloft-pip]').forEach(function (b) { b.classList.toggle('pip-active', b === el); });
      }
      return;
    }

    if (el.hasAttribute('data-aloft-seg')) {
      var seg = el.closest('.segmented');
      if (seg) {
        seg.querySelectorAll('[data-aloft-seg]').forEach(function (b) { b.classList.toggle('segmented-item-active', b === el); });
      }
      return;
    }

    if (el.hasAttribute('data-aloft-star')) {
      var val = parseInt(el.getAttribute('data-aloft-star'), 10) || 0;
      var rating = el.closest('.rating');
      if (rating) {
        rating.setAttribute('data-value', String(val));
        rating.querySelectorAll('[data-aloft-star]').forEach(function (s) {
          var sv = parseInt(s.getAttribute('data-aloft-star'), 10) || 0;
          s.classList.toggle('rating-star-on', sv <= val);
        });
      }
    }
  });

  document.addEventListener('input', function (e) {
    var t = e.target;
    if (!t || !t.getAttribute || t.getAttribute('data-aloft-autosuggest') !== 'true') return;
    filterAutoSuggest(t, true);
    applyComponentSearch(t, false);
  });

  document.addEventListener('focusin', function (e) {
    var t = e.target;
    if (!t || !t.getAttribute || t.getAttribute('data-aloft-autosuggest') !== 'true') return;
    filterAutoSuggest(t, true);
  });

  document.addEventListener('keydown', function (e) {
    if ((e.ctrlKey || e.metaKey) && e.key && e.key.toLowerCase() === 'k') {
      var search = document.querySelector('input[data-aloft-autosuggest="true"]');
      if (search) {
        e.preventDefault();
        search.focus();
        search.select();
        filterAutoSuggest(search, true);
      }
      return;
    }
    if (e.key === 'Enter' && e.target && e.target.getAttribute && e.target.getAttribute('data-aloft-autosuggest') === 'true') {
      e.preventDefault();
      var host = e.target.closest('.popover');
      var panel = host && host.querySelector('.menu-panel');
      var firstItem = panel && panel.querySelector('[data-aloft-suggest-item]:not(.hidden)');
      if (firstItem && e.target.value.trim().length > 0) {
        e.target.value = firstItem.getAttribute('data-aloft-suggest-item');
      }
      if (panel) panel.classList.add('hidden');
      applyComponentSearch(e.target, true);
      return;
    }
    if (e.key === 'Escape') {
      closeAllPopovers(null);
      var activeSearch = document.activeElement && document.activeElement.getAttribute && document.activeElement.getAttribute('data-aloft-autosuggest') === 'true'
        ? document.activeElement : null;
      if (activeSearch && activeSearch.value) {
        activeSearch.value = '';
        applyComponentSearch(activeSearch, false);
      }
      document.querySelectorAll('.dialog-backdrop:not(.hidden), .sheet:not(.hidden)').forEach(function (n) {
        n.classList.add('hidden');
      });
    }
  });
})();
