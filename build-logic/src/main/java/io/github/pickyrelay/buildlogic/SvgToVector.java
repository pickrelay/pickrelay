package io.github.pickyrelay.buildlogic;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Turns a brand icon drawn with {@code <path>} elements only into an Android VectorDrawable.
 * Anything it does not understand is an error, so a brand never ships an icon that silently lost a part.
 */
public final class SvgToVector {
    private static final Pattern PATH_DATA = Pattern.compile("[MmLlHhVvCcSsQqTtAaZz0-9eE+\\-.,\\s]+");
    private static final Pattern COLOR = Pattern.compile("#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})");
    private static final Set<String> IGNORED_ELEMENTS = Set.of("title", "desc");
    private static final Set<String> ROOT_ATTRIBUTES = Set.of("xmlns", "width", "height", "viewBox", "version", "fill");
    private static final Set<String> PATH_ATTRIBUTES = Set.of("d", "fill", "fill-opacity", "opacity", "fill-rule", "id");

    private SvgToVector() {
    }

    /**
     * @param svg the SVG text
     * @param sourceName a short name for messages and for the comment in the output, never a full path
     */
    public static String convert(String svg, String sourceName) {
        Document document;
        try {
            document = SafeXml.parse(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException | SAXException e) {
            throw new GradleException(sourceName + " is not valid XML: " + e.getMessage(), e);
        }
        Element root = document.getDocumentElement();
        if (!"svg".equals(root.getLocalName())) {
            throw new GradleException(sourceName + ": the root element must be <svg>");
        }
        checkAttributes(root, ROOT_ATTRIBUTES, sourceName);
        String rootFill = root.hasAttribute("fill") ? root.getAttribute("fill") : null;

        String[] box = root.getAttribute("viewBox").trim().split("[\\s,]+");
        if (box.length != 4) {
            throw new GradleException(sourceName + ": <svg> needs a viewBox with four numbers");
        }
        BigDecimal minX = number(box[0], sourceName);
        BigDecimal minY = number(box[1], sourceName);
        BigDecimal width = number(box[2], sourceName);
        BigDecimal height = number(box[3], sourceName);
        if (width.signum() <= 0 || height.signum() <= 0) {
            throw new GradleException(sourceName + ": the viewBox must have a positive width and height");
        }

        StringBuilder paths = new StringBuilder();
        boolean shifted = minX.signum() != 0 || minY.signum() != 0;
        String indent = shifted ? "        " : "    ";
        int count = 0;
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element element = (Element) node;
            String name = element.getLocalName();
            if (IGNORED_ELEMENTS.contains(name)) {
                continue;
            }
            if (!"path".equals(name)) {
                throw new GradleException(sourceName + ": <" + name + "> is not supported. Draw the icon with <path> only.");
            }
            checkAttributes(element, PATH_ATTRIBUTES, sourceName);
            String data = element.getAttribute("d").trim().replaceAll("\\s+", " ");
            if (data.isEmpty() || !PATH_DATA.matcher(data).matches()) {
                throw new GradleException(sourceName + ": a <path> has no usable d attribute");
            }
            String fill = element.hasAttribute("fill") ? element.getAttribute("fill") : rootFill;
            if (fill == null) {
                fill = "#000000";
            }
            if (!COLOR.matcher(fill).matches()) {
                throw new GradleException(sourceName + ": fill must be a colour such as #1546d6, but was '" + fill + "'");
            }
            BigDecimal alpha = BigDecimal.ONE;
            for (String attribute : new String[] {"fill-opacity", "opacity"}) {
                if (element.hasAttribute(attribute)) {
                    BigDecimal value = number(element.getAttribute(attribute), sourceName);
                    if (value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0) {
                        throw new GradleException(sourceName + ": " + attribute + " must be between 0 and 1");
                    }
                    alpha = alpha.multiply(value);
                }
            }
            String rule = element.getAttribute("fill-rule");
            if (!rule.isEmpty() && !rule.equals("nonzero") && !rule.equals("evenodd")) {
                throw new GradleException(sourceName + ": fill-rule must be nonzero or evenodd");
            }

            paths.append(indent).append("<path\n");
            paths.append(indent).append("    android:fillColor=\"").append(sixDigits(fill)).append("\"\n");
            if (alpha.compareTo(BigDecimal.ONE) != 0) {
                paths.append(indent).append("    android:fillAlpha=\"").append(plain(alpha)).append("\"\n");
            }
            if (rule.equals("evenodd")) {
                paths.append(indent).append("    android:fillType=\"evenOdd\"\n");
            }
            paths.append(indent).append("    android:pathData=\"").append(data).append("\" />\n");
            count++;
        }
        if (count == 0) {
            throw new GradleException(sourceName + ": there is no <path> to draw");
        }

        StringBuilder out = new StringBuilder();
        out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        out.append("<!-- Generated from ").append(sourceName).append(". Do not edit: change the SVG instead. -->\n");
        out.append("<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
        out.append("    android:width=\"").append(plain(width)).append("dp\"\n");
        out.append("    android:height=\"").append(plain(height)).append("dp\"\n");
        out.append("    android:viewportWidth=\"").append(plain(width)).append("\"\n");
        out.append("    android:viewportHeight=\"").append(plain(height)).append("\">\n");
        if (shifted) {
            out.append("    <group\n");
            out.append("        android:translateX=\"").append(plain(minX.negate())).append("\"\n");
            out.append("        android:translateY=\"").append(plain(minY.negate())).append("\">\n");
            out.append(paths);
            out.append("    </group>\n");
        } else {
            out.append(paths);
        }
        out.append("</vector>\n");
        return out.toString();
    }

    private static void checkAttributes(Element element, Set<String> allowed, String sourceName) {
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            String name = attribute.getNodeName();
            if (name.startsWith("xmlns")) {
                continue;
            }
            if (!allowed.contains(name)) {
                throw new GradleException(sourceName + ": the attribute '" + name + "' on <" + element.getLocalName()
                        + "> is not supported (no stroke, transform or style: use filled paths)");
            }
        }
    }

    private static BigDecimal number(String text, String sourceName) {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw new GradleException(sourceName + ": '" + text + "' is not a number", e);
        }
    }

    private static String plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0).toPlainString() : stripped.toPlainString();
    }

    private static String sixDigits(String color) {
        String hex = color.substring(1).toLowerCase(Locale.ROOT);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        }
        return "#" + hex;
    }
}
