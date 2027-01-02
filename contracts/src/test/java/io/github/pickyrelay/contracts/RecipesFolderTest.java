package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import com.networknt.schema.regex.JoniRegularExpressionFactory;
import java.io.File;
import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;

/**
 * The real recipes under {@code recipes/}: every recipe and its tests fit the contracts, the list names exactly the
 * folders that exist, and what a recipe says about itself hangs together (rows, sources, rules). Whether the rules
 * give the results the tests expect is checked where an engine lives: in the app's tests and in the parsers.
 *
 * <p>The examples of the countries ({@code recipes/<country>/example.json}, contracts/list.md §2-3) are checked the
 * same way: the list names exactly the ones that exist, each fits the contract, and one that is shown sorted belongs
 * to a recipe of its country that sorts it.
 */
public class RecipesFolderTest {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    private static final SchemaValidatorsConfig CONFIG = SchemaValidatorsConfig.builder()
            .formatAssertionsEnabled(true)
            .regularExpressionFactory(JoniRegularExpressionFactory.getInstance())
            .build();
    /** What recipes/list.json may hold: what the list file holds (contracts/list.md §2), with folders in place of recipes. */
    private static final Set<String> LIST_FIELDS =
            Set.of("schema", "version", "published", "recipes", "examples", "contributions", "releases");
    private static final Set<String> TIME_FIELDS = Set.of("year", "month", "day", "hour", "minute", "second");
    private static final List<String> TIME_NEEDED = List.of("month", "day", "hour", "minute");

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

    private static JsonSchema schema(String contract) throws IOException {
        return FACTORY.getSchema(JSON.readTree(new File(repoRoot(), "contracts/" + contract + "/" + contract + ".schema.json")), CONFIG);
    }

    private static void fits(JsonSchema schema, JsonNode document, String where) {
        Set<ValidationMessage> errors = schema.validate(document);
        assertTrue(where + " does not fit the contract: " + errors, errors.isEmpty());
    }

    /** The folders named in recipes/list.json, in order. */
    private static List<String> listed() throws IOException {
        JsonNode list = JSON.readTree(new File(repoRoot(), "recipes/list.json"));
        assertEquals("recipes/list.json: schema", 1, list.path("schema").asInt());
        assertTrue("recipes/list.json: version must be a whole number from 1", list.path("version").isInt() && list.path("version").asInt() >= 1);
        assertTrue("recipes/list.json: published must be a day such as 2026-12-22",
                list.path("published").asText().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"));
        Iterator<String> names = list.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            assertTrue("recipes/list.json: unknown field " + name, LIST_FIELDS.contains(name));
        }
        List<String> folders = new ArrayList<>();
        for (JsonNode folder : list.path("recipes")) {
            assertTrue("recipes/list.json: a recipe is named by its folder, such as kr/bank: " + folder,
                    folder.isTextual() && folder.asText().matches("[a-z]{2,10}(/[a-z0-9][a-z0-9-]*){1,3}"));
            assertFalse("recipes/list.json names " + folder.asText() + " twice", folders.contains(folder.asText()));
            folders.add(folder.asText());
        }
        assertFalse("recipes/list.json names no recipe", folders.isEmpty());
        return folders;
    }

