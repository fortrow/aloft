package io.extendedweb.aloft.lib.application.config;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.util.*;

/**
 * Collection of configured Aloft modules parsed from {@code settings.json}.
 *
 * <p>Supports both map form:
 * <pre>{@code
 * "modules": {
 *   "@extendedweb/websockets": "^1.0.0",
 *   "my-camera": { "path": "./modules/camera", "config": { "hd": true } }
 * }
 * }</pre>
 * and array form:
 * <pre>{@code
 * "modules": [
 *   { "id": "@extendedweb/websockets", "version": "^1.0.0" }
 * ]
 * }</pre>
 */
public class ModuleList {

    private final List<Module> modules = new ArrayList<>();
    private String registryUrl = "https://registry.extendedweb.io";
    private String modulesDir = "aloft_modules";

    public ModuleList() {
    }

    public void add(Module module) {
        if (module != null && module.getId() != null && !module.getId().isBlank()) {
            modules.add(module);
        }
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<Module> getEnabledModules() {
        List<Module> out = new ArrayList<>();
        for (Module m : modules) {
            if (m.isEnabled()) out.add(m);
        }
        return Collections.unmodifiableList(out);
    }

    public Optional<Module> findById(String id) {
        if (id == null) return Optional.empty();
        for (Module m : modules) {
            if (id.equals(m.getId())) return Optional.of(m);
        }
        return Optional.empty();
    }

    public String getRegistryUrl() { return registryUrl; }
    public void setRegistryUrl(String registryUrl) {
        if (registryUrl != null && !registryUrl.isBlank()) this.registryUrl = registryUrl;
    }

    public String getModulesDir() { return modulesDir; }
    public void setModulesDir(String modulesDir) {
        if (modulesDir != null && !modulesDir.isBlank()) this.modulesDir = modulesDir;
    }

    public boolean isEmpty() {
        return modules.isEmpty();
    }

    public static ModuleList fromJson(Object rawModules, Object rawRegistry) {
        ModuleList list = new ModuleList();
        if (rawRegistry instanceof String s && !s.isBlank()) {
            list.setRegistryUrl(s);
        } else if (rawRegistry instanceof JSONObject regObj) {
            if (regObj.get("url") instanceof String u) list.setRegistryUrl(u);
            if (regObj.get("dir") instanceof String d) list.setModulesDir(d);
        }

        if (rawModules instanceof JSONObject map) {
            for (Object keyObj : map.keySet()) {
                if (keyObj == null) continue;
                String id = keyObj.toString();
                Object val = map.get(keyObj);
                if (val instanceof String s) {
                    list.add(Module.fromSimpleVersion(id, s));
                } else if (val instanceof JSONObject obj) {
                    list.add(Module.fromJsonObject(id, obj));
                }
            }
        } else if (rawModules instanceof JSONArray arr) {
            for (Object item : arr) {
                if (item instanceof String s) {
                    list.add(Module.fromSimpleVersion(s, "*"));
                } else if (item instanceof JSONObject obj) {
                    list.add(Module.fromJsonObject(null, obj));
                }
            }
        }
        return list;
    }
}
