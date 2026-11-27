package io.extendedweb.aloft.lib.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Laravel Eloquent-inspired collection of {@link AloftModelObject} records.
 */
public class AloftModelCollection implements Iterable<AloftModelObject> {

    private final ArrayList<AloftModelObject> items = new ArrayList<>();

    public AloftModelCollection() { }

    public AloftModelCollection(List<AloftModelObject> records) {
        if (records != null) this.items.addAll(records);
    }

    public void add(AloftModelObject item) {
        if (item != null) this.items.add(item);
    }

    public int size() {
        return items.size();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public AloftModelObject get(int index) {
        return items.get(index);
    }

    public AloftModelObject first() {
        return items.isEmpty() ? null : items.get(0);
    }

    public AloftModelObject last() {
        return items.isEmpty() ? null : items.get(items.size() - 1);
    }

    public List<AloftModelObject> all() {
        return Collections.unmodifiableList(items);
    }

    public AloftModelObject find(Object key) {
        if (key == null) return null;
        for (AloftModelObject item : items) {
            Object itemKey = item.getKey();
            if (Objects.equals(itemKey, key) || (itemKey != null && String.valueOf(itemKey).equals(String.valueOf(key)))) {
                return item;
            }
        }
        return null;
    }

    public List<Object> pluck(String column) {
        ArrayList<Object> values = new ArrayList<>(items.size());
        for (AloftModelObject item : items) {
            values.add(item.get(column));
        }
        return values;
    }

    public AloftModelCollection filter(Predicate<AloftModelObject> predicate) {
        AloftModelCollection filtered = new AloftModelCollection();
        for (AloftModelObject item : items) {
            if (predicate.test(item)) filtered.add(item);
        }
        return filtered;
    }

    public List<Map<String, Object>> toMaps() {
        ArrayList<Map<String, Object>> out = new ArrayList<>(items.size());
        for (AloftModelObject item : items) {
            out.add(item.toMap());
        }
        return out;
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(items.get(i).toJson());
        }
        sb.append("]");
        return sb.toString();
    }

    @Override
    public Iterator<AloftModelObject> iterator() {
        return items.iterator();
    }

    @Override
    public String toString() {
        return toJson();
    }
}
