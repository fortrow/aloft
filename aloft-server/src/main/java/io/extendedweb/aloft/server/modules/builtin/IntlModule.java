package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-party Internationalization, Translation &amp; Bi-Directional (RTL/LTR) Text module
 * ({@code @extendedweb/intl}) spanning JVM, Browser ({@code Intl.*} + {@code document.dir}),
 * Rust, Android, and iOS.
 */
public class IntlModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/intl";
    private static final Set<String> RTL_LANGS = Set.of("ar", "he", "iw", "fa", "ur", "ps", "sd", "yi", "ji", "dv", "ku", "ug");

    private volatile String activeLocale = "en-US";
    private final Map<String, Map<String, String>> catalogs = new ConcurrentHashMap<>();

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Intl")
                .description("Translations, RTL/LTR bi-directional text isolation, pluralization, and locale formatting")
                .author("ExtendedWeb")
                .keyword("intl")
                .keyword("i18n")
                .keyword("rtl")
                .keyword("bidi")
                .build();
    }

    @Override
    public void onLoad(AloftModuleContext context) {
        super.onLoad(context);
        if (context != null) {
            String def = context.getConfigString("defaultLocale", "en-US");
            if (def != null && !def.isBlank()) this.activeLocale = def;
        }
    }

    public static boolean isRtlLocale(String localeTag) {
        if (localeTag == null || localeTag.isBlank()) return false;
        String base = localeTag.trim().toLowerCase(Locale.ROOT).split("[-_]")[0];
        return RTL_LANGS.contains(base);
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new IntlBridge(this));
    }

    public static final class IntlBridge extends AloftPlatformBridge {
        private final IntlModule owner;

        IntlBridge(IntlModule owner) { this.owner = owner; }

        @Override public String getCapabilityId() { return "intl"; }
        @Override public String getAloftClassName() { return "Intl"; }
        @Override public String getDescription() { return "Translations, RTL/LTR bidi isolation, pluralization, and locale formatting"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("setLocale").description("Set active locale tag (e.g. 'en-US', 'ar-SA', 'he-IL')").param("locale", "string", true, "BCP-47 locale tag").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("getLocale").description("Get active locale and text direction").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("loadCatalog").description("Register translation key-value entries for a locale").param("locale", "string", true, "Locale tag").param("entries", "object", true, "Map of key -> message").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("t").description("Translate a key with optional {param} interpolation").param("key", "string", true, "Translation key").param("params", "object", false, "Interpolation map").param("locale", "string", false, "Locale override").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("direction").description("Return 'rtl' or 'ltr' for a locale tag").param("locale", "string", false, "Locale tag").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("isRtl").description("Return true if the locale uses right-to-left script").param("locale", "string", false, "Locale tag").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("wrapBidi").description("Wrap text in Unicode bidi isolate characters (RLI/LRI + PDI)").param("text", "string", true, "Input text").param("locale", "string", false, "Locale or 'rtl'/'ltr'").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("stripBidi").description("Strip Unicode bidi control/isolate characters from text").param("text", "string", true, "Input text").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("plural").description("Select zero/one/other form based on count").param("count", "number", true, "Item count").param("one", "string", true, "Singular template").param("other", "string", true, "Plural template").param("zero", "string", false, "Zero template").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("formatNumber").description("Format a number for a locale").param("value", "number", true, "Numeric value").param("locale", "string", false, "Locale tag").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("formatCurrency").description("Format a currency amount for a locale").param("value", "number", true, "Amount").param("currency", "string", true, "ISO 4217 currency code (e.g. USD, EUR)").param("locale", "string", false, "Locale tag").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("formatDate").description("Format an epoch millisecond timestamp for a locale").param("epochMs", "number", true, "Unix timestamp in ms").param("locale", "string", false, "Locale tag").returns("string").async(false).build()
            );
        }

        @Override
        @SuppressWarnings("unchecked")
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            String loc = params != null && params.get("locale") != null ? String.valueOf(params.get("locale")) : owner.activeLocale;
            return switch (action) {
                case "setLocale" -> {
                    owner.activeLocale = loc;
                    String dir = isRtlLocale(loc) ? "rtl" : "ltr";
                    yield Map.of("ok", true, "locale", loc, "direction", dir, "rtl", "rtl".equals(dir));
                }
                case "getLocale" -> {
                    String dir = isRtlLocale(owner.activeLocale) ? "rtl" : "ltr";
                    yield Map.of("locale", owner.activeLocale, "direction", dir, "rtl", "rtl".equals(dir));
                }
                case "loadCatalog" -> {
                    Map<String, String> target = owner.catalogs.computeIfAbsent(loc.toLowerCase(Locale.ROOT), k -> new ConcurrentHashMap<>());
                    int added = 0;
                    if (params != null && params.get("entries") instanceof Map<?, ?> m) {
                        for (Map.Entry<?, ?> e : m.entrySet()) {
                            if (e.getKey() != null && e.getValue() != null) {
                                target.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                                added++;
                            }
                        }
                    }
                    yield Map.of("ok", true, "locale", loc, "count", added);
                }
                case "t" -> {
                    String key = String.valueOf(params.getOrDefault("key", ""));
                    String msg = lookupTranslation(loc, key);
                    if (params.get("params") instanceof Map<?, ?> vars) {
                        for (Map.Entry<?, ?> e : vars.entrySet()) {
                            msg = msg.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
                        }
                    }
                    yield msg;
                }
                case "direction" -> isRtlLocale(loc) ? "rtl" : "ltr";
                case "isRtl" -> isRtlLocale(loc);
                case "wrapBidi" -> {
                    String text = String.valueOf(params.getOrDefault("text", ""));
                    boolean rtl = "rtl".equalsIgnoreCase(loc) || isRtlLocale(loc);
                    char isolate = rtl ? '\u2067' : '\u2066'; // RLI or LRI
                    yield isolate + text + '\u2069'; // PDI
                }
                case "stripBidi" -> String.valueOf(params.getOrDefault("text", ""))
                        .replaceAll("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]", "");
                case "plural" -> {
                    double count = params.get("count") instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(params.getOrDefault("count", "0")));
                    String tmpl;
                    if (count == 0 && params.get("zero") != null) tmpl = String.valueOf(params.get("zero"));
                    else if (count == 1) tmpl = String.valueOf(params.getOrDefault("one", "{count}"));
                    else tmpl = String.valueOf(params.getOrDefault("other", "{count}"));
                    String cStr = (count == Math.rint(count)) ? String.valueOf((long) count) : String.valueOf(count);
                    yield tmpl.replace("{count}", cStr);
                }
                case "formatNumber" -> {
                    double v = params.get("value") instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(params.getOrDefault("value", "0")));
                    yield NumberFormat.getNumberInstance(Locale.forLanguageTag(loc)).format(v);
                }
                case "formatCurrency" -> {
                    double v = params.get("value") instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(params.getOrDefault("value", "0")));
                    String cur = String.valueOf(params.getOrDefault("currency", "USD")).toUpperCase(Locale.ROOT);
                    NumberFormat nf = NumberFormat.getCurrencyInstance(Locale.forLanguageTag(loc));
                    nf.setCurrency(Currency.getInstance(cur));
                    yield nf.format(v);
                }
                case "formatDate" -> {
                    long ms = params.get("epochMs") instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(params.getOrDefault("epochMs", "0")));
                    DateTimeFormatter fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(loc));
                    yield fmt.format(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC));
                }
                default -> throw new UnsupportedOperationException("Unknown intl action: " + action);
            };
        }

        private String lookupTranslation(String loc, String key) {
            String norm = loc == null ? "en-us" : loc.toLowerCase(Locale.ROOT);
            Map<String, String> exact = owner.catalogs.get(norm);
            if (exact != null && exact.containsKey(key)) return exact.get(key);
            String base = norm.split("[-_]")[0];
            Map<String, String> langOnly = owner.catalogs.get(base);
            if (langOnly != null && langOnly.containsKey(key)) return langOnly.get(key);
            Map<String, String> fallback = owner.catalogs.get("en-us");
            if (fallback != null && fallback.containsKey(key)) return fallback.get(key);
            return key;
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof Intl !== 'undefined'")
                    .js("""
                          var RTL = { ar: 1, he: 1, fa: 1, ur: 1, ps: 1, sd: 1, yi: 1, dv: 1, ku: 1, ug: 1 };
                          var catalogs = {};
                          var active = (typeof navigator !== 'undefined' && navigator.language) || 'en-US';
                          function isRtl(loc) { return !!RTL[String(loc || active).toLowerCase().split(/[-_]/)[0]]; }
                          return {
                            setLocale: function (p) {
                              active = (p && p.locale) ? String(p.locale) : active;
                              var dir = isRtl(active) ? 'rtl' : 'ltr';
                              if (typeof document !== 'undefined' && document.documentElement) {
                                document.documentElement.setAttribute('lang', active);
                                document.documentElement.setAttribute('dir', dir);
                              }
                              Aloft.capabilities.emit('intl', 'localeChange', { locale: active, direction: dir });
                              return { ok: true, locale: active, direction: dir, rtl: dir === 'rtl' };
                            },
                            getLocale: function () { var d = isRtl(active) ? 'rtl' : 'ltr'; return { locale: active, direction: d, rtl: d === 'rtl' }; },
                            loadCatalog: function (p) {
                              var loc = String((p && p.locale) || active).toLowerCase();
                              catalogs[loc] = Object.assign(catalogs[loc] || {}, (p && p.entries) || {});
                              return { ok: true, locale: loc };
                            },
                            t: function (p) {
                              var loc = String((p && p.locale) || active).toLowerCase();
                              var key = String((p && p.key) || '');
                              var base = loc.split(/[-_]/)[0];
                              var msg = (catalogs[loc] && catalogs[loc][key]) || (catalogs[base] && catalogs[base][key]) || key;
                              var vars = (p && p.params) || {};
                              Object.keys(vars).forEach(function (k) { msg = msg.split('{' + k + '}').join(String(vars[k])); });
                              return msg;
                            },
                            direction: function (p) { return isRtl(p && p.locale) ? 'rtl' : 'ltr'; },
                            isRtl: function (p) { return isRtl(p && p.locale); },
                            wrapBidi: function (p) { return (isRtl(p && p.locale) ? '\\u2067' : '\\u2066') + String((p && p.text) || '') + '\\u2069'; },
                            formatNumber: function (p) { return new Intl.NumberFormat((p && p.locale) || active).format(Number(p && p.value)); },
                            formatCurrency: function (p) { return new Intl.NumberFormat((p && p.locale) || active, { style: 'currency', currency: (p && p.currency) || 'USD' }).format(Number(p && p.value)); }
                          };
                        """)
                    .build();
        }
    }
}
