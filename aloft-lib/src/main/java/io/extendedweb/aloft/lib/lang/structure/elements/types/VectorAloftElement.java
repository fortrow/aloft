package io.extendedweb.aloft.lib.lang.structure.elements.types;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Attributes;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.ParseSettings;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;

import java.io.File;
import java.util.HashMap;
import java.util.Scanner;

public class VectorAloftElement extends AloftElement {

    public VectorAloftElement() { super(); init(); }

    public void setViewBox(String v) { this.vars.replace("view-box", v); }

    public void setSize(String height, String width) {
        this.vars.replace("height", height);
        this.vars.replace("width", width);
    }

    public void setElement(HtmlElement element) { this.vars.replace("element", element); }

    public String getEncodedUrl(AloftTheme theme) {
        String html = create(theme, null).getHtml();
        String b64 = __.b64(html.getBytes());
        String data = "data:image/svg+xml;base64," + b64;
        return "url('" + data + "')";
    }

    public static VectorAloftElement fromFile(File file) throws Exception {
        String svgStr;
        try (Scanner scnr = new Scanner(file)) {
            StringBuilder builder = new StringBuilder();
            while (scnr.hasNextLine()) builder.append(scnr.nextLine());
            svgStr = builder.toString();
        }

        VectorAloftElement element = new VectorAloftElement() {
            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                Object rawEl = var("element");
                HtmlElement svg = (rawEl instanceof HtmlElement h) ? h : createElement("svg");
                svg.addAttribute("xmlns", "http://www.w3.org/2000/svg");
                svg.addAttribute("xmlns:xlink", "http://www.w3.org/1999/xlink");
                svg.addAttribute("version", "1.1");
                Object vb = var("view-box");
                if (vb != null) svg.addAttribute("viewBox", String.valueOf(vb));
                Object w = var("width");
                if (w != null) svg.addAttribute("width", String.valueOf(w));
                Object h = var("height");
                if (h != null) svg.addAttribute("height", String.valueOf(h));
                return svg;
            }
        };

