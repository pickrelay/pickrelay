package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import groovy.json.JsonSlurper;
import java.util.List;
import java.util.Map;
import org.gradle.api.GradleException;
import org.junit.Test;

/** The list of what the app is made of, gathered from the libraries a build holds. */
public class LicenseListTest {
    private static List<String> names(List<String> modules) {
        return LicenseList.entries(modules).stream().map(entry -> String.valueOf(entry.name())).toList();
    }

    @Test
    public void theAppComesFirstAndTheFontIsAlwaysThere() {
        assertEquals(List.of("null", "IBM Plex Sans KR"), names(List.of()));
        assertEquals("Apache-2.0", LicenseList.entries(List.of()).get(0).id());
        assertEquals("OFL-1.1", LicenseList.entries(List.of()).get(1).id());
    }

    @Test
    public void manyLibrariesOfOneFamilyAreOneLine() {
        assertEquals(List.of("null", "AndroidX", "IBM Plex Sans KR", "Kotlin", "kotlinx.coroutines", "kotlinx.serialization"), names(List.of(
                "androidx.compose.ui:ui", "androidx.compose.ui:ui-text", "androidx.work:work-runtime", "androidx.core:core-ktx",
                "org.jetbrains.kotlin:kotlin-stdlib", "org.jetbrains.kotlinx:kotlinx-coroutines-core",
                "org.jetbrains.kotlinx:kotlinx-coroutines-android", "org.jetbrains.kotlinx:kotlinx-coroutines-bom",
                "org.jetbrains.kotlinx:kotlinx-serialization-json")));
    }

    @Test
    public void whatComesInsideALibraryIsListedWithIt() {
        // OkHttp puts the Public Suffix List into the app, under a licence of its own.
        assertEquals(List.of("null", "IBM Plex Sans KR", "OkHttp", "Okio", "Public Suffix List"),
                names(List.of("com.squareup.okhttp3:okhttp", "com.squareup.okhttp3:okhttp-android", "com.squareup.okio:okio-jvm")));
        assertTrue(!names(List.of("com.squareup.okio:okio")).contains("Public Suffix List"));
    }

    @Test
    public void everyLicenceThatIsNotApacheNamesItsOwnText() {
        LicenseList.Entry re2j = LicenseList.of("com.google.re2j", "re2j");
        assertEquals("BSD-3-Clause", re2j.id());
        assertEquals("licenses/re2j.txt", re2j.text());
        assertEquals("licenses/publicsuffix.txt", LicenseList.PUBLIC_SUFFIX.text());
        assertEquals("licenses/ofl-1.1.txt", LicenseList.FONT.text());
        assertEquals("licenses/apache-2.0.txt", LicenseList.of("org.jspecify", "jspecify").text());
    }

    @Test
    public void aLibraryNoLineKnowsStopsTheBuild() {
        assertNull(LicenseList.of("com.example", "library"));
        // A group that only starts with the same letters is another group.
        assertNull(LicenseList.of("androidxtra", "library"));
        assertNull(LicenseList.of("org.jetbrains.kotlinx", "atomicfu"));
        assertNull(LicenseList.of("org.jetbrains", "annotations-java5"));
        assertNull(LicenseList.of("com.google.guava", "guava"));
        try {
            LicenseList.entries(List.of("androidx.core:core", "com.example:library", "com.example:other"));
            fail("should have been refused");
        } catch (GradleException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("com.example:library, com.example:other"));
            assertTrue(expected.getMessage(), expected.getMessage().contains("LicenseList"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theListIsWrittenAsTheAppReadsIt() {
        String json = LicenseList.json(List.of("com.google.re2j:re2j", "org.jetbrains:annotations"));
        assertEquals("[\n"
                + "{\"name\":null,\"id\":\"Apache-2.0\",\"title\":\"Apache License 2.0\",\"text\":\"licenses/apache-2.0.txt\"},\n"
                + "{\"name\":\"IBM Plex Sans KR\",\"id\":\"OFL-1.1\",\"title\":\"SIL Open Font License 1.1\",\"text\":\"licenses/ofl-1.1.txt\"},\n"
                + "{\"name\":\"JetBrains Annotations\",\"id\":\"Apache-2.0\",\"title\":\"Apache License 2.0\",\"text\":\"licenses/apache-2.0.txt\"},\n"
                + "{\"name\":\"RE2/J\",\"id\":\"BSD-3-Clause\",\"title\":\"BSD 3-Clause License\",\"text\":\"licenses/re2j.txt\"}\n"
                + "]\n", json);
        List<Map<String, Object>> read = (List<Map<String, Object>>) new JsonSlurper().parseText(json);
        assertEquals(4, read.size());
        assertNull(read.get(0).get("name"));
    }
}
