package io.extendedweb.aloft.server.modules.builtin;

import com.fortrow.jflux.csv.Csv;
import de.siegmar.fastcsv.reader.CsvReader;
import de.siegmar.fastcsv.reader.CsvRecord;
import de.siegmar.fastcsv.writer.CsvWriter;
import io.extendedweb.aloft.lib.modules.*;

import java.io.StringWriter;
import java.nio.file.Path;
import java.util.*;

/**
 * First-party CSV Parser &amp; Writer module ({@code @extendedweb/csv}) powered by **JFlux 1.2.1**
 * ({@link Csv} / FastCSV) with RFC 4180 compliance, header-keyed object parsing, and browser CSV helpers.
 */
public class CsvModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/csv";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft CSV (JFlux)")
                .description("RFC 4180 CSV parsing, object mapping, serialization, and file I/O backed by JFlux FastCSV")
                .author("ExtendedWeb")
                .keyword("csv")
                .keyword("jflux")
                .keyword("data")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new CsvBridge());
    }

    public static final class CsvBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "csv"; }
        @Override public String getAloftClassName() { return "Csv"; }
        @Override public String getDescription() { return "RFC 4180 CSV parsing and writing powered by JFlux FastCSV"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("parse").param("csv", "string", true, "CSV text").param("headers", "boolean", false, "Map rows to objects using first row as keys", true).returns("array").async(false).build(),
                    AloftCapabilityAction.builder("stringify").param("rows", "array", true, "List of row arrays or row objects").param("headers", "array", false, "Optional header row").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("readFile").param("path", "string", true, "Path to CSV file").returns("array").async(false).build(),
                    AloftCapabilityAction.builder("writeFile").param("path", "string", true, "Path to CSV file").param("rows", "array", true, "2D list of string cells").returns("object").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
            return switch (action) {
                case "parse" -> {
                    String raw = String.valueOf(params.getOrDefault("csv", ""));
                    boolean useHeaders = !(params.get("headers") instanceof Boolean b) || b;
                    List<List<String>> rows = new ArrayList<>();
                    try (CsvReader<CsvRecord> reader = CsvReader.builder().ofCsvRecord(raw)) {
                        for (CsvRecord rec : reader) {
                            rows.add(new ArrayList<>(rec.getFields()));
                        }
                    }
                    if (!useHeaders || rows.isEmpty()) yield rows;
                    List<String> keys = rows.get(0);
                    List<Map<String, String>> objects = new ArrayList<>();
                    for (int i = 1; i < rows.size(); i++) {
                        List<String> row = rows.get(i);
                        Map<String, String> obj = new LinkedHashMap<>();
                        for (int c = 0; c < keys.size(); c++) {
                            obj.put(keys.get(c), c < row.size() ? row.get(c) : "");
                        }
                        objects.add(obj);
                    }
                    yield objects;
                }
                case "stringify" -> {
                    StringWriter sw = new StringWriter();
                    List<String> hdrs = new ArrayList<>();
                    if (params.get("headers") instanceof List<?> hList) {
                        for (Object h : hList) hdrs.add(String.valueOf(h));
                    }
                    try (CsvWriter writer = CsvWriter.builder().build(sw)) {
                        List<?> rows = params.get("rows") instanceof List<?> l ? l : List.of();
                        if (!hdrs.isEmpty()) {
                            writer.writeRecord(hdrs);
                        } else if (!rows.isEmpty() && rows.get(0) instanceof Map<?, ?> firstMap) {
                            for (Object k : firstMap.keySet()) hdrs.add(String.valueOf(k));
                            writer.writeRecord(hdrs);
                        }
                        for (Object row : rows) {
                            if (row instanceof Map<?, ?> map) {
                                List<String> vals = new ArrayList<>();
                                for (String h : hdrs) vals.add(map.get(h) == null ? "" : String.valueOf(map.get(h)));
                                writer.writeRecord(vals);
                            } else if (row instanceof List<?> cells) {
                                List<String> vals = new ArrayList<>();
                                for (Object c : cells) vals.add(c == null ? "" : String.valueOf(c));
                                writer.writeRecord(vals);
                            }
                        }
                    }
                    yield sw.toString();
                }
                case "readFile" -> Csv.readAll(Path.of(String.valueOf(params.get("path"))));
                case "writeFile" -> {
                    Path p = Path.of(String.valueOf(params.get("path")));
                    List<List<String>> data = new ArrayList<>();
                    if (params.get("rows") instanceof List<?> rows) {
                        for (Object r : rows) {
                            if (r instanceof List<?> cells) {
                                List<String> row = new ArrayList<>();
                                for (Object c : cells) row.add(c == null ? "" : String.valueOf(c));
                                data.add(row);
                            }
                        }
                    }
                    Csv.writeAll(p, data);
                    yield Map.of("ok", true, "rows", data.size());
                }
                default -> throw new UnsupportedOperationException("Unknown csv action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("true")
                    .js("""
                          function parseCsv(text) {
                            var rows = [], row = [], field = '', inQ = false;
                            for (var i = 0; i < text.length; i++) {
                              var c = text[i];
                              if (inQ) {
                                if (c === '"' && text[i+1] === '"') { field += '"'; i++; }
                                else if (c === '"') inQ = false;
                                else field += c;
                              } else {
                                if (c === '"') inQ = true;
                                else if (c === ',') { row.push(field); field = ''; }
                                else if (c === '\\n' || c === '\\r') {
                                  if (c === '\\r' && text[i+1] === '\\n') i++;
                                  row.push(field); rows.push(row); row = []; field = '';
                                } else field += c;
                              }
                            }
                            if (field.length > 0 || row.length > 0) { row.push(field); rows.push(row); }
                            return rows;
                          }
                          return {
                            parse: function (p) {
                              var rows = parseCsv(String((p && p.csv) || ''));
                              if (p && p.headers === false || rows.length === 0) return rows;
                              var keys = rows[0];
                              return rows.slice(1).map(function (r) { var o = {}; keys.forEach(function (k, idx) { o[k] = r[idx] || ''; }); return o; });
                            },
                            stringify: function (p) {
                              var rows = (p && p.rows) || [];
                              return rows.map(function (r) {
                                return (Array.isArray(r) ? r : Object.values(r)).map(function (v) {
                                  var s = v == null ? '' : String(v);
                                  return /[",\\n\\r]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
                                }).join(',');
                              }).join('\\n');
                            }
                          };
                        """)
                    .build();
        }
    }
}
