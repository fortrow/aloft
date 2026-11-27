package io.extendedweb.aloft.lib.lang.supporting;

import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import com.fortrow.jflux.encoding.BaseX;
import com.fortrow.jflux.crypto.builtin.SHA;

import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;

public abstract class DynamicMountableComponent extends AloftComponent {

    private HashMap<String, MountableComponent> map = new HashMap<>();

    public DynamicMountableComponent(MountableComponent initial) {
        super();
//        map.put(initial.getId(), initial);
    }

    public void addComponent(MountableComponent component) {
        if(map.containsKey(component.getId())) return;
        map.put(component.getId(), component);
    }

    public MountableComponent active(String name) {
        String id = BaseX.encode64(SHA.Bites.getSha1(name));
        if(map.containsKey(id)) return map.get(id);
        return null;
    }

    @Override
    public String getName() {
        return "__mountable_component__";
    }
}