    private static void findRecipeFolders(File dir, String path, Set<String> found) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                findRecipeFolders(child, path.isEmpty() ? child.getName() : path + "/" + child.getName(), found);
            } else if (child.getName().equals("recipe.json")) {
                found.add(path);
            }
        }
    }

    @Test
    public void theListNamesExactlyTheFoldersThatExist() throws IOException {
        Set<String> found = new TreeSet<>();
        findRecipeFolders(new File(repoRoot(), "recipes"), "", found);
        assertEquals("recipes/list.json must name every folder that holds a recipe.json, and no other",
                found, new TreeSet<>(listed()));
    }

    @Test
    public void everyRecipeAndItsTestsFitTheContracts() throws IOException {
        JsonSchema recipeSchema = schema("recipe");
        JsonSchema testsSchema = schema("recipe-tests");
        JsonSchema eventSchema = schema("event");
        Set<String> ids = new HashSet<>();
        for (String folder : listed()) {
            String where = "recipes/" + folder;
            JsonNode recipe = JSON.readTree(new File(repoRoot(), where + "/recipe.json"));
            fits(recipeSchema, recipe, where + "/recipe.json");
            String id = recipe.path("id").asText();
            assertTrue(where + ": the id " + id + " is used twice", ids.add(id));

            // The first part of the folder is the country (kr) or `global`, and the id starts with it.
            String area = folder.substring(0, folder.indexOf('/'));
            assertTrue(where + ": the id must start with \"" + area + ".\"", id.startsWith(area + "."));
            if (area.equals("global")) {
                assertEquals(where + ": a recipe for every country names no country", 0, recipe.path("country").size());
            } else {
                boolean named = false;
                for (JsonNode country : recipe.path("country")) {
                    named |= country.asText().equals(area.toUpperCase(java.util.Locale.ROOT));
                }
                assertTrue(where + ": country must name " + area.toUpperCase(java.util.Locale.ROOT), named);
            }

            File testsFile = new File(repoRoot(), where + "/tests.json");
            assertTrue(where + "/tests.json is missing: every recipe comes with made-up texts and what it makes of them", testsFile.isFile());
            JsonNode tests = JSON.readTree(testsFile);
            fits(testsSchema, tests, where + "/tests.json");
            assertEquals(where + "/tests.json is for another recipe", id, tests.path("recipe").asText());
            Set<String> names = new HashSet<>();
            for (JsonNode test : tests.path("tests")) {
                String name = test.path("name").asText();
                assertTrue(where + "/tests.json: the name " + name + " is used twice", names.add(name));
                JsonNode parsed = test.path("expect").path("parsed");
                if (!parsed.isMissingNode()) {
                    // What a test expects must itself be something the event contract allows.
                    ObjectNode event = JSON.createObjectNode();
                    event.put("schema", 1);
                    event.put("eventId", "01JF8M2Q7T3W9K4C6X5B0N1R2D");
                    event.put("test", false);
                    event.putObject("recipe").put("id", id).put("version", recipe.path("version").asInt());
                    event.set("parsed", parsed);
                    fits(eventSchema, event, where + "/tests.json " + name + ": parsed");
                    assertEquals(where + "/tests.json " + name + ": the shape is the recipe's output",
                            recipe.path("output").asText(), parsed.path("type").asText());
                }
            }
        }
    }

    @Test
    public void rowsSourcesAndRulesHangTogether() throws Exception {
        for (String folder : listed()) {
            String where = "recipes/" + folder + "/recipe.json";
            JsonNode recipe = JSON.readTree(new File(repoRoot(), where));

            // Rows of the list of institutions
            Map<String, JsonNode> rows = new HashMap<>();
            for (JsonNode row : recipe.path("institutions")) {
                assertTrue(where + ": the row " + row.path("id").asText() + " comes twice", rows.put(row.path("id").asText(), row) == null);
            }
            for (JsonNode row : rows.values()) {
                if (row.has("sameAs")) {
                    JsonNode other = rows.get(row.path("sameAs").asText());
                    assertNotNull(where + ": sameAs names a row that does not exist: " + row.path("sameAs").asText(), other);
                    assertFalse(where + ": sameAs must name a row that names no other", other.has("sameAs"));
                    assertFalse(where + ": a row cannot be the same as itself", other == row);
                }
            }

            // Sources
            Set<String> used = new HashSet<>();
            Set<String> seen = new HashSet<>();
            for (JsonNode source : recipe.path("sources").path("sms")) {
                String key = "sms " + source.path("from").asText() + " " + source.path("institution").asText("");
                assertTrue(where + ": the same sender comes twice for one row: " + key, seen.add(key));
                assertTrue(where + ": a number is written with digits only: " + source.path("from").asText(),
                        !source.path("from").asText().matches(".*[0-9].*") || source.path("from").asText().matches("[0-9]+")
                                || source.path("from").asText().matches(".*[A-Za-z].*"));
                checkRow(where, source, rows, used);
            }
            for (JsonNode source : recipe.path("sources").path("push")) {
                String key = "push " + source.path("app").asText() + " " + source.path("title").asText("") + " " + source.path("institution").asText("");
                assertTrue(where + ": the same app comes twice for one row: " + key, seen.add(key));
                checkRow(where, source, rows, used);
            }
            for (String row : rows.keySet()) {
                assertTrue(where + ": the row " + row + " has no source", used.contains(row));
            }

            // Rules
            String output = recipe.path("output").asText();
            Set<String> ruleIds = new HashSet<>();
            for (JsonNode rule : recipe.path("parse")) {
                String at = where + " rule " + rule.path("id").asText();
                assertTrue(at + ": the id comes twice", ruleIds.add(rule.path("id").asText()));
                if (rule.has("institution")) {
                    assertTrue(at + ": names a row that does not exist: " + rule.path("institution").asText(),
                            rows.containsKey(rule.path("institution").asText()));
                    assertFalse(at + ": a rule is written for the row whose name the events carry, not for a row with sameAs",
                            rows.get(rule.path("institution").asText()).has("sameAs"));
                }
                String pattern = rule.path("pattern").asText();
                com.google.re2j.Pattern re2;
                try {
                    re2 = com.google.re2j.Pattern.compile(pattern);
                } catch (com.google.re2j.PatternSyntaxException e) {
                    fail(at + ": not an RE2 pattern: " + e.getMessage());
                    return;
                }
                java.util.regex.Pattern.compile(pattern);
                Set<String> fields = new HashSet<>();
                Iterator<Map.Entry<String, JsonNode>> entries = rule.path("fields").fields();
                Set<Integer> groups = new HashSet<>();
                while (entries.hasNext()) {
                    Map.Entry<String, JsonNode> field = entries.next();
                    fields.add(field.getKey());
                    assertTrue(at + ": field " + field.getKey() + " names group " + field.getValue().asInt()
                            + " but the pattern has " + re2.groupCount(), field.getValue().asInt() <= re2.groupCount());
                    assertTrue(at + ": two fields name group " + field.getValue().asInt(), groups.add(field.getValue().asInt()));
                }
                Set<String> set = new HashSet<>();
                rule.path("set").fieldNames().forEachRemaining(set::add);
                for (String name : set) {
                    assertFalse(at + ": " + name + " is both read and set", fields.contains(name));
                    assertFalse(at + ": a time is read from the text, not set: " + name, TIME_FIELDS.contains(name));
                }
                if (output.equals("transaction.v1")) {
                    assertTrue(at + ": a transaction rule reads `amount`", fields.contains("amount"));
                    assertTrue(at + ": a transaction rule sets `direction`", set.contains("direction"));
                    assertTrue(at + ": direction is in, out or payment", Set.of("in", "out", "payment").contains(rule.path("set").path("direction").asText()));
                    assertTrue(at + ": a transaction rule sets `currency`", rule.path("set").path("currency").asText().matches("[A-Z]{3}"));
                    assertTrue(at + ": needs an institution, its own or the row's", rule.has("institution") || set.contains("institution") || rows.isEmpty());
                }
                boolean anyTime = false;
                for (String name : TIME_FIELDS) {
                    anyTime |= fields.contains(name);
                }
                if (anyTime) {
                    for (String name : TIME_NEEDED) {
                        assertTrue(at + ": a rule that reads a time reads month, day, hour and minute; missing " + name, fields.contains(name));
                    }
                    assertTrue(at + ": the recipe needs `timeZone` because this rule reads a time", recipe.has("timeZone"));
                }
                rule.path("rejectIn").fieldNames().forEachRemaining(name ->
                        assertTrue(at + ": rejectIn names a field the rule does not read: " + name, fields.contains(name)));
                rule.path("pii").fieldNames().forEachRemaining(name ->
                        assertTrue(at + ": pii names a field the rule does not read: " + name, fields.contains(name)));
                for (JsonNode via : rule.path("via")) {
                    assertTrue(at + ": reads " + via.asText() + " but the recipe has no such source", recipe.path("sources").has(via.asText()));
                }
            }
            if (recipe.has("timeZone")) {
                ZoneId.of(recipe.path("timeZone").asText());   // throws when it is not a zone
            }
            if (!output.equals("raw.v1")) {
                boolean reads = false;
                for (String kind : List.of("sms", "push")) {
                    for (JsonNode source : recipe.path("sources").path(kind)) {
                        reads |= !source.path("readiness").asText(recipe.path("readiness").asText()).equals("raw");
                    }
                }
                assertTrue(where + ": a recipe with rules has at least one source the rules read", reads);
            }
        }
    }

    private static void checkRow(String where, JsonNode source, Map<String, JsonNode> rows, Set<String> used) {
        if (source.has("institution")) {
            String row = source.path("institution").asText();
            assertTrue(where + ": a source names a row that does not exist: " + row, rows.containsKey(row));
            used.add(row);
        } else {
            assertTrue(where + ": when the recipe has rows, every source says which row it belongs to", rows.isEmpty());
        }
    }

    @Test
    public void everyRuleHasATextItReadsAndEveryRecipeATextItLeaves() throws IOException {
        for (String folder : listed()) {
            String where = "recipes/" + folder;
            JsonNode recipe = JSON.readTree(new File(repoRoot(), where + "/recipe.json"));
            JsonNode tests = JSON.readTree(new File(repoRoot(), where + "/tests.json")).path("tests");
            Set<String> read = new HashSet<>();
            Set<String> results = new HashSet<>();
            for (JsonNode test : tests) {
                results.add(test.path("expect").path("read").asText());
                if (test.path("expect").has("parsed")) {
                    read.add(test.path("expect").path("parsed").path("rule").asText() + " " + test.path("via").asText());
                }
            }
            for (JsonNode rule : recipe.path("parse")) {
                for (JsonNode via : rule.path("via")) {
                    assertTrue(where + "/tests.json: no text shows the rule " + rule.path("id").asText() + " reading a " + via.asText(),
                            read.contains(rule.path("id").asText() + " " + via.asText()));
                }
            }
            assertTrue(where + "/tests.json: a text the recipe passes on as it is (original) is needed", results.contains("original"));
            assertTrue(where + "/tests.json: a text that is not the recipe's (none) is needed", results.contains("none"));
        }
    }

    /** The country folders named under "examples" in recipes/list.json. */
    private static List<String> examplesListed() throws IOException {
        List<String> folders = new ArrayList<>();
        for (JsonNode folder : JSON.readTree(new File(repoRoot(), "recipes/list.json")).path("examples")) {
            assertTrue("recipes/list.json: an example is named by its country folder, such as kr: " + folder,
                    folder.isTextual() && folder.asText().matches("[a-z]{2}"));
            assertFalse("recipes/list.json names the example of " + folder.asText() + " twice", folders.contains(folder.asText()));
            folders.add(folder.asText());
        }
        return folders;
    }

    @Test
    public void theListNamesExactlyTheExamplesThatExist() throws IOException {
        Set<String> found = new TreeSet<>();
        File[] areas = new File(repoRoot(), "recipes").listFiles(File::isDirectory);
        assertNotNull(areas);
        for (File area : areas) {
            if (new File(area, "example.json").isFile()) {
                found.add(area.getName());
            }
        }
        assertEquals("recipes/list.json must name under \"examples\" every country folder that holds an example.json, and no other",
                found, new TreeSet<>(examplesListed()));
    }

    @Test
    public void everyExampleFitsTheContractAndWhatItShowsSortedIsSortedByARecipe() throws IOException {
        JsonSchema listSchema = schema("list");
        for (String folder : examplesListed()) {
            String where = "recipes/" + folder + "/example.json";
            String country = folder.toUpperCase(java.util.Locale.ROOT);
            JsonNode example = JSON.readTree(new File(repoRoot(), where));
            // The contract describes the list the build makes: the example goes into it under its country.
            ObjectNode list = JSON.createObjectNode();
            list.put("schema", 1);
            list.put("version", 1);
            list.put("published", "2026-12-22");
            list.putArray("recipes");
            list.putObject("examples").set(country, example);
            fits(listSchema, list, where);

            JsonNode alert = example.path("alert");
            if (!alert.has("sorted")) {
                continue;
            }
            // Shown as amounts and names: then a recipe of this country reads this very sender or app into a transaction.
            boolean sorted = false;
            for (String recipeFolder : listed()) {
                JsonNode recipe = JSON.readTree(new File(repoRoot(), "recipes/" + recipeFolder + "/recipe.json"));
                boolean ofCountry = false;
                for (JsonNode named : recipe.path("country")) {
                    ofCountry |= named.asText().equals(country);
                }
                if (!ofCountry || !recipe.path("output").asText().equals("transaction.v1")) {
                    continue;
                }
                String kind = alert.path("source").asText();
                String key = kind.equals("sms") ? "from" : "app";
                for (JsonNode source : recipe.path("sources").path(kind)) {
                    sorted |= source.path(key).asText().equals(alert.path(key).asText())
                            && !source.path("readiness").asText(recipe.path("readiness").asText()).equals("raw");
                }
            }
            assertTrue(where + ": \"sorted\" is for an alert that a recipe of " + country + " turns into amounts and names", sorted);
        }
    }
}
