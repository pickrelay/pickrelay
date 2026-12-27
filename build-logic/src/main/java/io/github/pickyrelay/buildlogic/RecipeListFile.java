package io.github.pickyrelay.buildlogic;

import groovy.json.JsonSlurper;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;

/**
 * Makes the recipe list file (contracts/list.md §2) from the folder {@code recipes/}: {@code list.json} there names the
 * recipe folders in the order of the screens, and this puts every {@code recipe.json} it names into one file, whole.
 * The examples of the countries it names ({@code <country>/example.json}) go in after the recipes. The same file is
 * built into the app and, signed by the maintainer, offered for download.
 *
 * <p>Each recipe and each example goes in exactly as its file is written, so the same folder always gives the same
 * bytes. Whether the recipes are right is not judged here: the tests of the project read every recipe and its test
 * texts. An example is judged here, to the letter of contracts/list.md §2-3: a phone has no test that would catch it.
 */
public final class RecipeListFile {
    public static final int SCHEMA = 1;

    private static final Pattern FOLDER = Pattern.compile("[a-z0-9][a-z0-9-]*(/[a-z0-9][a-z0-9-]*)*");
    private static final Pattern RECIPE_ID = Pattern.compile("[a-z]{2,10}(\\.[a-z0-9]+){1,4}");
    private static final Pattern DAY = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    // What may stand in the state of a contribution (contracts/list.md §2-1). None of it needs escaping in JSON.
    private static final Pattern ISSUE = Pattern.compile("[1-9][0-9]{0,9}");
    private static final List<String> STATES = List.of("making", "added", "known", "removed");
    private static final List<String> STATE_FIELDS = List.of("state", "recipe", "app", "from");
    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final Pattern SENDER = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 ._&+-]{0,18}[A-Za-z0-9]");
    // What may stand in the newest version of an app (contracts/list.md §2-2).
    private static final List<String> RELEASE_FIELDS = List.of("version", "code", "notes");
    private static final Pattern VERSION_NAME = Pattern.compile("[0-9A-Za-z][0-9A-Za-z.+-]{0,31}");
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}");
    /** One line on a phone's screen: no longer, counted in characters as the person reads them. */
    private static final int MAX_NOTE = 200;
    // What may stand in the example of a country (contracts/list.md §2-3).
    private static final Pattern COUNTRY_FOLDER = Pattern.compile("[a-z]{2}");
    private static final List<String> EXAMPLE_FIELDS = List.of("sample", "sender", "alert");
    private static final List<String> ALERT_FIELDS = List.of("source", "from", "app", "label", "title", "text", "sorted");
    private static final List<String> SORTED_FIELDS = List.of("direction", "amount", "counterparty", "institution");
    private static final int MAX_NAME = 40;
    private static final int MAX_TITLE = 100;
    private static final int MAX_TEXT = 300;

    private RecipeListFile() {
    }

    /** The number and the day of a list, for telling the person who signs it what is being signed. */
    public record Summary(int version, String published, int recipes, int examples, int contributions, int releases) {
    }

    /** The list file for the folder {@code recipes/}. */
    public static String build(File recipesDir) {
        return read(recipesDir).text;
    }

    public static Summary summary(File recipesDir) {
        Built built = read(recipesDir);
        return new Summary(built.version, built.published, built.recipes, built.examples, built.contributions, built.releases);
    }

    private record Built(String text, int version, String published, int recipes, int examples, int contributions, int releases) {
    }

    private static Built read(File recipesDir) {
        File listFile = new File(recipesDir, "list.json");
        if (!listFile.isFile()) {
            throw new GradleException("recipes/list.json is missing: it names the recipe folders in the order of the screens");
        }
        if (!(parse(text(listFile), "recipes/list.json") instanceof Map<?, ?> root)) {
            throw new GradleException("recipes/list.json must be a JSON object");
        }
        List<String> problems = new ArrayList<>();
        if (!(root.get("schema") instanceof Integer schema) || schema != SCHEMA) {
            problems.add("\"schema\" must be " + SCHEMA);
        }
        int version = root.get("version") instanceof Integer number ? number : 0;
        if (version < 1) {
            problems.add("\"version\" must be a whole number, 1 or more: it goes up by one with every list that is published");
        }
        String published = root.get("published") instanceof String text ? text : "";
        if (!DAY.matcher(published).matches() || !isDay(published)) {
            problems.add("\"published\" must be a day such as 2026-12-22");
        }
        List<String> folders = new ArrayList<>();
        if (root.get("recipes") instanceof List<?> entries) {
            for (Object entry : entries) {
                if (entry instanceof String folder && FOLDER.matcher(folder).matches()) {
                    if (folders.contains(folder)) {
                        problems.add("\"recipes\" names " + folder + " twice");
                    }
                    folders.add(folder);
                } else {
                    problems.add("\"recipes\" must name folders such as kr/bank, not " + entry);
                }
            }
        } else {
            problems.add("\"recipes\" must be a list of folder names");
        }

        List<String> recipes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String folder : folders) {
            String where = "recipes/" + folder + "/recipe.json";
            File file = new File(recipesDir, folder + "/recipe.json");
            if (!file.isFile()) {
                problems.add(where + " is missing");
                continue;
            }
            // The file goes into the list as it is written, so it must be JSON to the letter.
            String text = text(file).strip();
            Object parsed;
            try {
                parsed = parse(text, where);
            } catch (GradleException e) {
                problems.add(e.getMessage());
                continue;
            }
            if (!(parsed instanceof Map<?, ?> recipe) || !(recipe.get("schema") instanceof Integer shape) || shape < 1
                    || !(recipe.get("id") instanceof String id) || !RECIPE_ID.matcher(id).matches()) {
                problems.add(where + " must be a recipe: an object with \"schema\" and \"id\"");
                continue;
            }
            if (!seen.add(id + " " + shape)) {
                problems.add(where + ": the recipe " + id + " (schema " + shape + ") is in the list twice");
            }
            recipes.add(text);
        }
        Set<String> ids = new HashSet<>();
        for (String key : seen) {
            ids.add(key.substring(0, key.indexOf(' ')));
        }
        List<String> examples = examples(recipesDir, root.get("examples"), problems);
        List<String> contributions = contributions(root.get("contributions"), ids, problems);
        List<String> releases = releases(root.get("releases"), problems);
        if (!problems.isEmpty()) {
            throw new GradleException("The recipe list cannot be made:\n - " + String.join("\n - ", problems));
        }

        StringBuilder out = new StringBuilder();
        out.append("{\"schema\":").append(SCHEMA)
                .append(",\"version\":").append(version)
                .append(",\"published\":\"").append(published).append("\"")
                .append(",\"recipes\":[");
        for (int i = 0; i < recipes.size(); i++) {
            out.append(i == 0 ? "\n" : ",\n").append(recipes.get(i));
        }
        out.append(recipes.isEmpty() ? "]" : "\n]");
        // The examples of the countries, each as its file has it. No line while there is none.
        if (!examples.isEmpty()) {
            out.append(",\"examples\":{");
            for (int i = 0; i < examples.size(); i++) {
                out.append(i == 0 ? "\n" : ",\n").append(examples.get(i));
            }
            out.append("\n}");
        }
        // Left out while there is nothing to tell, so that a list without contributions keeps the bytes it always had.
        if (!contributions.isEmpty()) {
            out.append(",\"contributions\":{");
            for (int i = 0; i < contributions.size(); i++) {
                out.append(i == 0 ? "\n" : ",\n").append(contributions.get(i));
            }
            out.append("\n}");
        }
        // The same for the newest versions of the apps: no line while no version is announced.
        if (!releases.isEmpty()) {
            out.append(",\"releases\":{");
            for (int i = 0; i < releases.size(); i++) {
                out.append(i == 0 ? "\n" : ",\n").append(releases.get(i));
            }
            out.append("\n}");
        }
        out.append("}\n");
        return new Built(out.toString(), version, published, recipes.size(), examples.size(), contributions.size(), releases.size());
    }

    /**
     * What an alert about money looks like in each country (contracts/list.md §2-3): one entry per country, in the
     * order of the country codes, each as its file is written. {@code recipes/list.json} names the folders under
     * {@code "examples"} ({@code kr} for {@code recipes/kr/example.json}); the folder is the country.
     *
     * <p>An app shows these before it has read anything and sends the alert of its country as its test. A phone skips
     * an example it cannot read, and then shows the one of no country: so one that a phone could not read is refused
     * here, where the person who wrote it is told why.
     */
    private static List<String> examples(File recipesDir, Object value, List<String> problems) {
        List<String> lines = new ArrayList<>();
        if (value == null) {
            return lines;
        }
        if (!(value instanceof List<?> entries)) {
            problems.add("\"examples\" must be a list of country folders such as kr");
            return lines;
        }
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Object entry : entries) {
            if (!(entry instanceof String folder) || !COUNTRY_FOLDER.matcher(folder).matches()) {
                problems.add("\"examples\" must name country folders such as kr, not " + entry);
                continue;
            }
            String country = folder.toUpperCase(java.util.Locale.ROOT);
            if (sorted.containsKey(country)) {
                problems.add("\"examples\" names " + folder + " twice");
                continue;
            }
            String where = "recipes/" + folder + "/example.json";
            File file = new File(recipesDir, folder + "/example.json");
            if (!file.isFile()) {
                problems.add(where + " is missing");
                continue;
            }
            // The file goes into the list as it is written, so it must be JSON to the letter.
            String text = text(file).strip();
            Object parsed;
            try {
                parsed = parse(text, where);
            } catch (GradleException e) {
                problems.add(e.getMessage());
                continue;
            }
            if (!(parsed instanceof Map<?, ?> example)) {
                problems.add(where + " must be a JSON object");
                continue;
            }
            int before = problems.size();
            example(example, where, problems);
            if (problems.size() == before) {
                sorted.put(country, "\"" + country + "\":" + text);
            }
        }
        lines.addAll(sorted.values());
        return lines;
    }

    private static void example(Map<?, ?> example, String where, List<String> problems) {
        onlyFields(example, EXAMPLE_FIELDS, where, problems);
        // A field that is there is read, also when it holds null: a phone would not read that example at all.
        if (!example.containsKey("sample") && !example.containsKey("sender") && !example.containsKey("alert")) {
            problems.add(where + " says nothing: an example has \"sample\", \"sender\" or \"alert\"");
        }
        if (example.containsKey("sample")) {
            line(example.get("sample"), MAX_NAME, where + ": \"sample\"", problems);
        }
        if (example.containsKey("sender") && !(example.get("sender") instanceof String sender && SENDER.matcher(sender).matches())) {
            problems.add(where + ": \"sender\" must be shaped like a sender, such as 1588-0000");
        }
        if (!example.containsKey("alert")) {
            return;
        }
        if (!(example.get("alert") instanceof Map<?, ?> alert)) {
            problems.add(where + ": \"alert\" must be an object");
            return;
        }
        String at = where + ": \"alert\"";
        onlyFields(alert, ALERT_FIELDS, at, problems);
        line(alert.get("text"), MAX_TEXT, at + ".text", problems);
        String source = alert.get("source") instanceof String text ? text : "";
        if (source.equals("sms")) {
            if (!(alert.get("from") instanceof String from) || !SENDER.matcher(from).matches()) {
                problems.add(at + ".from must be the sender of the text as a recipe writes it, such as 15882100");
            }
            for (String field : List.of("app", "label", "title")) {
                if (alert.containsKey(field)) {
                    problems.add(at + "." + field + " is for an app notification: a text has a sender only");
                }
            }
        } else if (source.equals("push")) {
            if (!(alert.get("app") instanceof String app) || !PACKAGE.matcher(app).matches()) {
                problems.add(at + ".app must be a package name such as com.example.app");
            }
            line(alert.get("label"), MAX_NAME, at + ".label", problems);
            if (alert.containsKey("title")) {
                line(alert.get("title"), MAX_TITLE, at + ".title", problems);
            }
            if (alert.containsKey("from")) {
                problems.add(at + ".from is for a text: an app notification has an app only");
            }
        } else {
            problems.add(at + ".source must be \"sms\" (a text) or \"push\" (an app notification)");
        }
        if (!alert.containsKey("sorted")) {
            return;
        }
        if (!(alert.get("sorted") instanceof Map<?, ?> shown)) {
            problems.add(at + ".sorted must be an object");
            return;
        }
        onlyFields(shown, SORTED_FIELDS, at + ".sorted", problems);
        if (!(shown.get("direction") instanceof String direction) || !List.of("in", "out").contains(direction)) {
            problems.add(at + ".sorted.direction must be \"in\" (money came in) or \"out\" (money went out)");
        }
        line(shown.get("amount"), MAX_NAME, at + ".sorted.amount", problems);
        for (String field : List.of("counterparty", "institution")) {
            if (shown.containsKey(field)) {
                line(shown.get(field), MAX_NAME, at + ".sorted." + field, problems);
            }
        }
    }

    private static void onlyFields(Map<?, ?> object, List<String> fields, String where, List<String> problems) {
        for (Object field : object.keySet()) {
            if (!fields.contains(String.valueOf(field))) {
                problems.add(where + "." + field + " is not a field (the fields are " + fields + ")");
            }
        }
    }

    /** One line a screen shows as it is: there, not blank, not long, without a space in front or behind. */
    private static void line(Object value, int most, String where, List<String> problems) {
        if (!(value instanceof String text) || text.isBlank() || !text.equals(text.strip())
                || text.codePointCount(0, text.length()) > most || text.codePoints().anyMatch(RecipeListFile::breaksLine)) {
            problems.add(where + " must be one line of at most " + most + " characters, without a space in front or behind");
        }
    }

    /**
     * How far each contributed format has come (contracts/list.md §2-1), one line of JSON per issue, lowest number
     * first. The maintainer writes it in {@code recipes/list.json} under {@code "contributions"}.
     *
     * @param recipeIds the recipes of this list: a contribution cannot be "added" to another one
     */
    private static List<String> contributions(Object value, Set<String> recipeIds, List<String> problems) {
        List<String> lines = new ArrayList<>();
        if (value == null) {
            return lines;
        }
        if (!(value instanceof Map<?, ?> entries)) {
            problems.add("\"contributions\" must be an object: issue number to how far that contribution has come");
            return lines;
        }
        TreeMap<Long, String> sorted = new TreeMap<>();
        for (Map.Entry<?, ?> entry : entries.entrySet()) {
            String issue = String.valueOf(entry.getKey());
            String where = "\"contributions\"." + issue;
            if (!ISSUE.matcher(issue).matches()) {
                problems.add(where + " is not an issue number such as 128");
                continue;
            }
            if (!(entry.getValue() instanceof Map<?, ?> fields)) {
                problems.add(where + " must be an object with \"state\"");
                continue;
            }
            boolean right = true;
            for (Object field : fields.keySet()) {
                if (!STATE_FIELDS.contains(String.valueOf(field))) {
                    problems.add(where + "." + field + " is not a field (the fields are " + STATE_FIELDS + ")");
                    right = false;
                }
            }
            String state = fields.get("state") instanceof String text ? text : "";
            if (!STATES.contains(state)) {
                problems.add(where + ".state must be one of " + STATES);
                right = false;
            }
            String recipe = fields.get("recipe") instanceof String text ? text : null;
            if (fields.get("recipe") != null && (recipe == null || !recipeIds.contains(recipe))) {
                problems.add(where + ".recipe must be the id of a recipe in this list");
                right = false;
            }
            if (state.equals("added") && recipe == null) {
                problems.add(where + ": a contribution that is \"added\" names the recipe it was added to");
                right = false;
            }
            String app = fields.get("app") instanceof String text ? text : null;
            if (fields.get("app") != null && (app == null || !PACKAGE.matcher(app).matches())) {
                problems.add(where + ".app must be a package name such as com.example.app");
                right = false;
            }
            String from = fields.get("from") instanceof String text ? text : null;
            if (fields.get("from") != null && (from == null || !SENDER.matcher(from).matches())) {
                problems.add(where + ".from must be a sender as a recipe writes it, such as 15882100");
                right = false;
            }
            if (app != null && from != null) {
                problems.add(where + " names an app and a sender: a contribution came from one of the two");
                right = false;
            }
            if ((app != null || from != null) && recipe == null) {
                problems.add(where + " names a source but no recipe");
                right = false;
            }
            if (!right) {
                continue;
            }
            StringBuilder line = new StringBuilder("\"").append(issue).append("\":{\"state\":\"").append(state).append("\"");
            if (recipe != null) {
                line.append(",\"recipe\":\"").append(recipe).append("\"");
            }
            if (app != null) {
                line.append(",\"app\":\"").append(app).append("\"");
            }
            if (from != null) {
                line.append(",\"from\":\"").append(from).append("\"");
            }
            sorted.put(Long.parseLong(issue), line.append("}").toString());
        }
        lines.addAll(sorted.values());
        return lines;
    }

    /**
     * The newest version of each app that reads this list (contracts/list.md §2-2), one line of JSON per application
     * id, in the order of the ids. The maintainer writes it in {@code recipes/list.json} under {@code "releases"}
     * after that version can be downloaded. The list never says where: the address is written in the app.
     */
    private static List<String> releases(Object value, List<String> problems) {
        List<String> lines = new ArrayList<>();
        if (value == null) {
            return lines;
        }
        if (!(value instanceof Map<?, ?> entries)) {
            problems.add("\"releases\" must be an object: the application id of an app to its newest version");
            return lines;
        }
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<?, ?> entry : entries.entrySet()) {
            String id = String.valueOf(entry.getKey());
            String where = "\"releases\"." + id;
            if (!PACKAGE.matcher(id).matches()) {
                problems.add(where + " is not an application id such as io.github.pickyrelay");
                continue;
            }
            if (!(entry.getValue() instanceof Map<?, ?> fields)) {
                problems.add(where + " must be an object with \"version\" and \"code\"");
                continue;
            }
            boolean right = true;
            for (Object field : fields.keySet()) {
                if (!RELEASE_FIELDS.contains(String.valueOf(field))) {
                    problems.add(where + "." + field + " is not a field (the fields are " + RELEASE_FIELDS + ")");
                    right = false;
                }
            }
            String name = fields.get("version") instanceof String text ? text : "";
            if (!VERSION_NAME.matcher(name).matches()) {
                problems.add(where + ".version must be the version as people read it, such as 1.1.0");
                right = false;
            }
            int code = fields.get("code") instanceof Integer number ? number : 0;
            if (code < 1) {
                problems.add(where + ".code must be the version code of that version: a whole number, 1 or more");
                right = false;
            }
            TreeMap<String, String> notes = new TreeMap<>();
            if (fields.get("notes") instanceof Map<?, ?> written) {
                for (Map.Entry<?, ?> note : written.entrySet()) {
                    String language = String.valueOf(note.getKey());
                    String line = note.getValue() instanceof String text ? text : null;
                    if (!LANGUAGE.matcher(language).matches()) {
                        problems.add(where + ".notes." + language + " is not a language such as en or ko");
                        right = false;
                    } else if (line == null || line.isBlank() || !line.equals(line.strip())
                            || line.codePointCount(0, line.length()) > MAX_NOTE || line.codePoints().anyMatch(RecipeListFile::breaksLine)) {
                        problems.add(where + ".notes." + language + " must be one line of at most " + MAX_NOTE
                                + " characters, without a space in front or behind");
                        right = false;
                    } else {
                        notes.put(language, line);
                    }
                }
            } else if (fields.get("notes") != null) {
                problems.add(where + ".notes must be an object: a language to one line about what changed");
                right = false;
            }
            if (!right) {
                continue;
            }
            StringBuilder line = new StringBuilder("\"").append(id).append("\":{\"version\":\"").append(name)
                    .append("\",\"code\":").append(code);
            if (!notes.isEmpty()) {
                line.append(",\"notes\":{");
                boolean first = true;
                for (Map.Entry<String, String> note : notes.entrySet()) {
                    line.append(first ? "" : ",").append("\"").append(note.getKey()).append("\":").append(quoted(note.getValue()));
                    first = false;
                }
                line.append("}");
            }
            sorted.put(id, line.append("}").toString());
        }
        lines.addAll(sorted.values());
        return lines;
    }

    /** A control character, or one of the two that end a line or a paragraph: none of them stands in one line. */
    private static boolean breaksLine(int c) {
        return Character.isISOControl(c) || c == 0x2028 || c == 0x2029;
    }

    /** A line without control characters as a JSON string: only the quote and the backslash need escaping. */
    private static String quoted(String line) {
        return "\"" + line.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** A day of the years 0001 to 9999: the days every engine that reads the list takes. */
    private static boolean isDay(String text) {
        try {
            return LocalDate.parse(text).getYear() >= 1;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static Object parse(String text, String where) {
        String problem = StrictJson.problem(text);
        if (problem != null) {
            throw new GradleException(where + " is not valid JSON: " + problem);
        }
        try {
            return new JsonSlurper().parseText(text);
        } catch (RuntimeException e) {
            throw new GradleException(where + " is not valid JSON: " + e.getMessage(), e);
        }
    }

    /**
     * The text of a file, the same on every computer: without a byte order mark, and with the line ends of this
     * repository even where a checkout turned them into the ones of Windows. A line break never stands inside a JSON
     * text unescaped, so this changes only the space between the parts.
     */
    private static String text(File file) {
        String text;
        try {
            text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new GradleException(file.getName() + " cannot be read as UTF-8: " + e.getMessage(), e);
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }
}
