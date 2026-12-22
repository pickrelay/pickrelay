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

    private RecipeListFile() {
    }

    /** The number and the day of a list, for telling the person who signs it what is being signed. */
    public record Summary(int version, String published, int recipes) {
    }

    /** The list file for the folder {@code recipes/}. */
    public static String build(File recipesDir) {
        return read(recipesDir).text;
    }

    public static Summary summary(File recipesDir) {
        Built built = read(recipesDir);
        return new Summary(built.version, built.published, built.recipes);
    }

    private record Built(String text, int version, String published, int recipes) {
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
        out.append(recipes.isEmpty() ? "]}\n" : "\n]}\n");
        return new Built(out.toString(), version, published, recipes.size());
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
