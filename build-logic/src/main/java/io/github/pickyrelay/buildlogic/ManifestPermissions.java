package io.github.pickyrelay.buildlogic;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Reads the permissions out of a merged AndroidManifest.xml and says what is wrong with them.
 * The merged manifest also holds what libraries added, so a permission cannot slip in through a dependency.
 */
public final class ManifestPermissions {
    public static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    public static final String ACCESSIBILITY = "android.permission.BIND_ACCESSIBILITY_SERVICE";

    /** The text that tells the store what an always-on service of the special-use type does. */
    public static final String SPECIAL_USE_SUBTYPE = "android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE";

    /** Words that say the app reads texts (SMS or MMS). */
    private static final Pattern TEXT_WORDS = Pattern.compile("(?i)\\b(texts?|sms|mms)\\b|문자");

    /** Every way a manifest can ask for a permission. */
    private static final List<String> PERMISSION_ELEMENTS =
            List.of("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m");

    /** Every component that can be guarded by a permission. */
    private static final List<String> COMPONENT_ELEMENTS = List.of("service", "activity", "activity-alias", "receiver", "provider");

    private ManifestPermissions() {
    }

    /**
     * What a manifest asks for.
     *
     * @param specialUseSubtypes what each special-use service says it does
     */
    public record Found(Set<String> permissions, Set<String> accessibilityServices, List<String> specialUseSubtypes) {
    }

    public static Found read(InputStream manifest) throws IOException, SAXException {
        Document document = SafeXml.parse(manifest);
        Set<String> permissions = new TreeSet<>();
        for (String elementName : PERMISSION_ELEMENTS) {
            NodeList nodes = document.getElementsByTagName(elementName);
            for (int i = 0; i < nodes.getLength(); i++) {
                String name = ((Element) nodes.item(i)).getAttributeNS(ANDROID_NS, "name").trim();
                if (!name.isEmpty()) {
                    permissions.add(name);
                }
            }
        }
        Set<String> accessibilityServices = new TreeSet<>();
        for (String elementName : COMPONENT_ELEMENTS) {
            NodeList nodes = document.getElementsByTagName(elementName);
            for (int i = 0; i < nodes.getLength(); i++) {
                Element element = (Element) nodes.item(i);
                if (ACCESSIBILITY.equals(element.getAttributeNS(ANDROID_NS, "permission").trim())) {
                    accessibilityServices.add(element.getAttributeNS(ANDROID_NS, "name"));
                }
            }
        }
        List<String> specialUseSubtypes = new ArrayList<>();
        NodeList properties = document.getElementsByTagName("property");
        for (int i = 0; i < properties.getLength(); i++) {
            Element property = (Element) properties.item(i);
            if (SPECIAL_USE_SUBTYPE.equals(property.getAttributeNS(ANDROID_NS, "name").trim())) {
                specialUseSubtypes.add(property.getAttributeNS(ANDROID_NS, "value"));
            }
        }
        return new Found(permissions, accessibilityServices, specialUseSubtypes);
    }

    /**
     * @return one line per problem; empty when the manifest keeps the rules
     */
    public static List<String> problems(Found found, Collection<String> forbidden, Collection<String> required) {
        return problems(found, forbidden, required, true);
    }

    /**
     * @param readsTexts whether this edition reads texts: when it does not, no service may say that it does
     * @return one line per problem; empty when the manifest keeps the rules
     */
    public static List<String> problems(Found found, Collection<String> forbidden, Collection<String> required, boolean readsTexts) {
        List<String> problems = new ArrayList<>();
        for (String permission : new TreeSet<>(forbidden)) {
            if (found.permissions().contains(permission)) {
                problems.add("forbidden permission is present: " + permission);
            }
        }
        for (String permission : new TreeSet<>(required)) {
            if (!found.permissions().contains(permission)) {
                problems.add("expected permission is missing: " + permission);
            }
        }
        if (found.permissions().contains(ACCESSIBILITY)) {
            problems.add("forbidden permission is present: " + ACCESSIBILITY);
        }
        for (String service : found.accessibilityServices()) {
            problems.add("an accessibility service is declared: " + service);
        }
        for (String subtype : found.specialUseSubtypes()) {
            if (subtype.isBlank() || subtype.contains("${")) {
                problems.add("a special-use service has no description: \"" + subtype + "\"");
            } else if (!readsTexts && TEXT_WORDS.matcher(subtype).find()) {
                problems.add("a special-use service says it handles texts, but this edition reads none: \"" + subtype + "\"");
            }
        }
        return problems;
    }
}
