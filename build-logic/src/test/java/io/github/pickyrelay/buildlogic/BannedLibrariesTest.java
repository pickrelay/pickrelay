package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.Test;

public class BannedLibrariesTest {
    private static String kind(String library) {
        String[] parts = library.split(":");
        return BannedLibraries.kind(parts[0], parts[1]);
    }

    @Test
    public void theBannedGroupsAndEveryGroupBelowThem() {
        Map<String, String> banned = Map.of(
                "com.google.android.gms:play-services-basement", "Google Play services",
                "com.google.android.gms:play-services-tasks", "Google Play services",
                "com.google.android.gms.example:anything", "Google Play services",
                "com.google.firebase:firebase-common", "Firebase",
                "com.google.firebase:firebase-bom", "Firebase",
                "com.google.firebase.example:anything", "Firebase",
                "com.google.mlkit:barcode-scanning", "ML Kit",
                "com.google.mlkit.example:anything", "ML Kit");
        for (Map.Entry<String, String> library : banned.entrySet()) {
            assertEquals(library.getKey(), library.getValue(), kind(library.getKey()));
        }
    }

    @Test
    public void ofOkHttpOnlyTheLoggingInterceptor() {
        assertEquals("OkHttp's logging interceptor", kind("com.squareup.okhttp3:logging-interceptor"));
        for (String fine : List.of(
                "com.squareup.okhttp3:okhttp", "com.squareup.okhttp3:okhttp-android", "com.squareup.okhttp3:mockwebserver3",
                "com.squareup.okhttp3:logging-interceptor-extra", "com.example:logging-interceptor")) {
            assertNull(fine, kind(fine));
        }
    }

    @Test
    public void lookAlikesPass() {
        for (String fine : List.of(
                "com.google.android.material:material",
                "com.google.android.play:review-ktx",
                "com.google.guava:guava",
                "com.google.re2j:re2j",
                "com.google.firebaseish:tool",
                "com.google.android.gmsx:tool",
                "com.google.mlkitten:tool",
                "com.google:firebase",
                "org.jetbrains.kotlinx:kotlinx-coroutines-play-services",
                "com.example.com.google.firebase:tool",
                "androidx.work:work-runtime")) {
            assertNull(fine, kind(fine));
        }
        // Gradle never gives a module without a group, but nothing breaks if it did.
        assertNull(BannedLibraries.kind(null, "firebase-common"));
        assertNull(BannedLibraries.kind("", ""));
    }

    @Test
    public void everyRuntimeClasspathIsGuardedAndNothingElse() {
        for (String guarded : List.of(
                "directDefaultReleaseRuntimeClasspath", "playDefaultReleaseRuntimeClasspath",
                "directDefaultDebugRuntimeClasspath", "playDefaultDebugUnitTestRuntimeClasspath",
                "directDefaultDebugAndroidTestRuntimeClasspath", "runtimeClasspath", "testRuntimeClasspath")) {
            assertTrue(guarded, BannedLibraries.guards(guarded));
        }
        for (String other : List.of(
                "directDefaultReleaseCompileClasspath", "implementation", "releaseImplementation", "releaseRuntimeOnly",
                "debugImplementation", "kotlinCompilerPluginClasspathDirectDefaultRelease", "lintChecks",
                "directDefaultReleaseRuntimeElements")) {
            assertFalse(other, BannedLibraries.guards(other));
        }
    }

    @Test
    public void theMessageSaysWhereWhatWhyAndWhatToDo() {
        String problem = BannedLibraries.problem("directDefaultReleaseRuntimeClasspath", "com.google.android.gms", "play-services-basement");
        for (String part : List.of(
                "directDefaultReleaseRuntimeClasspath would hold com.google.android.gms:play-services-basement (Google Play services)",
                "docs/구상.md §7-1",
                "Required by",
                "exclude(group = \"com.google.android.gms\", module = \"play-services-basement\")")) {
            assertTrue(problem, problem.contains(part));
        }
        assertTrue(BannedLibraries.problem("runtimeClasspath", "com.squareup.okhttp3", "logging-interceptor")
                .contains("(OkHttp's logging interceptor)"));
        assertNull(BannedLibraries.problem("directDefaultReleaseRuntimeClasspath", "com.squareup.okhttp3", "okhttp"));
    }
}
