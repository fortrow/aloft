package io.extendedweb.aloft.lib.lang.supporting;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftRoot;
import io.extendedweb.aloft.lib.lang.structure.elements.types.ContainerAloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.types.FilledAloftElement;
import com.fortrow.jflux.todash.__;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;

public abstract class MountableComponent extends AloftComponent {

    private DynamicMountableComponent slot = null;
    private ArrayList<AloftComponent> components = new ArrayList<>();

    public MountableComponent() {
        super();
        try {
            components = build();
            for (AloftComponent component : components) addChild(component);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public MountableComponent(AloftComponent base) {
        super();
        try {
            components.add(base);
            addChild(base);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public HtmlElement html(AloftTheme theme, ElementMapper mapper, HashMap<String, Object> properties) {
        resetProperties(properties);
        return create(theme, mapper);
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = (new FilledAloftElement()).html(theme, mapper);
        try {
            for (AloftComponent component : children) {
                if (component == null) continue;
                HtmlElement rendered = component.html(theme, mapper);
                if (rendered != null) {
                    root.addChild(rendered);
                }
            }
            return root;
        } catch (Exception e) {
            e.printStackTrace();
        }
        return root;
    }

    @Override
    public String getName() {
        return "__mountable__";
    }

    protected abstract ArrayList<AloftComponent> build() throws InvocationTargetException, InstantiationException, IllegalAccessException, NoSuchMethodException;

    public void appendComponent(AloftComponent component) {
        this.components.add(component);
    }

//    public HtmlElement get(List<String> arr, HtmlElement root) {
//        String current = null;
//        if(arr.size() > 0) current = arr.get(0);
//        MountableComponent toMount = (__.isset(current)) ? slot.getActive(current) : null;
//        if(components.size() == 1) return components.get(0).html(null);
//        for(int i=0; i< components.size(); i++) {
//            AloftComponent component = components.get(i);
//            if(__.isset(toMount) && component instanceof MountPoint) {
//                arr.remove(0);
//                root.addChild(toMount.get(arr, toMount.html(null)));
//            } else {
//                root.addChild(component.html(null));
//            }
//        }
//        return root;
//    }

    public MountPoint createSlot(boolean append) {
        if(append) appendComponent(createSlot());
        return createSlot();
    }

    public MountPoint createSlot() {
        return new MountPoint();
    }
//
//    public MountableComponent createInlineComponent(AloftComponent component, boolean append) {
//        MountableComponent mountable = new MountableComponent() {
//            @Override
//            public String getName() {
//                return component.getName();
//            }
//        };git
//        if(append) this.components.add(mountable);
//        return mountable;
//    }

//    public MountableComponent createInlineComponent(AloftComponent component) {
//        return createInlineComponent(component, false);
//    }
//
//    public void appendMountables(MountableComponent component) {
//        this.child.addComponent(component);
//    }

}
