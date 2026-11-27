package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.supporting.DynamicMountableComponent;
import io.extendedweb.aloft.lib.lang.supporting.MountPoint;
import io.extendedweb.aloft.lib.lang.supporting.MountableComponent;
import com.fortrow.jflux.todash.__;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class _AloftPage implements AloftPageImpl {

    private String path = "/";
    private String favicon = null;
    private String title = null;
    private String themeName = null;
    private String layoutName = null;
    private Map<String, String> meta = Collections.emptyMap();
    private List<String> middlewareNames = Collections.emptyList();
    private MountableComponent root;

    public _AloftPage(String favicon, String title, String path) {
        this.favicon = favicon;
        this.title = title;
        this.path = path == null ? "/" : path;
        this.root = buildTree();
    }

    public _AloftPage(
            String favicon,
            String title,
            String path,
            String themeName,
            String layoutName,
            Map<String, String> meta,
            List<String> middlewareNames
    ) {
        this.favicon = favicon;
        this.title = title;
        this.path = path == null ? "/" : path;
        this.themeName = themeName;
        this.layoutName = layoutName;
        this.meta = meta == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(meta));
        this.middlewareNames = middlewareNames == null ? Collections.emptyList() : List.copyOf(middlewareNames);
        this.root = buildTree();
    }

    protected abstract MountableComponent buildTree();

    public AloftComponent getFromPath(String... ids) {
        return this.root;
    }

    public MountableComponent root() {
        return this.root;
    }

    public String getPath() {
        return path;
    }

    public String getTitle() {
        return title;
    }

    public String getFavicon() {
        return favicon;
    }

    public String getThemeName() {
        return themeName;
    }

    public String getLayoutName() {
        return layoutName;
    }

    public Map<String, String> getMeta() {
        return meta;
    }

    public List<String> getMiddlewareNames() {
        return middlewareNames;
    }

    protected MountableComponent page(Object... comp) {
        if (comp == null || comp.length == 0 || !__.isset(comp[0])) {
            return new MountableComponent() {
                @Override
                protected ArrayList<AloftComponent> build() {
                    return new ArrayList<>();
                }
            };
        }
        return mountable(comp);
    }

    protected MountableComponent mountable(Object... comp) {
        if (comp == null || comp.length == 0 || !__.isset(comp[0])) {
            return new MountableComponent() {
                @Override
                protected ArrayList<AloftComponent> build() {
                    return new ArrayList<>();
                }
            };
        }
        return new MountableComponent() {
            @Override
            protected ArrayList<AloftComponent> build() {
                ArrayList<AloftComponent> builder = new ArrayList<>();
                for (Object item : comp) {
                    if (item == null) continue;
                    if (item instanceof DynamicMountableComponent) {
                        AloftComponent[] mountableComponents = constructAll(new Class<?>[]{MountPoint.class});
                        builder.addAll(Arrays.asList(mountableComponents));
                    } else if (item instanceof AloftComponent aloftComponent) {
                        builder.add(aloftComponent);
                    } else if (item instanceof Class<?> clazz) {
                        AloftComponent[] mountableComponents = constructAll(new Class<?>[]{clazz});
                        builder.addAll(Arrays.asList(mountableComponents));
                    }
                }
                return builder;
            }
        };
    }

    private AloftComponent[] constructAll(Class<?>[] classes) {
        ArrayList<AloftComponent> components = new ArrayList<>();
        for (Class<?> clazz : classes) {
            if (clazz == null) continue;
            try {
                Constructor<?> construct = clazz.getConstructor();
                components.add((AloftComponent) construct.newInstance());
            } catch (Exception e) {
                throw new IllegalStateException("Failed to instantiate component class " + clazz.getName(), e);
            }
        }
        return components.toArray(new AloftComponent[0]);
    }

}