        Parser p = Parser.htmlParser();
        p.settings(new ParseSettings(true, true));
        Document _svg = p.parseInput(svgStr, "/");
        Element svg = _svg.selectFirst("svg");
        Attributes attrs = svg.attributes();
        element.setSize(attrs.get("height"), attrs.get("width"));
        element.setViewBox(attrs.getIgnoreCase("viewBox"));
        HtmlElement el = createElement("svg", element.id(), "__vector__");
        iterate(svg, el);
        element.setElement(el);
        return element;
    }

    public static VectorAloftElement fromFile(File file, HashMap<String, String> dynamicVars) throws Exception {
        String svgStr;
        try (Scanner scnr = new Scanner(file)) {
            StringBuilder builder = new StringBuilder();
            while (scnr.hasNextLine()) builder.append(scnr.nextLine());
            svgStr = builder.toString();
        }

        VectorAloftElement element = new VectorAloftElement() {
            @Override
            public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
                Object rawEl = var("element");
                HtmlElement svg = (rawEl instanceof HtmlElement h) ? h : createElement("svg");
                svg.addAttribute("xmlns", "http://www.w3.org/2000/svg");
                svg.addAttribute("xmlns:xlink", "http://www.w3.org/1999/xlink");
                svg.addAttribute("version", "1.1");
                Object vb = var("view-box");
                if (vb != null) svg.addAttribute("viewBox", String.valueOf(vb));
                Object w = var("width");
                if (w != null) svg.addAttribute("width", String.valueOf(w));
                Object h = var("height");
                if (h != null) svg.addAttribute("height", String.valueOf(h));
                return svg;
            }
        };

        Parser p = Parser.htmlParser();
        p.settings(new ParseSettings(true, true));
        Document _svg = p.parseInput(svgStr, "/");
        Element svg = _svg.selectFirst("svg");
        Attributes attrs = svg.attributes();
        element.setSize(attrs.get("height"), attrs.get("width"));
        element.setViewBox(attrs.getIgnoreCase("viewBox"));
        HtmlElement el = createElement("svg", element.id(), "__vector__");
        iterate(svg, el, dynamicVars);
        element.setElement(el);
        return element;
    }

    private static void iterate(Element el, HtmlElement element) {
        Elements children = el.children();
        for (Element child : children) {
            HtmlElement childEl = createElement(child.tagName(), "", "__vector__");
            for (Attribute attr : child.attributes()) {
                childEl.addAttribute(attr.getKey(), attr.getValue());
            }
            iterate(child, childEl);
            element.addChild(childEl);
        }
    }

    private static void iterate(Element el, HtmlElement element, HashMap<String, String> vars) {
        Elements children = el.children();
        for (Element child : children) {
            HtmlElement childEl = createElement(child.tagName(), "", "__vector__");
            for (Attribute attr : child.attributes()) {
                if (attr.getKey().indexOf("d-") == 0) {
                    String val = vars.getOrDefault(attr.getValue(), "");
                    if (__.empty(val)) continue;
                    childEl.addAttribute(attr.getKey().replace("d-", ""), val);
                } else {
                    childEl.addAttribute(attr.getKey(), attr.getValue());
                }
            }
            iterate(child, childEl, vars);
            element.addChild(childEl);
        }
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("span");
        applyVariantProps("variant", "size");
        applyStyle("root", VectorAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object prebuilt = var("element");
        HtmlElement svg = (prebuilt instanceof HtmlElement h) ? h : createElement("svg");
        applyStyle("svg", VectorAloftElement.class, svg, theme);
        svg.addAttribute("xmlns", "http://www.w3.org/2000/svg", true);

        Object vbVal = var("viewBox") != null ? var("viewBox") : var("view-box");
        String viewBox = (vbVal != null && !String.valueOf(vbVal).isBlank()) ? String.valueOf(vbVal) : "0 0 24 24";
        svg.addAttribute("viewBox", viewBox, true);

        Object widthVal = var("width");
        if (widthVal != null && !String.valueOf(widthVal).isBlank()) {
            svg.addAttribute("width", String.valueOf(widthVal), true);
        }
        Object heightVal = var("height");
        if (heightVal != null && !String.valueOf(heightVal).isBlank()) {
            svg.addAttribute("height", String.valueOf(heightVal), true);
        }

        Object fillVal = var("fill");
        svg.addAttribute("fill", (fillVal != null && !String.valueOf(fillVal).isBlank()) ? String.valueOf(fillVal) : "currentColor", true);

        Object strokeVal = var("stroke");
        if (strokeVal != null && !String.valueOf(strokeVal).isBlank()) {
            svg.addAttribute("stroke", String.valueOf(strokeVal), true);
        }
        Object strokeWidthVal = var("strokeWidth");
        if (strokeWidthVal != null && !String.valueOf(strokeWidthVal).isBlank()) {
            svg.addAttribute("stroke-width", String.valueOf(strokeWidthVal), true);
        }

        Object titleVal = var("title");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            svg.addAttribute("role", "img", true);
            svg.addAttribute("aria-label", String.valueOf(titleVal), true);
            HtmlElement titleEl = createElement("title");
            titleEl.addChild(new Content(String.valueOf(titleVal)));
            svg.addChild(titleEl);
        } else {
            svg.addAttribute("aria-hidden", "true", true);
        }

        Object dVal = var("d") != null ? var("d") : var("path");
        if (dVal != null && !String.valueOf(dVal).isBlank()) {
            HtmlElement pathEl = createElement("path");
            pathEl.addAttribute("d", String.valueOf(dVal), true);
            svg.addChild(pathEl);
        }

        root.addChild("svg", svg);
        return root;
    }

    @Override protected String name() { return "__vector__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("viewBox", T.string());
        props.put("view-box", T.string());
        props.put("width", T.dynamic());
        props.put("height", T.dynamic());
        props.put("path", T.string());
        props.put("d", T.string());
        props.put("fill", T.string());
        props.put("stroke", T.string());
        props.put("strokeWidth", T.dynamic());
        props.put("title", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("element", T.dynamic());
        return props;
    }
}
