package io.github.pickyrelay.buildlogic;

import java.util.List;
import java.util.Map;

/**
 * Libraries that no build of the app may hold, in any variant or test: Google Play services and Firebase (they talk to
 * Google), ML Kit (it comes with Play services) and OkHttp's logging interceptor (it would log what is sent). F-Droid
 * takes no app that holds the first three.
 *
 * <p>Only the decision lives here, so that it can be tested without Gradle. {@link BuildLogicPlugin} asks it about
 * every library a runtime classpath would hold, whether the build script asks for it or another library brings it in.
 */
final class BannedLibraries {
    /** Groups banned whole, with every group below them (com.google.firebase.foo too), and what each one is. */
    private static final List<Map.Entry<String, String>> GROUPS = List.of(
            Map.entry("com.google.android.gms", "Google Play services"),
            Map.entry("com.google.firebase", "Firebase"),
            Map.entry("com.google.mlkit", "ML Kit"));

    /** Single libraries of groups the app otherwise uses, as group:name, and what each one is. */
    private static final Map<String, String> MODULES =
            Map.of("com.squareup.okhttp3:logging-interceptor", "OkHttp's logging interceptor");

    private BannedLibraries() {
    }

    /**
     * Whether a configuration is a runtime classpath: what a variant puts into the app (release too), or what a test
     * runs with. Their names end with RuntimeClasspath (directDefaultReleaseRuntimeClasspath,
     * playDefaultDebugUnitTestRuntimeClasspath); a project without variants has just runtimeClasspath.
     */
    static boolean guards(String configuration) {
        return configuration.equals("runtimeClasspath") || configuration.endsWith("RuntimeClasspath");
    }

    /**
     * What a library is, such as "Firebase", when no build may hold it.
     *
     * @return null when a build may hold it
     */
    static String kind(String group, String name) {
        String g = group == null ? "" : group;
        for (Map.Entry<String, String> banned : GROUPS) {
            if (g.equals(banned.getKey()) || g.startsWith(banned.getKey() + ".")) {
                return banned.getValue();
            }
        }
        return MODULES.get(g + ":" + name);
    }

    /**
     * Why a configuration may not hold a library, as the build error says it.
     *
     * @return null when it may
     */
    static String problem(String configuration, String group, String name) {
        String kind = kind(group, name);
        if (kind == null) {
            return null;
        }
        String library = group + ":" + name;
        return configuration + " would hold " + library + " (" + kind + "), but no build of the app may hold Google Play "
                + "services, Firebase or ML Kit (docs/구상.md §7-1 — 두 판 모두 구글 로그인 · Firebase · Play 서비스 라이브러리를 "
                + "넣지 않는다), nor OkHttp's logging interceptor (it would log what is sent). If another library brings it "
                + "in, Gradle names that library under \"Required by\": use one that works without it instead, or, when "
                + "that library does not need it, leave it out with exclude(group = \"" + group + "\", module = \"" + name
                + "\").";
    }
}
