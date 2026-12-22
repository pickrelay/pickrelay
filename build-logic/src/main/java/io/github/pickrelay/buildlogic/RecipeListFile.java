package io.github.pickrelay.buildlogic;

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
 * The same file is built into the app and, signed by the maintainer, offered for download.
 *
 * <p>Each recipe goes in exactly as its file is written, so the same folder always gives the same bytes. Whether the
 * recipes are right is not judged here: the tests of the project read every recipe and its test texts.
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

    private RecipeListFile() {
    }

    /** The number and the day of a list, for telling the person who signs it what is being signed. */
    public record Summary(int version, String published, int recipes, int contributions) {
    }

    /** The list file for the folder {@code recipes/}. */
    public static String build(File recipesDir) {
        return read(recipesDir).text;
    }

    public static Summary summary(File recipesDir) {
        Built built = read(recipesDir);
        return new Summary(built.version, built.published, built.recipes, built.contributions);
    }

    private record Built(String text, int version, String published, int recipes, int contributions) {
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
        List<String> contributions = contributions(root.get("contributions"), ids, problems);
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
        // Left out while there is nothing to tell, so that a list without contributions keeps the bytes it always had.
        if (!contributions.isEmpty()) {
            out.append(",\"contributions\":{");
            for (int i = 0; i < contributions.size(); i++) {
                out.append(i == 0 ? "\n" : ",\n").append(contributions.get(i));
            }
            out.append("\n}");
        }
        out.append("}\n");
        return new Built(out.toString(), version, published, recipes.size(), contributions.size());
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
