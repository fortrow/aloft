package io.extendedweb.aloft.lib.lang.supporting;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;

public class MountPoint extends AloftComponent {

    public MountPoint() {
        super();
    }

    @Override
    public String getName() {
        return "__mount_point__";
    }

    @Override
    public HtmlElement html(AloftTheme theme, ElementMapper mapper) {
        return null;
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        return null;
    }
}
