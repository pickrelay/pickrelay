package io.github.pickyrelay.buildlogic;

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
        return new File(System.getProperty("pickyrelay.repoRoot"), "recipes");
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

    /**
     * The parsers for servers carry a copy of the list (parsers/README.md). Their own tests look at the recipes in it,
     * which is all a parser reads; the whole file is compared here, where it is made, so that no test has to know how.
     */
    @Test
    public void theParsersForServersCarryTheListOfTheRepositoryLetterForLetter() throws IOException {
        String made = RecipeListFile.build(repoRecipes());
        for (String copy : List.of("parsers/js/recipe-list.json", "parsers/python/src/pickyrelay_parser/recipe-list.json")) {
            File file = new File(System.getProperty("pickyrelay.repoRoot"), copy);
            assertTrue(copy + " is not what recipes/ gives now. Make it again: ./gradlew :app:parserRecipeLists",
                    made.equals(Files.readString(file.toPath(), StandardCharsets.UTF_8)));
        }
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
    @SuppressWarnings("unchecked")
    public void theNewestVersionOfAnAppGoesInLast() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"]";
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        String recipesPart = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\n"
                + recipe("kr.bank.transactions").strip() + "\n]";
        // No version announced: the list has the bytes it had before there was such a field.
        write("list.json", open + "}");
        String without = RecipeListFile.build(recipes);
        write("list.json", open + ",\"releases\":{}}");
        assertEquals(without, RecipeListFile.build(recipes));
        assertEquals(0, RecipeListFile.summary(recipes).releases());

        // The ids in order, the fields in one order, the languages in order, whatever the order in the file.
        write("list.json", open + ",\"releases\":{"
                + "\"org.example.other\":{\"code\":40,\"version\":\"4.0\"},"
                + "\"io.github.pickyrelay\":{\"notes\":{\"ko\":\"알림을 \\\"더\\\" 빨리 보내요 \\\\ 끝\",\"en\":\"Sends faster\"},\"version\":\"1.1.0\",\"code\":2}},"
                + "\"contributions\":{\"131\":{\"state\":\"making\"}}}");
        String built = RecipeListFile.build(recipes);
        assertEquals(recipesPart + ",\"contributions\":{\n\"131\":{\"state\":\"making\"}\n}"
                + ",\"releases\":{\n"
                + "\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"en\":\"Sends faster\","
                + "\"ko\":\"알림을 \\\"더\\\" 빨리 보내요 \\\\ 끝\"}},\n"
                + "\"org.example.other\":{\"version\":\"4.0\",\"code\":40}\n"
                + "}}\n", built);
        assertEquals(2, RecipeListFile.summary(recipes).releases());
        // What was written comes back letter for letter.
        Map<String, Object> list = (Map<String, Object>) new JsonSlurper().parseText(built);
        Map<String, Object> ours = (Map<String, Object>) ((Map<String, Object>) list.get("releases")).get("io.github.pickyrelay");
        assertEquals("알림을 \"더\" 빨리 보내요 \\ 끝", ((Map<String, Object>) ours.get("notes")).get("ko"));
        assertEquals(2, ours.get("code"));
    }

    private static final String KR_EXAMPLE = "{\n  \"sample\": \"입금 73,000원\",\n  \"sender\": \"1588-0000\",\n  \"alert\": {\n"
            + "    \"source\": \"sms\",\n    \"from\": \"15882100\",\n    \"text\": \"농협 입금73,000원 홍길동\",\n"
            + "    \"sorted\": {\"direction\": \"in\", \"amount\": \"73,000원\", \"counterparty\": \"홍길동\", \"institution\": \"농협은행\"}\n  }\n}\n";
    private static final String US_EXAMPLE = "{\"sample\":\"You received $120.00\",\"alert\":{\"source\":\"push\","
            + "\"app\":\"com.example.bank\",\"label\":\"Example Bank\",\"title\":\"You received a payment\",\"text\":\"Jane Doe sent you $120.00.\"}}";

    @Test
    @SuppressWarnings("unchecked")
    public void theExamplesOfTheCountriesGoInAfterTheRecipes() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"]";
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        write("kr/example.json", KR_EXAMPLE);
        write("us/example.json", US_EXAMPLE);
        String recipesPart = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\n"
                + recipe("kr.bank.transactions").strip() + "\n]";
        // No example named: the list has the bytes it had before there was such a field, whatever files lie about.
        write("list.json", open + "}");
        String without = RecipeListFile.build(recipes);
        assertEquals(recipesPart + "}\n", without);
        write("list.json", open + ",\"examples\":[]}");
        assertEquals(without, RecipeListFile.build(recipes));
        assertEquals(0, RecipeListFile.summary(recipes).examples());

        // The countries in the order of their codes, whatever the order in the file; each example as its file has it.
        write("list.json", open + ",\"examples\":[\"us\",\"kr\"],\"contributions\":{\"131\":{\"state\":\"making\"}}}");
        String built = RecipeListFile.build(recipes);
        assertEquals(recipesPart + ",\"examples\":{\n\"KR\":" + KR_EXAMPLE.strip() + ",\n\"US\":" + US_EXAMPLE + "\n}"
                + ",\"contributions\":{\n\"131\":{\"state\":\"making\"}\n}}\n", built);
        assertEquals(2, RecipeListFile.summary(recipes).examples());
        Map<String, Object> list = (Map<String, Object>) new JsonSlurper().parseText(built);
        Map<String, Object> examples = (Map<String, Object>) list.get("examples");
        assertEquals(new JsonSlurper().parseText(KR_EXAMPLE), examples.get("KR"));
        assertEquals("You received $120.00", ((Map<String, Object>) examples.get("US")).get("sample"));
        // A checkout with the line ends of Windows, or an editor that put a mark in front, gives the same list.
        write("kr/example.json", "\uFEFF" + KR_EXAMPLE.replace("\n", "\r\n"));
        assertEquals(built, RecipeListFile.build(recipes));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theListOfTheRepositoryHoldsTheExamplesOfItsCountries() throws IOException {
        Map<String, Object> list = (Map<String, Object>) new JsonSlurper().parseText(RecipeListFile.build(repoRecipes()));
        Map<String, Object> source = (Map<String, Object>) new JsonSlurper().parse(new File(repoRecipes(), "list.json"), "UTF-8");
        List<String> folders = (List<String>) source.get("examples");
        Map<String, Object> examples = (Map<String, Object>) list.get("examples");
        assertTrue("the repository has examples", folders != null && !folders.isEmpty());
        assertEquals(folders.size(), examples.size());
        for (String folder : folders) {
            Object alone = new JsonSlurper().parse(new File(repoRecipes(), folder + "/example.json"), "UTF-8");
            assertEquals("the example of " + folder + " is in the list as its file has it", alone, examples.get(folder.toUpperCase(java.util.Locale.ROOT)));
        }
        assertEquals(folders.size(), RecipeListFile.summary(repoRecipes()).examples());
    }

    @Test
    public void refusesAnExampleThatAPhoneCouldNotRead() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[],\"examples\":";
        write("list.json", open + "{\"KR\":{}}}");
        refused("must be a list of country folders");
        write("list.json", open + "[\"KR\"]}");
        refused("must name country folders such as kr");
        write("list.json", open + "[\"kr\",\"kr\"]}");
        write("kr/example.json", KR_EXAMPLE);
        refused("names kr twice");
        write("list.json", open + "[\"kr\",\"us\"]}");
        refused("recipes/us/example.json is missing");

        write("list.json", open + "[\"kr\"]}");
        write("kr/example.json", "{\"sample\": \"입금\",}");
        refused("recipes/kr/example.json is not valid JSON");
        write("kr/example.json", "[]");
        refused("must be a JSON object");
        write("kr/example.json", "{}");
        refused("says nothing");
        write("kr/example.json", "{\"sample\":\"입금 73,000원\",\"url\":\"https://example.com\"}");
        refused(".url is not a field");
        write("kr/example.json", "{\"sample\":\"입금\\n73,000원\"}");
        refused("\"sample\" must be one line");
        write("kr/example.json", "{\"sample\":\" 입금 73,000원\"}");
        refused("\"sample\" must be one line");
        write("kr/example.json", "{\"sample\":\"" + "가".repeat(41) + "\"}");
        refused("\"sample\" must be one line of at most 40 characters");
        write("kr/example.json", "{\"sender\":\"1588 0000 번\"}");
        refused("\"sender\" must be shaped like a sender");
        // A field that holds null is there: a phone would take the whole example for one it cannot read.
        write("kr/example.json", "{\"sample\":\"입금 73,000원\",\"sender\":null}");
        refused("\"sender\" must be shaped like a sender");
        write("kr/example.json", "{\"sample\":\"입금 73,000원\",\"alert\":null}");
        refused("\"alert\" must be an object");
        write("kr/example.json", "{\"alert\":\"농협 입금\"}");
        refused("\"alert\" must be an object");
        write("kr/example.json", "{\"alert\":{\"source\":\"email\",\"text\":\"농협 입금\"}}");
        refused(".source must be \"sms\" (a text) or \"push\" (an app notification)");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"from\":\"15882100\"}}");
        refused(".text must be one line");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"text\":\"농협 입금\"}}");
        refused(".from must be the sender");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"from\":\"15882100\",\"label\":\"농협\",\"text\":\"농협 입금\"}}");
        refused(".label is for an app notification");
        write("kr/example.json", "{\"alert\":{\"source\":\"push\",\"app\":\"Example Bank\",\"label\":\"Example Bank\",\"text\":\"Paid\"}}");
        refused(".app must be a package name");
        write("kr/example.json", "{\"alert\":{\"source\":\"push\",\"app\":\"com.example.bank\",\"text\":\"Paid\"}}");
        refused(".label must be one line");
        write("kr/example.json", "{\"alert\":{\"source\":\"push\",\"app\":\"com.example.bank\",\"label\":\"Example Bank\",\"from\":\"12345\",\"text\":\"Paid\"}}");
        refused(".from is for a text");
        write("kr/example.json", "{\"alert\":{\"source\":\"push\",\"app\":\"com.example.bank\",\"label\":\"Example Bank\",\"text\":\"Paid\",\"to\":\"https://example.com\"}}");
        refused(".to is not a field");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"from\":\"15882100\",\"text\":\"농협 입금\",\"sorted\":{\"direction\":\"payment\",\"amount\":\"73,000원\"}}}");
        refused(".sorted.direction must be");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"from\":\"15882100\",\"text\":\"농협 입금\",\"sorted\":{\"direction\":\"in\"}}}");
        refused(".sorted.amount must be one line");
        write("kr/example.json", "{\"alert\":{\"source\":\"sms\",\"from\":\"15882100\",\"text\":\"농협 입금\",\"sorted\":{\"direction\":\"in\",\"amount\":\"73,000원\",\"currency\":\"KRW\"}}}");
        refused(".sorted.currency is not a field");

        // Every problem of every example is told at once.
        write("list.json", open + "[\"kr\",\"us\"]}");
        write("kr/example.json", "{}");
        write("us/example.json", "{\"sample\":\"\"}");
        try {
            RecipeListFile.build(recipes);
            fail("should have been refused");
        } catch (GradleException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("recipes/kr/example.json says nothing"));
            assertTrue(expected.getMessage(), expected.getMessage().contains("recipes/us/example.json: \"sample\" must be one line"));
        }
        write("kr/example.json", KR_EXAMPLE);
        write("us/example.json", US_EXAMPLE);
        RecipeListFile.build(recipes);
    }

    @Test
    public void refusesANewestVersionThatAPhoneCouldNotRead() throws IOException {
        String open = "{\"schema\":1,\"version\":7,\"published\":\"2026-12-22\",\"recipes\":[\"kr/bank\"],\"releases\":";
        write("kr/bank/recipe.json", recipe("kr.bank.transactions"));
        write("list.json", open + "[\"1.1.0\"]}");
        refused("must be an object");
        write("list.json", open + "{\"pickyrelay\":{\"version\":\"1.1.0\",\"code\":2}}}");
        refused("is not an application id");
        write("list.json", open + "{\"io.github.pickyrelay\":\"1.1.0\"}}");
        refused("must be an object with");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\"}}}");
        refused(".code must be");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":\"2\"}}}");
        refused(".code must be");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":0}}}");
        refused(".code must be");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"code\":2}}}");
        refused(".version must be");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0 <b>\",\"code\":2}}}");
        refused(".version must be");
        // Where a new version is fetched from is written in the app, never in the list.
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"url\":\"https://example.com/app.apk\"}}}");
        refused(".url is not a field");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":\"Sends faster\"}}}");
        refused(".notes must be an object");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"Korean\":\"빨라요\"}}}}");
        refused("is not a language");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"ko\":\"첫 줄\\n둘째 줄\"}}}}");
        refused("must be one line");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"ko\":\" 빨라요\"}}}}");
        refused("must be one line");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"ko\":\"" + "가".repeat(201) + "\"}}}}");
        refused("must be one line");
        write("list.json", open + "{\"io.github.pickyrelay\":{\"version\":\"1.1.0\",\"code\":2,\"notes\":{\"ko\":\"" + "가".repeat(200) + "\"}}}}");
        RecipeListFile.build(recipes);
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
