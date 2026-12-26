package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.re2j.Matcher;
import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import java.io.File;
import org.junit.Test;

/**
 * Holds {@code contracts/recipe/regex-vectors.json} to RE2 itself. The app reads recipes with RE2/J; the parsers for
 * servers have a small engine of their own for the part of RE2 that {@code contracts/recipe/reading.md} §5-1 allows.
 * All of them read this file in their tests, and this test is what says the file is right: every pattern in it that
 * is allowed compiles in RE2/J, and every text fits or does not fit, group by group, as RE2/J reads it.
 */
public class RegexVectorsTest {
    private static File repoRoot() {
        File dir = new File("").getAbsoluteFile();
        while (dir != null && !new File(dir, "settings.gradle.kts").isFile()) {
            dir = dir.getParentFile();
        }
        if (dir == null) {
            throw new IllegalStateException("Run this test from inside the repository");
        }
        return dir;
    }

    private static JsonNode vectors() throws Exception {
        return new ObjectMapper().readTree(new File(repoRoot(), "contracts/recipe/regex-vectors.json"));
    }

    private static String shown(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            out.append(c >= 0x20 && c < 0x7f ? String.valueOf(c) : String.format("\\u%04x", (int) c));
        }
        return out.append('"').toString();
    }

    @Test
    public void everyAllowedPatternIsRe2WithTheSameGroups() throws Exception {
        JsonNode valid = vectors().path("valid");
        assertTrue("the list of allowed patterns is nearly empty", valid.size() > 100);
        for (JsonNode vector : valid) {
            String pattern = vector.path("pattern").asText();
            try {
                assertEquals(shown(pattern), vector.path("groups").asInt(), Pattern.compile(pattern).groupCount());
            } catch (PatternSyntaxException e) {
                fail(shown(pattern) + " is listed as allowed, but RE2 refuses it: " + e.getMessage());
            }
        }
    }

    /** What is refused is refused by the rules of reading.md §5-1, often not by RE2. The list only has to be there. */
    @Test
    public void theRefusedPatternsAreListed() throws Exception {
        JsonNode invalid = vectors().path("invalid");
        assertTrue("the list of refused patterns is nearly empty", invalid.size() > 100);
        for (JsonNode vector : invalid) {
            assertTrue(vector.path("pattern").isTextual() && vector.path("why").isTextual() && vector.path("cost").isIntegralNumber());
        }
    }

    @Test
    public void everyTextFitsAsRe2ReadsIt() throws Exception {
        JsonNode vectors = vectors();
        int texts = 0;
        int fitting = 0;
        for (String part : new String[] {"matches", "matchesOfRules", "matchesAtRandom"}) {
            assertTrue(part + " is nearly empty", vectors.path(part).size() > 5);
            for (JsonNode vector : vectors.path(part)) {
                String pattern = vector.path("pattern").asText();
                Pattern re2;
                try {
                    re2 = Pattern.compile(pattern);
                } catch (PatternSyntaxException e) {
                    fail(part + ": " + shown(pattern) + " is not RE2: " + e.getMessage());
                    return;
                }
                for (JsonNode entry : vector.path("texts")) {
                    String text = entry.path("text").asText();
                    String where = part + ": " + shown(pattern) + " on " + shown(text);
                    JsonNode groups = entry.path("groups");
                    Matcher matcher = re2.matcher(text);
                    boolean fits = matcher.matches();
                    texts++;
                    assertEquals(where, !groups.isNull(), fits);
                    if (!fits) {
                        continue;
                    }
                    fitting++;
                    assertEquals(where, re2.groupCount() + 1, groups.size());
                    for (int group = 0; group <= re2.groupCount(); group++) {
                        JsonNode span = groups.get(group);
                        if (matcher.start(group) < 0) {
                            assertTrue(where + ": group " + group + " takes no part", span.isNull());
                        } else {
                            assertTrue(where + ": group " + group + " takes part", span.isArray() && span.size() == 2);
                            // The file counts in characters (code points); Java counts in UTF-16 units.
                            assertEquals(where + ": start of group " + group, span.get(0).asInt(), text.codePointCount(0, matcher.start(group)));
                            assertEquals(where + ": end of group " + group, span.get(1).asInt(), text.codePointCount(0, matcher.end(group)));
                        }
                    }
                }
            }
        }
        assertTrue("only " + texts + " texts, " + fitting + " fitting", texts > 1000 && fitting > 500);
    }
}
