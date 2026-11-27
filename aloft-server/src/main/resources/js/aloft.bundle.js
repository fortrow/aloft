/*! Aloft Client Framework v1.0.0 — VueX Reactive Store + Session Static Cache + Static Change Callbacks + VueRouter SPA Navigation + Component Mount & View Cache */
(function () {
  if (window.Aloft && window.Aloft.__initialized) return;

  var endpoints = Object.assign(
    {
      api: '/ajax',
      public: '/api',
      state: '/state',
      javascript: '/js',
      stylesheets: '/css',
      images: '/image',
      files: '/attachments'
    },
    window.__aloftEndpoints || {}
  );

  var HOST_KEY = window.location.host || 'local';
  var STATE_STORAGE_KEY = 'aloft:state:' + HOST_KEY;
  var STATIC_STORAGE_KEY = 'aloft:static:' + HOST_KEY;
  var VIEWS_STORAGE_KEY = 'aloft:views:' + HOST_KEY;
  var MAX_VIEW_CACHE_ENTRIES = 32;
  var MAX_VIEW_CACHE_CHARS = 480000;

  // === 1. Web-Only Minimal LocalStorage Component & View Cache (compact LRU) ===
  var memViews = new Map();

  function safeSessionGet(k) {
    try { return window.sessionStorage ? window.sessionStorage.getItem(k) : null; } catch (_) { return null; }
  }
  function safeSessionSet(k, v) {
    try { if (window.sessionStorage) window.sessionStorage.setItem(k, v); } catch (_) { }
  }
  function safeSessionRemove(k) {
    try { if (window.sessionStorage) window.sessionStorage.removeItem(k); } catch (_) { }
  }
  function safeLocalGet(k) {
    try { return window.localStorage ? window.localStorage.getItem(k) : null; } catch (_) { return null; }
  }
  function safeLocalSet(k, v) {
    try { if (window.localStorage) { window.localStorage.setItem(k, v); return true; } } catch (_) { }
    return false;
  }
  function safeLocalRemove(k) {
    try { if (window.localStorage) window.localStorage.removeItem(k); } catch (_) { }
  }

  function minifyHtml(html) {
    if (typeof html !== 'string' || html.length < 32) return html || '';
    // Preserve <pre>, <code>, and <textarea> blocks verbatim while stripping inter-tag whitespace
    var preserved = [];
    var masked = html.replace(/<(pre|code|textarea)\b[^>]*>[\s\S]*?<\/\1>/gi, function (m) {
      var idx = preserved.length;
      preserved.push(m);
      return '\u0000P' + idx + '\u0000';
    });
    var compact = masked
      .replace(/<!--[\s\S]*?-->/g, '')
      .replace(/>\s+</g, '><')
      .replace(/\s{2,}/g, ' ')
      .trim();
    return compact.replace(/\u0000P(\d+)\u0000/g, function (_, idx) {
      return preserved[Number(idx)] || '';
    });
  }

  function hydrateViewsFromLocalStorage() {
    var raw = safeLocalGet(VIEWS_STORAGE_KEY);
    if (!raw) return;
    try {
      var parsed = JSON.parse(raw);
      if (!parsed || typeof parsed !== 'object') return;
      Object.keys(parsed).forEach(function (k) {
        var r = parsed[k];
        if (r && typeof r.v === 'string') {
          memViews.set(k, {
            html: r.v,
            hash: r.h || '',
            title: r.t || '',
            page: r.p || '',
            component: r.c || '',
            ts: (r.u || 0) * 1000
          });
        }
      });
    } catch (_) { }
  }

  function flushViewsToLocalStorage() {
    if (typeof window === 'undefined' || !window.localStorage) return;
    var entries = Array.from(memViews.entries()).sort(function (a, b) {
      return (b[1].ts || 0) - (a[1].ts || 0);
    });
    if (entries.length > MAX_VIEW_CACHE_ENTRIES) {
      entries = entries.slice(0, MAX_VIEW_CACHE_ENTRIES);
      memViews = new Map(entries);
    }
    var buildPayload = function (list) {
      var out = {};
      for (var i = 0; i < list.length; i++) {
        var k = list[i][0];
        var v = list[i][1];
        var minRec = { h: v.hash || '', v: v.html, u: Math.floor((v.ts || Date.now()) / 1000) };
        if (v.title) minRec.t = v.title;
        if (v.page) minRec.p = v.page;
        if (v.component) minRec.c = v.component;
        out[k] = minRec;
      }
      return JSON.stringify(out);
    };
    while (entries.length > 0) {
      var serialized = buildPayload(entries);
      if (serialized.length <= MAX_VIEW_CACHE_CHARS && safeLocalSet(VIEWS_STORAGE_KEY, serialized)) {
        return;
      }
      var evicted = entries.pop();
      if (evicted) memViews.delete(evicted[0]);
    }
  }

  hydrateViewsFromLocalStorage();

  var viewCache = {
    get: function (key) {
      var entry = memViews.get(key) || null;
      if (entry) entry.ts = Date.now();
      return entry;
    },
    set: function (key, entry) {
      if (!key || !entry || typeof entry.html !== 'string') return;
      var record = {
        html: minifyHtml(entry.html),
        hash: entry.hash || '',
        title: entry.title || '',
        page: entry.page || '',
        component: entry.component || '',
        ts: Date.now()
      };
      memViews.set(key, record);
      flushViewsToLocalStorage();
    },
    hashes: function () {
      var out = {};
      memViews.forEach(function (v, k) {
        if (v && v.hash) out[k] = v.hash;
      });
      return out;
    },
    keys: function () {
      return Array.from(memViews.keys());
    },
    clear: function () {
      memViews.clear();
      safeLocalRemove(VIEWS_STORAGE_KEY);
    }
  };

  // === 2. VueX-Style Reactive Store + Session Static (::var) Cache & Change Callbacks ===
  var rawState = {};
  var persistedKeys = new Set();
  var subscribers = new Set();

  // Session-scoped static cache for model ::var fields & ::update results
  var staticSchema = { models: {}, vars: [], updates: [] };
  var staticDeclaredKeys = new Set();
  var staticSession = { values: {}, versions: {}, updates: {} };
  var staticCallbacks = new Map(); // key ('*' or 'User.name' or 'name') -> Set<fn>

  function loadPersistedState() {
    var raw = safeLocalGet(STATE_STORAGE_KEY) || safeSessionGet(STATE_STORAGE_KEY);
    if (raw) {
      try {
        var parsed = JSON.parse(raw);
        if (parsed && typeof parsed === 'object') {
          Object.keys(parsed).forEach(function (k) {
            rawState[k] = parsed[k];
            persistedKeys.add(k);
          });
        }
      } catch (_) { }
    }
    var staticRaw = safeSessionGet(STATIC_STORAGE_KEY);
    if (staticRaw) {
      try {
        var sp = JSON.parse(staticRaw);
        if (sp && typeof sp === 'object') {
          if (sp.values && typeof sp.values === 'object') staticSession.values = sp.values;
          if (sp.versions && typeof sp.versions === 'object') staticSession.versions = sp.versions;
          if (sp.updates && typeof sp.updates === 'object') staticSession.updates = sp.updates;
          Object.keys(staticSession.values).forEach(function (k) {
            rawState[k] = staticSession.values[k];
          });
        }
      } catch (_) { }
    }
  }

  function flushPersistedState() {
    var out = {};
    persistedKeys.forEach(function (k) {
      if (rawState[k] !== undefined) out[k] = rawState[k];
    });
    var serialized = JSON.stringify(out);
    safeLocalSet(STATE_STORAGE_KEY, serialized);
    safeSessionSet(STATE_STORAGE_KEY, serialized);
  }

  function flushStaticSession() {
    safeSessionSet(STATIC_STORAGE_KEY, JSON.stringify(staticSession));
  }

  function fireStaticCallbacks(key, newVal, oldVal, meta) {
    var detail = Object.assign({ key: key, value: newVal, previous: oldVal }, meta || {});
    var specific = staticCallbacks.get(key);
    if (specific) {
      specific.forEach(function (fn) {
        try { fn(newVal, oldVal, detail); } catch (_) { }
      });
    }
    if (key.indexOf('.') > 0) {
      var shortName = key.slice(key.indexOf('.') + 1);
      var shortSet = staticCallbacks.get(shortName);
      if (shortSet) {
        shortSet.forEach(function (fn) {
          try { fn(newVal, oldVal, detail); } catch (_) { }
        });
      }
    }
    var wildcard = staticCallbacks.get('*');
    if (wildcard) {
      wildcard.forEach(function (fn) {
        try { fn(key, newVal, oldVal, detail); } catch (_) { }
      });
    }
    try {
      document.dispatchEvent(new CustomEvent('aloft:static-change', { detail: detail }));
    } catch (_) { }
  }

  function lookupValue(expr, localScope) {
    if (!expr) return undefined;
    var clean = String(expr).trim().replace(/^this\./, '').replace(/::/g, '.');
    if (localScope && Object.prototype.hasOwnProperty.call(localScope, clean)) {
      return localScope[clean];
    }
    if (localScope && clean.indexOf('.') > 0) {
      var parts = clean.split('.');
      var cur = localScope[parts[0]];
      if (cur !== undefined) {
        for (var i = 1; i < parts.length && cur != null; i++) cur = cur[parts[i]];
        return cur;
      }
    }
    if (Object.prototype.hasOwnProperty.call(staticSession.values, clean)) {
      return staticSession.values[clean];
    }
    if (Object.prototype.hasOwnProperty.call(rawState, clean)) {
      return rawState[clean];
    }
    if (clean.indexOf('.') > 0) {
      var segs = clean.split('.');
      var obj = rawState[segs[0]] !== undefined ? rawState[segs[0]] : staticSession.values[segs[0]];
      for (var j = 1; j < segs.length && obj != null; j++) obj = obj[segs[j]];
      return obj;
    }
    return undefined;
  }

  function interpolateTemplate(tpl, localScope) {
    if (typeof tpl !== 'string') return '';
    return tpl.replace(/\$\{([^}]+)\}/g, function (_, expr) {
      var v = lookupValue(expr, localScope);
      return v === undefined || v === null ? '' : String(v);
    });
  }

  function evalCondition(expr, localScope) {
    if (!expr) return true;
    var s = String(expr).trim();
    if (!s) return true;
    var negated = false;
    if (s.charAt(0) === '!') {
      negated = true;
      s = s.slice(1).trim();
    }
    var eqMatch = s.match(/^(.+?)\s*(===|!==|==|!=|>=|<=|>|<)\s*(.+)$/);
    var result;
    if (eqMatch) {
      var lhs = lookupValue(eqMatch[1], localScope);
      var op = eqMatch[2];
      var rhsRaw = eqMatch[3].trim();
      var rhs;
      if ((rhsRaw.charAt(0) === '"' && rhsRaw.charAt(rhsRaw.length - 1) === '"') ||
          (rhsRaw.charAt(0) === "'" && rhsRaw.charAt(rhsRaw.length - 1) === "'")) {
        rhs = rhsRaw.slice(1, -1);
      } else if (rhsRaw === 'true') rhs = true;
      else if (rhsRaw === 'false') rhs = false;
      else if (rhsRaw === 'null') rhs = null;
      else if (!isNaN(Number(rhsRaw)) && rhsRaw !== '') rhs = Number(rhsRaw);
      else rhs = lookupValue(rhsRaw, localScope);
      if (op === '==' || op === '===') result = String(lhs ?? '') === String(rhs ?? '');
      else if (op === '!=' || op === '!==') result = String(lhs ?? '') !== String(rhs ?? '');
      else if (op === '>') result = Number(lhs) > Number(rhs);
      else if (op === '>=') result = Number(lhs) >= Number(rhs);
      else if (op === '<') result = Number(lhs) < Number(rhs);
      else if (op === '<=') result = Number(lhs) <= Number(rhs);
      else result = false;
    } else {
      var val = lookupValue(s, localScope);
      result = Array.isArray(val) ? val.length > 0 : Boolean(val);
    }
    return negated ? !result : result;
  }

  function syncReactiveDirectives() {
    // 1. Reactive interpolation: [data-aloft-interp]
    document.querySelectorAll('[data-aloft-interp]').forEach(function (el) {
      if (el.closest('[data-aloft-repeat-tpl]')) return;
      var tpl = el.getAttribute('data-aloft-interp');
      var rendered = interpolateTemplate(tpl, null);
      if (el.textContent !== rendered) el.textContent = rendered;
    });
    // 2. Reactive conditionals: [data-aloft-if]
    document.querySelectorAll('[data-aloft-if]').forEach(function (el) {
      var ok = evalCondition(el.getAttribute('data-aloft-if'), null);
      el.hidden = !ok;
      el.style.display = ok ? '' : 'none';
    });
    // 3. Reactive lists: [data-aloft-repeat]
    document.querySelectorAll('[data-aloft-repeat]').forEach(function (container) {
      var listKey = container.getAttribute('data-aloft-repeat');
      var itemVar = container.getAttribute('data-aloft-as') || 'item';
      if (!container.__aloftRepeatTpl) {
        container.__aloftRepeatTpl = container.innerHTML;
      }
      var list = lookupValue(listKey, null);
      if (!Array.isArray(list)) {
        container.innerHTML = '';
        return;
      }
      var sig = JSON.stringify(list);
      if (container.__aloftRepeatSig === sig) return;
      container.__aloftRepeatSig = sig;
      var htmlOut = '';
      for (var i = 0; i < list.length; i++) {
        var scope = { index: i };
        scope[itemVar] = list[i];
        htmlOut += interpolateTemplate(container.__aloftRepeatTpl, scope);
      }
      container.innerHTML = htmlOut;
      if (window.__aloft && typeof window.__aloft.rebind === 'function') {
        window.__aloft.rebind();
      }
    });
  }

  function syncDomBindings(prop, val) {
    var escaped = String(prop).replace(/\\/g, '\\\\').replace(/"/g, '\\"');
    document.querySelectorAll('[data-aloft-bind="' + escaped + '"],[data-aloft-static="' + escaped + '"]').forEach(function (el) {
      if (el.hasAttribute('data-aloft-interp')) return;
      if (val === null || val === undefined || val === '') {
        el.textContent = '';
      } else {
        if (el.style && el.style.display === 'none') el.style.display = '';
        el.textContent = String(val);
      }
    });
    document.querySelectorAll('[data-aloft-model="' + escaped + '"]').forEach(function (el) {
      var next = val === null || val === undefined ? '' : String(val);
      if (el.value !== next) el.value = next;
    });
    syncReactiveDirectives();
  }

  function syncAllBindings() {
    Object.keys(staticSession.values).forEach(function (k) {
      if (rawState[k] === undefined) rawState[k] = staticSession.values[k];
      syncDomBindings(k, staticSession.values[k]);
    });
    Object.keys(rawState).forEach(function (k) {
      syncDomBindings(k, rawState[k]);
    });
    syncReactiveDirectives();
  }

  var stateProxy = new Proxy(rawState, {
    set: function (target, prop, value) {
      var key = String(prop);
      var prev = target[key];
      target[key] = value;
      syncDomBindings(key, value);
      if (persistedKeys.has(key)) flushPersistedState();
      if (staticDeclaredKeys.has(key) || Object.prototype.hasOwnProperty.call(staticSession.values, key)) {
        var prevStatic = staticSession.values[key];
        staticSession.values[key] = value;
        flushStaticSession();
        if (prevStatic !== value) {
          fireStaticCallbacks(key, value, prevStatic, { source: 'state' });
        }
      }
      if (prev !== value) {
        subscribers.forEach(function (fn) {
          try { fn(key, value, prev, target); } catch (_) { }
        });
      }
      return true;
    }
  });

  var store = {
    state: stateProxy,
    get: function (key) { return rawState[key]; },
    commit: function (key, value) {
      stateProxy[key] = value;
      return value;
    },
    patch: function (map) {
      if (!map || typeof map !== 'object') return;
      Object.keys(map).forEach(function (k) {
        stateProxy[k] = map[k];
      });
    },
    persist: function (key, value) {
      persistedKeys.add(String(key));
      if (arguments.length >= 2) {
        stateProxy[key] = value;
      } else {
        flushPersistedState();
      }
      return rawState[key];
    },
    cached: function (key) {
      return rawState[key];
    },
    // --- Session-scoped static (::var) API & Model Static Change Callbacks ---
    registerStaticSchema: function (schema) {
      if (!schema || typeof schema !== 'object') return;
      staticSchema = Object.assign({ models: {}, vars: [], updates: [] }, schema);
      if (Array.isArray(staticSchema.vars)) {
        staticSchema.vars.forEach(function (k) { staticDeclaredKeys.add(String(k)); });
      }
      if (staticSchema.models && typeof staticSchema.models === 'object') {
        Object.keys(staticSchema.models).forEach(function (m) {
          var fields = staticSchema.models[m];
          if (Array.isArray(fields)) {
            fields.forEach(function (f) {
              staticDeclaredKeys.add(m + '.' + f);
              staticDeclaredKeys.add(String(f));
            });
          }
        });
      }
      syncAllBindings();
    },
    getStatic: function (key) {
      return staticSession.values[key];
    },
    hasStatic: function (key) {
      return Object.prototype.hasOwnProperty.call(staticSession.values, key) && staticSession.values[key] !== undefined;
    },
    setStatic: function (key, value, meta) {
      var k = String(key);
      var prev = staticSession.values[k];
      staticDeclaredKeys.add(k);
      staticSession.values[k] = value;
      rawState[k] = value;
      if (meta && meta.model && meta.version !== undefined) {
        staticSession.versions[meta.model] = meta.version;
      }
      flushStaticSession();
      syncDomBindings(k, value);
      if (prev !== value || (meta && meta.forceNotify)) {
        fireStaticCallbacks(k, value, prev, meta || { source: 'static' });
      }
      return value;
    },
    staticKeys: function () {
      return Object.keys(staticSession.values);
    },
    staticVersions: function () {
      return Object.assign({}, staticSession.versions);
    },
    onStaticChange: function (keyOrCallback, callback) {
      var key = '*';
      var fn = keyOrCallback;
      if (typeof keyOrCallback === 'string' && typeof callback === 'function') {
        key = keyOrCallback;
        fn = callback;
      }
      if (typeof fn !== 'function') return function () { };
      if (!staticCallbacks.has(key)) staticCallbacks.set(key, new Set());
      staticCallbacks.get(key).add(fn);
      return function () {
        var set = staticCallbacks.get(key);
        if (set) set.delete(fn);
      };
    },
    getCachedStaticUpdate: function (updateKey) {
      return staticSession.updates[updateKey] || null;
    },
    cacheStaticUpdate: function (updateKey, result) {
      if (!updateKey || !result) return;
      staticSession.updates[updateKey] = {
        state: result.state || {},
        dom: result.dom || {},
        staticState: result.staticState || {},
        ts: Date.now()
      };
      flushStaticSession();
    },
    invalidateStatic: function (keyOrModel) {
      if (!keyOrModel) {
        staticSession = { values: {}, versions: {}, updates: {} };
        safeSessionRemove(STATIC_STORAGE_KEY);
        return;
      }
      var target = String(keyOrModel);
      delete staticSession.values[target];
      delete staticSession.versions[target];
      Object.keys(staticSession.values).forEach(function (k) {
        if (k.indexOf(target + '.') === 0) delete staticSession.values[k];
      });
      // Invalidate cached static updates so they re-run if needed
      staticSession.updates = {};
      flushStaticSession();
    },
    clearSession: function () {
      staticSession = { values: {}, versions: {}, updates: {} };
      safeSessionRemove(STATIC_STORAGE_KEY);
      viewCache.clear();
    },
    applyStaticPayload: function (data) {
      if (!data || typeof data !== 'object') return;
      if (data.staticVersions && typeof data.staticVersions === 'object') {
        Object.keys(data.staticVersions).forEach(function (m) {
          staticSession.versions[m] = data.staticVersions[m];
        });
      }
      var notifiedKeys = new Set();
      if (Array.isArray(data.staticUpdated) && data.staticUpdated.length > 0) {
        // A model ::var changed on the server! Clear cached ::update snapshots and fire callbacks.
        staticSession.updates = {};
        data.staticUpdated.forEach(function (evt) {
          if (!evt || !evt.key) return;
          var k = String(evt.key);
          var prev = Object.prototype.hasOwnProperty.call(staticSession.values, k)
            ? staticSession.values[k]
            : evt.previous;
          staticDeclaredKeys.add(k);
          staticSession.values[k] = evt.value;
          rawState[k] = evt.value;
          if (evt.field) {
            staticDeclaredKeys.add(evt.field);
            staticSession.values[evt.field] = evt.value;
            rawState[evt.field] = evt.value;
            syncDomBindings(evt.field, evt.value);
          }
          if (evt.model && evt.version !== undefined) {
            staticSession.versions[evt.model] = evt.version;
          }
          syncDomBindings(k, evt.value);
          notifiedKeys.add(k);
          if (evt.field) notifiedKeys.add(evt.field);
          fireStaticCallbacks(k, evt.value, prev, {
            model: evt.model,
            field: evt.field,
            recordId: evt.recordId,
            version: evt.version,
            source: 'model-update'
          });
        });
      }
      if (data.staticState && typeof data.staticState === 'object') {
        Object.keys(data.staticState).forEach(function (k) {
          var nextVal = data.staticState[k];
          var prev = staticSession.values[k];
          var hadPrev = Object.prototype.hasOwnProperty.call(staticSession.values, k);
          staticDeclaredKeys.add(k);
          staticSession.values[k] = nextVal;
          rawState[k] = nextVal;
          syncDomBindings(k, nextVal);
          if (hadPrev && prev !== nextVal && !notifiedKeys.has(k)) {
            fireStaticCallbacks(k, nextVal, prev, { source: 'static-sync' });
          }
        });
      }
      flushStaticSession();
    },
    subscribe: function (fn) {
      if (typeof fn === 'function') subscribers.add(fn);
      return function () { subscribers.delete(fn); };
    },
    snapshot: function () {
      return Object.assign({}, rawState);
    },
    dispatch: function (updateName) {
      var args = Array.prototype.slice.call(arguments, 1);
      if (window.__aloft && typeof window.__aloft.run === 'function') {
        return window.__aloft.run.apply(window.__aloft, [updateName].concat(args));
      }
      return Promise.resolve(null);
    }
  };

  loadPersistedState();
  if (window.__aloftStatic) {
    store.registerStaticSchema(window.__aloftStatic);
  }

  // === 3. State Endpoint Transport ===
  async function postStateEndpoint(payload) {
    var body = Object.assign({
      staticKeys: store.staticKeys(),
      staticVersions: store.staticVersions()
    }, payload || {});
    var res = await fetch(endpoints.state, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
        'X-Aloft-Client': 'spa'
      },
      body: JSON.stringify(body)
    });
    var parsed = null;
    try { parsed = await res.json(); } catch (_) { }
    if (res.status === 401 || res.status === 403 || res.status === 302) {
      if (parsed && parsed.redirect) {
        return Object.assign({ ok: false, status: res.status }, parsed);
      }
    }
    if (!res.ok) {
      throw new Error('Aloft state endpoint returned HTTP ' + res.status);
    }
    return parsed || {};
  }

  function resolveContainer(target) {
    if (!target || target === '#aloft-app' || target === 'app' || target === 'root') {
      return document.getElementById('aloft-app') || document.body;
    }
    if (target instanceof HTMLElement) return target;
    if (typeof target === 'string') {
      var id = target.charAt(0) === '#' ? target.slice(1) : target;
      return document.getElementById(id) || document.querySelector(target);
    }
    return null;
  }

  function applyMountedHtml(container, html, meta) {
    if (!container || typeof html !== 'string') return false;
    container.innerHTML = html;
    if (meta && meta.page && container.id === 'aloft-app') {
      container.setAttribute('data-aloft-page', meta.page);
    }
    if (meta && meta.route && container.id === 'aloft-app') {
      container.setAttribute('data-aloft-route', meta.route);
    }
    if (meta && meta.title && container.id === 'aloft-app') {
      document.title = meta.title;
    }
    syncAllBindings();
    if (window.__aloft && typeof window.__aloft.rebind === 'function') {
      window.__aloft.rebind();
    }
    // Keep theme toggles synced with active document data-theme
    var curTheme = document.documentElement.getAttribute('data-theme') || 'light';
    document.querySelectorAll('[data-aloft-theme-control="toggle"]').forEach(function (el) {
      el.checked = curTheme === 'dark';
    });
    document.dispatchEvent(new CustomEvent('aloft:mounted', {
      detail: { container: container, meta: meta || {} }
    }));
    return true;
  }

  // === 4. Component / Widget Replacement: mount() (strictly for components — usable in both pages & components) ===
  async function mount(arg1, arg2, extraState) {
    if (!arg1) return null;

    var targetSel = '#aloft-app';
    var componentName = '';
    if (arg2 === undefined || arg2 === null) {
      componentName = String(arg1).trim();
    } else {
      var s1 = String(arg1).trim();
      var s2 = String(arg2).trim();
      if (s1.charAt(0) === '#' || s1.charAt(0) === '.') {
        targetSel = s1;
        componentName = s2;
      } else if (s2.charAt(0) === '#' || s2.charAt(0) === '.') {
        componentName = s1;
        targetSel = s2;
      } else {
        targetSel = '#' + s1;
        componentName = s2;
      }
    }

    if (extraState && typeof extraState === 'object') {
      store.patch(extraState);
    }

    var cacheKey = 'comp:' + componentName;
    var cached = viewCache.get(cacheKey);
    var data = await postStateEndpoint({
      mount: componentName,
      target: targetSel,
      route: window.location.pathname,
      state: store.snapshot(),
      cached: viewCache.hashes()
    });

    if (data && data.state) {
      store.patch(data.state);
    }
    if (data && data.cacheState && typeof data.cacheState === 'object') {
      Object.keys(data.cacheState).forEach(function (k) {
        store.persist(k, data.cacheState[k]);
      });
    }
    store.applyStaticPayload(data);

    var html = (data && typeof data.html === 'string' && data.html.length > 0)
      ? data.html
      : (cached ? cached.html : null);

    if (data && typeof data.html === 'string' && data.html.length > 0) {
      viewCache.set(cacheKey, {
        html: data.html,
        hash: data.hash || '',
        component: componentName
      });
    }

    var container = resolveContainer(targetSel);
    if (container && html !== null) {
      applyMountedHtml(container, html, { component: componentName, target: targetSel });
    }
    return data;
  }

  // === 5. VueRouter-Style SPA Navigation (strictly for pages) ===
  var router = {
    current: function () {
      return window.location.pathname + window.location.search;
    },
    push: function (path, opts) {
      return navigate(path, Object.assign({ replace: false }, opts || {}));
    },
    replace: function (path, opts) {
      return navigate(path, Object.assign({ replace: true }, opts || {}));
    },
    back: function () {
      window.history.back();
    }
  };

  async function navigate(rawHref, opts) {
    if (!rawHref) return null;
    var url;
    try {
      url = new URL(rawHref, window.location.origin);
    } catch (_) {
      window.location.href = rawHref;
      return null;
    }
    if (url.origin !== window.location.origin) {
      window.location.href = url.href;
      return null;
    }

    var routePath = url.pathname || '/';
    var cacheKey = 'route:' + routePath;
    var cached = viewCache.get(cacheKey);

    try {
      var data = await postStateEndpoint({
        route: routePath,
        query: url.search || '',
        state: store.snapshot(),
        cached: viewCache.hashes()
      });

      if (!data || data.ok === false) {
        if (data && data.redirect && data.redirect !== routePath) {
          return navigate(data.redirect, { replace: true });
        }
        window.location.href = url.href;
        return null;
      }

      if (data.state) {
        store.patch(data.state);
      }
      if (data.cacheState && typeof data.cacheState === 'object') {
        Object.keys(data.cacheState).forEach(function (k) {
          store.persist(k, data.cacheState[k]);
        });
      }
      store.applyStaticPayload(data);

      var html = (typeof data.html === 'string' && data.html.length > 0)
        ? data.html
        : (cached ? cached.html : null);

      if (typeof data.html === 'string' && data.html.length > 0) {
        viewCache.set(cacheKey, {
          html: data.html,
          hash: data.hash || '',
          title: data.title || '',
          page: data.page || '',
          component: data.component || ''
        });
      }

      if (html === null) {
        var retry = await postStateEndpoint({ route: routePath, query: url.search || '', state: store.snapshot(), cached: {} });
        html = retry && retry.html ? retry.html : null;
        if (html) {
          viewCache.set(cacheKey, { html: html, hash: retry.hash || '', title: retry.title || '', page: retry.page || '' });
          store.applyStaticPayload(retry);
          data = retry;
        }
      }

      var appRoot = resolveContainer('#aloft-app');
      if (appRoot && html !== null) {
        applyMountedHtml(appRoot, html, {
          route: routePath,
          page: data.page || (cached && cached.page) || '',
          title: data.title || (cached && cached.title) || document.title
        });
        if (!opts || !opts.fromPopState) {
          var nextUrl = url.pathname + url.search + url.hash;
          if (opts && opts.replace) {
            window.history.replaceState({ aloftRoute: routePath }, '', nextUrl);
          } else if (nextUrl !== window.location.pathname + window.location.search + window.location.hash) {
            window.history.pushState({ aloftRoute: routePath }, '', nextUrl);
          }
        }
        if (url.hash) {
          var anchor = document.getElementById(url.hash.slice(1));
          if (anchor) anchor.scrollIntoView({ behavior: 'smooth' });
        } else {
          window.scrollTo({ top: 0, behavior: 'instant' });
        }
        document.dispatchEvent(new CustomEvent('aloft:navigated', {
          detail: { route: routePath, page: data.page, cacheHit: !!data.cacheHit }
        }));
      }
      return data;
    } catch (_) {
      window.location.href = url.href;
      return null;
    }
  }

  // Automatic client-side SPA interception for all Aloft Link elements & internal anchors
  document.addEventListener('click', function (e) {
    if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
    var link = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    if (!link) return;
    if (link.hasAttribute('download') || link.getAttribute('target') === '_blank' || link.getAttribute('data-aloft-reload') === 'true') return;
    var href = link.getAttribute('href');
    if (!href || href.charAt(0) === '#' || href.indexOf('mailto:') === 0 || href.indexOf('tel:') === 0) return;
    var isInternal = link.getAttribute('data-aloft-link') === 'true' || (href.charAt(0) === '/' && href.charAt(1) !== '/');
    if (!isInternal) return;
    e.preventDefault();
    router.push(href);
  });

  window.addEventListener('popstate', function () {
    navigate(window.location.pathname + window.location.search + window.location.hash, { fromPopState: true });
  });

  function seedInitialPageCache() {
    var appRoot = document.getElementById('aloft-app');
    if (!appRoot) return;
    var route = appRoot.getAttribute('data-aloft-route') || window.location.pathname || '/';
    var hash = appRoot.getAttribute('data-aloft-hash') || '';
    var page = appRoot.getAttribute('data-aloft-page') || '';
    viewCache.set('route:' + route, {
      html: appRoot.innerHTML,
      hash: hash,
      title: document.title,
      page: page
    });
    syncAllBindings();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', seedInitialPageCache);
  } else {
    seedInitialPageCache();
  }

  // === 6. Dev-Mode Hot Module Reload (only active when DebugServer injects window.__aloftDev = true) ===
  if (window.__aloftDev === true && typeof window.setInterval === 'function') {
    var activeHmrVersion = Number(window.__aloftHmrVersion || 1);
    var hmrInFlight = false;
    window.setInterval(function () {
      if (hmrInFlight || document.hidden) return;
      hmrInFlight = true;
      fetch('/__aloft/hmr', { cache: 'no-store' })
        .then(function (r) { return r.ok ? r.json() : null; })
        .then(function (info) {
          if (info && typeof info.version === 'number' && info.version > activeHmrVersion) {
            activeHmrVersion = info.version;
            viewCache.clear();
            // Reload compiled updates bundle while preserving Aloft.store reactive state
            var script = document.createElement('script');
            script.src = '/__aloft/updates.js?v=' + activeHmrVersion;
            script.onload = function () {
              router.replace(router.current());
            };
            script.onerror = function () {
              router.replace(router.current());
            };
            document.head.appendChild(script);
          }
        })
        .catch(function () { })
        .finally(function () { hmrInFlight = false; });
    }, 1000);
  }

  // === 7. Dynamic Cross-Platform Capabilities Registry ===
  var capabilityMap = new Map();
  var capabilityListeners = new Map();
  var capabilities = {
    register: function (id, impl) {
      if (!id || !impl) return;
      capabilityMap.set(String(id), impl);
    },
    has: function (id) {
      return capabilityMap.has(String(id));
    },
    get: function (id) {
      return capabilityMap.get(String(id)) || null;
    },
    list: function () {
      var out = [];
      capabilityMap.forEach(function (impl, id) {
        var avail = typeof impl.isAvailable === 'function' ? !!impl.isAvailable() : true;
        out.push({ id: id, available: avail, actions: Object.keys(impl).filter(function (k) { return typeof impl[k] === 'function'; }) });
      });
      return out;
    },
    invoke: async function (id, action, params) {
      var cap = capabilityMap.get(String(id));
      if (!cap) throw new Error('Aloft capability not registered: ' + id);
      var fn = cap[String(action)];
      if (typeof fn !== 'function') throw new Error('Aloft capability action not found: ' + id + '.' + action);
      return await fn.call(cap, params || {});
    },
    on: function (id, event, fn) {
      if (typeof fn !== 'function') return function () {};
      var key = String(id) + '::' + String(event);
      if (!capabilityListeners.has(key)) capabilityListeners.set(key, new Set());
      capabilityListeners.get(key).add(fn);
      return function () {
        var s = capabilityListeners.get(key);
        if (s) s.delete(fn);
      };
    },
    emit: function (id, event, data, fromRemote) {
      var key = String(id) + '::' + String(event);
      var wild = String(id) + '::*';
      [key, wild].forEach(function (k) {
        var set = capabilityListeners.get(k);
        if (set) set.forEach(function (fn) { try { fn(data, event); } catch (_) {} });
      });
      if (!fromRemote && window.Aloft && window.Aloft.ws && typeof window.Aloft.ws.send === 'function') {
        window.Aloft.ws.send({ type: 'capabilityEvent', capability: id, event: event, data: data });
      }
    }
  };

  var nativeProxy = typeof Proxy === 'function'
    ? new Proxy({}, {
        get: function (_t, prop) { return capabilityMap.get(String(prop)); },
        has: function (_t, prop) { return capabilityMap.has(String(prop)); }
      })
    : {};

  var Aloft = {
    __initialized: true,
    version: '1.0.0',
    endpoints: endpoints,
    store: store,
    cache: viewCache,
    router: router,
    capabilities: capabilities,
    native: nativeProxy,
    mount: mount,
    goto: function (path, opts) { return router.push(path, opts); },
    navigate: function (path, opts) { return router.push(path, opts); },
    onStaticChange: function (keyOrCallback, cb) { return store.onStaticChange(keyOrCallback, cb); },
    syncBindings: syncAllBindings
  };

  window.Aloft = Aloft;
  window.mount = mount;
})();
