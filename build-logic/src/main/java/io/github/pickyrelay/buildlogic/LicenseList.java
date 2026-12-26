package io.github.pickyrelay.buildlogic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.gradle.api.GradleException;
import org.gradle.api.artifacts.component.ComponentIdentifier;
import org.gradle.api.artifacts.component.ModuleComponentIdentifier;
import org.gradle.api.artifacts.result.DependencyResult;
import org.gradle.api.artifacts.result.ResolvedComponentResult;
import org.gradle.api.artifacts.result.ResolvedDependencyResult;

/**
 * What the app is made of and under which licence: the list the "about" screen shows (docs/화면-설계.md §57). It is
 * gathered from the libraries a build really holds, so a library that comes in later cannot be forgotten: a library
 * no line here knows stops the build until someone looks up its licence and adds it.
 *
 * <p>Only the decision lives here, so that it can be tested without Gradle. {@link CopyLicenseTextsTask} writes the
 * list next to the licence texts.
 */
public final class LicenseList {
    /**
     * One line of the list.
     *
     * @param name what it is; null for the app itself, whose name the brand decides
     * @param id the short name of the licence (its SPDX id)
     * @param title the full name of the licence
     * @param text where the text of the licence is, inside the app's assets
     */
    public record Entry(String name, String id, String title, String text) {
    }

    private static final String APACHE = "licenses/apache-2.0.txt";

    /** The app's own code. Always first. */
    static final Entry APP = apache(null);
    /** The font every build carries (third_party/ibm-plex). */
    static final Entry FONT = new Entry("IBM Plex Sans KR", "OFL-1.1", "SIL Open Font License 1.1", "licenses/ofl-1.1.txt");
    /** The list OkHttp puts into the app as PublicSuffixDatabase.list (third_party/publicsuffix). */
    static final Entry PUBLIC_SUFFIX = new Entry("Public Suffix List", "MPL-2.0", "Mozilla Public License 2.0", "licenses/publicsuffix.txt");

    private static final Entry ANDROIDX = apache("AndroidX");
    private static final Entry OKHTTP = apache("OkHttp");

    /** Groups, with every group below them (androidx.compose.ui too). The first that fits decides. */
    private static final Map<String, Entry> GROUPS = new LinkedHashMap<>();
    /** Libraries of a group whose libraries do not all belong together, as group:name with the start of the name. */
    private static final Map<String, Entry> NAMES = new LinkedHashMap<>();

    static {
        GROUPS.put("androidx", ANDROIDX);
        GROUPS.put("org.jetbrains.kotlin", apache("Kotlin"));
        GROUPS.put("com.squareup.okhttp3", OKHTTP);
        GROUPS.put("com.squareup.okio", apache("Okio"));
        GROUPS.put("com.google.re2j", new Entry("RE2/J", "BSD-3-Clause", "BSD 3-Clause License", "licenses/re2j.txt"));
        GROUPS.put("org.jspecify", apache("JSpecify"));
        NAMES.put("org.jetbrains.kotlinx:kotlinx-coroutines-", apache("kotlinx.coroutines"));
        NAMES.put("org.jetbrains.kotlinx:kotlinx-serialization-", apache("kotlinx.serialization"));
        NAMES.put("org.jetbrains:annotations", apache("JetBrains Annotations"));
        NAMES.put("com.google.guava:listenablefuture", apache("Guava ListenableFuture"));
    }

    private LicenseList() {
    }

    private static Entry apache(String name) {
        return new Entry(name, "Apache-2.0", "Apache License 2.0", APACHE);
    }

    /**
     * The line a library belongs to.
     *
     * @return null when no line knows it
     */
    static Entry of(String group, String name) {
        String g = group == null ? "" : group;
        String module = g + ":" + name;
        for (Map.Entry<String, Entry> known : NAMES.entrySet()) {
            String key = known.getKey();
            if (key.endsWith("-") ? module.startsWith(key) : module.equals(key)) {
                return known.getValue();
            }
        }
        for (Map.Entry<String, Entry> known : GROUPS.entrySet()) {
            if (g.equals(known.getKey()) || g.startsWith(known.getKey() + ".")) {
                return known.getValue();
            }
        }
        return null;
    }

    /**
     * The list for an app that holds these libraries: the app itself first, then everything else by name. What every
     * build carries without a library (the font) is always in it, and what comes inside a library (the Public Suffix
     * List inside OkHttp) is in it when that library is.
     *
     * @param modules the libraries as group:name
     * @throws GradleException when a library has no line
     */
    static List<Entry> entries(Collection<String> modules) {
        Set<Entry> found = new HashSet<>();
        found.add(FONT);
        List<String> unknown = new ArrayList<>();
        for (String module : new TreeSet<>(modules)) {
            int colon = module.indexOf(':');
            Entry entry = colon < 0 ? null : of(module.substring(0, colon), module.substring(colon + 1));
            if (entry == null) {
                unknown.add(module);
            } else {
                found.add(entry);
            }
        }
        if (!unknown.isEmpty()) {
            throw new GradleException("The app would hold " + String.join(", ", unknown) + ", but the licence list has no "
                    + "line for it. The \"about\" screen shows what the app is made of and under which licence (docs/화면-설계.md "
                    + "§57): look up the licence of the library, then add a line to build-logic LicenseList, with the licence "
                    + "text in third_party/ and CopyLicenseTextsTask when it is a licence the app does not carry yet.");
        }
        if (found.contains(OKHTTP)) {
            found.add(PUBLIC_SUFFIX);
        }
        List<Entry> sorted = new ArrayList<>(found);
        sorted.sort(Comparator.comparing((Entry entry) -> entry.name().toLowerCase(Locale.ROOT)).thenComparing(Entry::name));
        sorted.add(0, APP);
        return sorted;
    }

    /** The list as the app reads it: one line of JSON for each entry. None of the names needs escaping. */
    static String json(Collection<String> modules) {
        StringBuilder out = new StringBuilder("[");
        List<Entry> entries = entries(modules);
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            out.append(i == 0 ? "\n" : ",\n")
                    .append("{\"name\":").append(entry.name() == null ? "null" : "\"" + entry.name() + "\"")
                    .append(",\"id\":\"").append(entry.id()).append("\"")
                    .append(",\"title\":\"").append(entry.title()).append("\"")
                    .append(",\"text\":\"").append(entry.text()).append("\"}");
        }
        return out.append("\n]\n").toString();
    }

    /**
     * The libraries a resolved classpath holds, as group:name, in order. Other projects of this build are not
     * libraries: their code is the app's own.
     */
    public static List<String> modulesOf(ResolvedComponentResult root) {
        TreeSet<String> modules = new TreeSet<>();
        Set<ComponentIdentifier> seen = new HashSet<>();
        Deque<ResolvedComponentResult> todo = new ArrayDeque<>();
        seen.add(root.getId());
        todo.add(root);
        while (!todo.isEmpty()) {
            ResolvedComponentResult component = todo.remove();
            if (component.getId() instanceof ModuleComponentIdentifier module) {
                modules.add(module.getGroup() + ":" + module.getModule());
            }
            for (DependencyResult dependency : component.getDependencies()) {
                // A constraint only says which version to take: it brings nothing into the app by itself.
                if (dependency instanceof ResolvedDependencyResult resolved && !resolved.isConstraint()
                        && seen.add(resolved.getSelected().getId())) {
                    todo.add(resolved.getSelected());
                }
            }
        }
        return new ArrayList<>(modules);
    }
}
