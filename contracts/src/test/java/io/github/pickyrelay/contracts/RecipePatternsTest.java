package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.util.Iterator;
import java.util.Map;
import org.junit.Test;

/**
 * The schema can only catch the common mistakes in a recipe pattern. This test reads every pattern of the valid
 * recipe examples with RE2 itself, and checks that the group numbers the rule names exist.
 */
public class RecipePatternsTest {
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

    @Test
    public void everyPatternIsRe2AndItsGroupsExist() throws Exception {
        File[] recipes = new File(repoRoot(), "contracts/recipe/examples/valid").listFiles((dir, name) -> name.endsWith(".json"));
        assertTrue(recipes != null && recipes.length > 0);
        int rules = 0;
        for (File file : recipes) {
            JsonNode recipe = new ObjectMapper().readTree(file);
            for (JsonNode rule : recipe.path("parse")) {
                rules++;
                String where = file.getName() + " rule " + rule.path("id").asText();
                String pattern = rule.path("pattern").asText();
                com.google.re2j.Pattern re2;
                try {
                    re2 = com.google.re2j.Pattern.compile(pattern);
                } catch (com.google.re2j.PatternSyntaxException e) {
                    fail(where + ": not an RE2 pattern: " + e.getMessage());
                    return;
                }
                // The same pattern must also be readable by the engine every Android phone has.
                java.util.regex.Pattern.compile(pattern);
                Iterator<Map.Entry<String, JsonNode>> fields = rule.path("fields").fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> field = fields.next();
                    assertTrue(where + ": field " + field.getKey() + " names group " + field.getValue().asInt()
                            + " but the pattern has " + re2.groupCount(), field.getValue().asInt() <= re2.groupCount());
                }
            }
        }
        assertTrue("at least one example must have a rule", rules > 0);
    }

    @Test
    public void whatRe2DoesNotKnowIsRefused() {
        for (String pattern : new String[] {"(?<=입금)([0-9,]+)원", "([0-9])\\1+원", "([0-9,]++)원", "(a)(?(1)b|c)", "(?=a)b", "("}) {
            try {
                com.google.re2j.Pattern.compile(pattern);
                fail("RE2 should refuse: " + pattern);
            } catch (com.google.re2j.PatternSyntaxException expected) {
                // as it should be
            }
        }
    }
}
