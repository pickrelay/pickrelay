package io.github.pickrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import groovy.json.JsonSlurper;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.gradle.api.GradleException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Making the one list file from the folder of recipes. */
public class RecipeListFileTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static File repoRecipes() {
        return new File(System.getProperty("pickrelay.repoRoot"), "recipes");
    }

    private File recipes;

    private File write(String path, String text) throws IOException {
        if (recipes == null) {
            recipes = temp.newFolder("recipes");
        }
        File file = new File(recipes, path);
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
        return file;
    }

    private static String recipe(String id) {
        return "{\n  \"schema\": 1,\n  \"id\": \"" + id + "\",\n  \"name\": {\"en\": \"A recipe\", \"ko\": \"레시피 — 금액까지\"}\n}\n";
    }

    private void refused(String word) {
        try {
            RecipeListFile.build(recipes);
            fail("should have been refused");
        } catch (GradleException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains(word));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theListOfTheRepositoryHoldsItsRecipesWhole() throws IOException {
        String text = RecipeListFile.build(repoRecipes());
        Map<String, Object> list = (Map<String, Object>) new JsonSlurper().parseText(text);
        Map<String, Object> source = (Map<String, Object>) new JsonSlurper().parse(new File(repoRecipes(), "list.json"), "UTF-8");
        assertEquals(1, list.get("schema"));
        assertEquals(source.get("version"), list.get("version"));
        assertEquals(source.get("published"), list.get("published"));
        List<String> folders = (List<String>) source.get("recipes");
        List<Map<String, Object>> recipes = (List<Map<String, Object>>) list.get("recipes");
        assertEquals(folders.size(), recipes.size());
        assertTrue("the repository has recipes", !recipes.isEmpty());
        for (int i = 0; i < folders.size(); i++) {
            Object alone = new JsonSlurper().parse(new File(repoRecipes(), folders.get(i) + "/recipe.json"), "UTF-8");
            assertEquals("the recipe of " + folders.get(i) + " is in the list as its file has it, in its place", alone, recipes.get(i));
        }
        RecipeListFile.Summary summary = RecipeListFile.summary(repoRecipes());
        assertEquals(source.get("version"), summary.version());
        assertEquals(source.get("published"), summary.published());
        assertEquals(folders.size(), summary.recipes());
    }

    @Test
    public void theSameFolderAlwaysGivesTheSameBytes() throws IOException {
        write("list.json", "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\",\"global/chat\"]}");
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        write("global/chat/recipe.json", recipe("global.messenger.chat"));
        write("kr/bank/tests.json", "{\"not\":\"part of the list\"}");
        String first = RecipeListFile.build(recipes);
        assertEquals("{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\n"
                + recipe("kr.bank.transactions").strip() + ",\n" + recipe("global.messenger.chat").strip() + "\n]}\n", first);
        // A checkout with the line ends of Windows, or an editor that put a mark in front, gives the same list.
        write("kr/bank/recipe.json", "\uFEFF" + recipe("kr.bank.transactions").replace("\n", "\r\n"));
        write("list.json", "{\r\n \"schema\": 1, \"version\": 7,\r\n \"published\": \"2026-12-22\", \"recipes\": [\"kr/bank\", \"global/chat\"] }\r\n");
        assertEquals(first, RecipeListFile.build(recipes));
    }

    @Test
    public void theStateOfContributionsGoesInAfterTheRecipes() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"]";
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        String recipesPart = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\n"
                + recipe("kr.bank.transactions").strip() + "\n]";
        // Nothing to tell: the list has the bytes it had before there were contributions.
        write("list.json", open + "}");
        String without = RecipeListFile.build(recipes);
        assertEquals(recipesPart + "}\n", without);
        write("list.json", open + ",\"contributions\":{}}");
        assertEquals(without, RecipeListFile.build(recipes));
        assertEquals(0, RecipeListFile.summary(recipes).contributions());

        // Lowest issue number first, whatever the order in the file, and the fields in one order.
        write("list.json", open + ",\"contributions\":{"
                + "\"1000\":{\"state\":\"removed\"},"
                + "\"131\":{\"state\":\"making\"},"
                + "\"128\":{\"app\":\"com.example.bank\",\"recipe\":\"kr.bank.transactions\",\"state\":\"added\"},"
                + "\"140\":{\"state\":\"known\",\"recipe\":\"kr.bank.transactions\",\"from\":\"15882100\"}}}");
        assertEquals(recipesPart + ",\"contributions\":{\n"
                + "\"128\":{\"state\":\"added\",\"recipe\":\"kr.bank.transactions\",\"app\":\"com.example.bank\"},\n"
                + "\"131\":{\"state\":\"making\"},\n"
                + "\"140\":{\"state\":\"known\",\"recipe\":\"kr.bank.transactions\",\"from\":\"15882100\"},\n"
                + "\"1000\":{\"state\":\"removed\"}\n"
                + "}}\n", RecipeListFile.build(recipes));
        assertEquals(4, RecipeListFile.summary(recipes).contributions());
        new JsonSlurper().parseText(RecipeListFile.build(recipes));
    }

    @Test
    public void refusesAStateOfContributionsThatAPhoneCouldNotRead() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"],\"contributions\":";
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        write("list.json", open + "[128]}");
        refused("must be an object");
        write("list.json", open + "{\"#128\":{\"state\":\"making\"}}}");
        refused("is not an issue number");
        write("list.json", open + "{\"0128\":{\"state\":\"making\"}}}");
        refused("is not an issue number");
        write("list.json", open + "{\"128\":\"making\"}}");
        refused("must be an object with \"state\"");
        write("list.json", open + "{\"128\":{\"state\":\"done\"}}}");
        refused(".state must be one of");
        write("list.json", open + "{\"128\":{\"state\":\"added\"}}}");
        refused("names the recipe it was added to");
        write("list.json", open + "{\"128\":{\"state\":\"added\",\"recipe\":\"kr.card.payments\"}}}");
        refused("must be the id of a recipe in this list");
        write("list.json", open + "{\"128\":{\"state\":\"known\",\"recipe\":\"kr.bank.transactions\",\"app\":\"not a package\"}}}");
        refused(".app must be a package name");
        write("list.json", open + "{\"128\":{\"state\":\"known\",\"recipe\":\"kr.bank.transactions\",\"from\":\"010\\\"1234\"}}}");
        refused(".from must be a sender");
        write("list.json", open + "{\"128\":{\"state\":\"known\",\"recipe\":\"kr.bank.transactions\",\"app\":\"com.example.bank\",\"from\":\"15882100\"}}}");
        refused("an app and a sender");
        write("list.json", open + "{\"128\":{\"state\":\"making\",\"app\":\"com.example.bank\"}}}");
        refused("names a source but no recipe");
        write("list.json", open + "{\"128\":{\"state\":\"making\",\"who\":\"someone\"}}}");
        refused("is not a field");
    }

    @Test
    public void aListMayBeEmpty() throws IOException {
        write("list.json", "{\"schema\":1,\"version\":1,\"published\":\"2026-12-22\",\"recipes\":[]}");
        assertEquals("{\"schema\":1,\"version\":1,\"published\":\"2026-12-22\",\"recipes\":[]}\n", RecipeListFile.build(recipes));
    }

    @Test
    public void refusesAListThatCannotBeMade() throws IOException {
        recipes = temp.newFolder("recipes");
        refused("list.json is missing");
        write("list.json", "not json");
        refused("not valid JSON");
        write("list.json", "[]");
        refused("must be a JSON object");
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        String good = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"]}";
        write("list.json", good.replace("\"schema\":1", "\"schema\":2"));
        refused("\"schema\" must be 1");
        write("list.json", good.replace("\"version\":7", "\"version\":0"));
        refused("\"version\"");
        write("list.json", good.replace("\"version\":7", "\"version\":\"7\""));
        refused("\"version\"");
        write("list.json", good.replace("\"version\":7", "\"version\":7.5"));
        refused("\"version\"");
        write("list.json", good.replace("2026-12-22", "2026-02-30"));
        refused("\"published\"");
        write("list.json", good.replace("2026-12-22", "22 December"));
        refused("\"published\"");
        write("list.json", good.replace("2026-12-22", "0000-01-01"));
        refused("\"published\"");
        write("list.json", good.replace("[\"kr/bank\"]", "[\"kr/bank\",\"kr/bank\"]"));
        refused("twice");
        write("list.json", good.replace("[\"kr/bank\"]", "[\"../outside\"]"));
        refused("must name folders");
        write("list.json", good.replace("[\"kr/bank\"]", "[\"/etc\"]"));
        refused("must name folders");
        write("list.json", good.replace("[\"kr/bank\"]", "[{\"id\":\"kr.bank.transactions\"}]"));
        refused("must name folders");
        write("list.json", good.replace("[\"kr/bank\"]", "\"kr/bank\""));
        refused("must be a list");
        write("list.json", good.replace("[\"kr/bank\"]", "[\"kr/card\"]"));
        refused("recipes/kr/card/recipe.json is missing");
        write("list.json", good);
        write("kr/bank/recipe.json", "{\"schema\":1,");
        refused("recipes/kr/bank/recipe.json is not valid JSON");
        write("kr/bank/recipe.json", "{\"schema\":1}");
        refused("must be a recipe");
        write("kr/bank/recipe.json", "[1]");
        refused("must be a recipe");
        // One recipe may come once for each shape, never twice in the same shape.
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        write("kr/bank2/recipe.json", recipe("kr.bank.transactions"));
        write("list.json", good.replace("[\"kr/bank\"]", "[\"kr/bank\",\"kr/bank2\"]"));
        refused("is in the list twice");
        write("kr/bank2/recipe.json", recipe("kr.bank.transactions").replace("\"schema\": 1", "\"schema\": 2"));
        assertTrue(RecipeListFile.build(recipes).contains("\"schema\": 2"));
    }
}
