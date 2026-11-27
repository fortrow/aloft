package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.StringReader;
import java.util.*;

/**
 * First-party XXE-Hardened XML Parser, Serializer &amp; XPath module ({@code @extendedweb/xml}).
 */
public class XmlModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/xml";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft XML")
                .description("XXE-hardened XML parsing, DOM serialization, XPath evaluation, and validation")
                .author("ExtendedWeb")
                .keyword("xml")
                .keyword("xpath")
                .build();
    }

    public static Document parseSecureDom(String xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        DocumentBuilder db = dbf.newDocumentBuilder();
        return db.parse(new InputSource(new StringReader(xml)));
    }

    public static Map<String, Object> elementToMap(Element el) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("tag", el.getTagName());
        NamedNodeMap attrs = el.getAttributes();
        Map<String, String> attrMap = new LinkedHashMap<>();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            attrMap.put(a.getNodeName(), a.getNodeValue());
        }
        node.put("attributes", attrMap);

        StringBuilder directText = new StringBuilder();
        List<Map<String, Object>> children = new ArrayList<>();
        NodeList list = el.getChildNodes();
        for (int i = 0; i < list.getLength(); i++) {
            Node child = list.item(i);
            if (child instanceof Element ce) {
                children.add(elementToMap(ce));
            } else if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
                directText.append(child.getTextContent());
            }
        }
        node.put("text", directText.toString().trim());
        node.put("children", children);
        return node;
    }

    @SuppressWarnings("unchecked")
    public static String stringifyNode(Object data, String fallbackTag) {
        if (data instanceof Map<?, ?> map && map.containsKey("tag")) {
            String tag = String.valueOf(map.get("tag"));
            StringBuilder sb = new StringBuilder("<").append(tag);
            if (map.get("attributes") instanceof Map<?, ?> attrs) {
                for (Map.Entry<?, ?> e : attrs.entrySet()) {
                    sb.append(' ').append(e.getKey()).append("=\"").append(escapeXml(String.valueOf(e.getValue()))).append('"');
                }
            }
            String text = map.get("text") != null ? String.valueOf(map.get("text")) : "";
            List<?> children = map.get("children") instanceof List<?> l ? l : List.of();
            if (text.isEmpty() && children.isEmpty()) {
                return sb.append("/>").toString();
            }
            sb.append('>').append(escapeXml(text));
            for (Object c : children) sb.append(stringifyNode(c, "item"));
            return sb.append("</").append(tag).append('>').toString();
        }
        String tag = (fallbackTag == null || fallbackTag.isBlank()) ? "root" : fallbackTag;
        if (data instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("<").append(tag).append('>');
            for (Map.Entry<?, ?> e : map.entrySet()) {
                sb.append(stringifyNode(e.getValue(), String.valueOf(e.getKey())));
            }
            return sb.append("</").append(tag).append('>').toString();
        }
        if (data instanceof List<?> list) {
            StringBuilder sb = new StringBuilder("<").append(tag).append('>');
            for (Object item : list) sb.append(stringifyNode(item, "item"));
            return sb.append("</").append(tag).append('>').toString();
        }
        return "<" + tag + ">" + escapeXml(data == null ? "" : String.valueOf(data)) + "</" + tag + ">";
    }

    public static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new XmlBridge());
    }

    public static final class XmlBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "xml"; }
        @Override public String getAloftClassName() { return "Xml"; }
        @Override public String getDescription() { return "XXE-hardened XML parser, serializer, and XPath query engine"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("parse").param("xml", "string", true, "XML text").returns("object").async(false).build(),
                    AloftCapabilityAction.builder("stringify").param("data", "object", true, "Map or XML node").param("rootTag", "string", false, "Root tag name", "root").returns("string").async(false).build(),
                    AloftCapabilityAction.builder("xpath").param("xml", "string", true, "XML text").param("expression", "string", true, "XPath query").returns("array").async(false).build(),
                    AloftCapabilityAction.builder("validate").param("xml", "string", true, "XML text").returns("boolean").async(false).build(),
                    AloftCapabilityAction.builder("escape").param("text", "string", true, "Raw text").returns("string").async(false).build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
            return switch (action) {
                case "parse" -> elementToMap(parseSecureDom(String.valueOf(params.getOrDefault("xml", ""))).getDocumentElement());
                case "stringify" -> stringifyNode(params.get("data"), String.valueOf(params.getOrDefault("rootTag", "root")));
                case "xpath" -> {
                    Document doc = parseSecureDom(String.valueOf(params.getOrDefault("xml", "")));
                    String expr = String.valueOf(params.getOrDefault("expression", ""));
                    NodeList nl = (NodeList) XPathFactory.newInstance().newXPath().evaluate(expr, doc, XPathConstants.NODESET);
                    List<String> out = new ArrayList<>();
                    for (int i = 0; i < nl.getLength(); i++) out.add(nl.item(i).getTextContent());
                    yield out;
                }
                case "validate" -> {
                    try { parseSecureDom(String.valueOf(params.getOrDefault("xml", ""))); yield true; }
                    catch (Exception e) { yield false; }
                }
                case "escape" -> escapeXml(String.valueOf(params.getOrDefault("text", "")));
                default -> throw new UnsupportedOperationException("Unknown xml action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof DOMParser !== 'undefined'")
                    .js("""
                          return {
                            validate: function (p) {
                              var doc = new DOMParser().parseFromString(String((p && p.xml) || ''), 'application/xml');
                              return !doc.querySelector('parsererror');
                            },
                            xpath: function (p) {
                              var doc = new DOMParser().parseFromString(String((p && p.xml) || ''), 'application/xml');
                              var res = doc.evaluate(String((p && p.expression) || ''), doc, null, XPathResult.ORDERED_NODE_SNAPSHOT_TYPE, null);
                              var out = [];
                              for (var i = 0; i < res.snapshotLength; i++) out.push(res.snapshotItem(i).textContent);
                              return out;
                            }
                          };
                        """)
                    .build();
        }
    }
}
