package io.github.pickyrelay.buildlogic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the screen-text tables of {@code docs/화면-글.md} and turns them into Android string files.
 *
 * <p>Section 3 of that document holds one table per group of screens:
 * {@code | 이름표 | 한국어 | English | 참고 |}. The first cell is the resource name. Rules:
 * <ul>
 *   <li>{@code <br>} in a cell is a line break; {@code \|} is a pipe; {@code **bold**} and {@code {name}} stay as
 *       they are and are handled by the app when it shows the text.</li>
 *   <li>An English cell written {@code one form / other form} becomes a {@code <plurals>} resource.</li>
 *   <li>A key {@code X_play} replaces the text of {@code X} in the play edition. A key {@code X_play} without an
 *       {@code X} is kept under its own name in both editions.</li>
 *   <li>English is the default language ({@code values/}), Korean goes to {@code values-ko/}.</li>
 * </ul>
 * Section 4 holds the texts that come with recipes; they become a sample recipe list for the screens.
 *
 * <p>Nothing is written when the tables break a rule: every problem is reported with its line number.
 */
public final class ScreenTexts {
    public static final String PLAY_SUFFIX = "_play";
    /** The app name is decided by the brand ({@code brands/<id>/brand.json}), so it is not written here. */
    public static final String BRAND_KEY = "app_name";

    private static final List<String> STRING_HEADER = List.of("이름표", "한국어", "English", "참고");
    private static final List<String> RECIPE_HEADER = List.of("나라", "레시피", "Recipe", "설명", "Description");
    private static final String PLURAL_SEPARATOR = " / ";
    private static final String RECIPE_PLAY_MARK = "(Play판)";
    private static final String RECIPE_COMMON = "공통";
    /** The table names countries in Korean. The codes are not in the table. */
    private static final Map<String, String> COUNTRY_CODES = Map.of(
            "한국", "KR", "일본", "JP", "인도", "IN", "케냐", "KE", "방글라데시", "BD",
            "브라질", "BR", "인도네시아", "ID", "중국", "CN", "콜롬비아", "CO", "페루", "PE");

    private static final Pattern H2 = Pattern.compile("## (\\d+)\\. (.+)", Pattern.UNIX_LINES);
    private static final Pattern H3 = Pattern.compile("### (\\d+)-(\\d+)\\. (.+)", Pattern.UNIX_LINES);
    private static final Pattern FENCE = Pattern.compile("\\s*(```|~~~)");
    private static final Pattern KEY_CELL = Pattern.compile("`([^`]*)`");
    private static final Pattern KEY = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Pattern DELIMITER_CELL = Pattern.compile(":?-+:?");
    private static final Pattern BR = Pattern.compile("[ \\t]*<br[ \\t]*/?>[ \\t]*", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNESCAPED_PIPE = Pattern.compile("(?<!\\\\)\\|");
    private static final Pattern BAD_BACKSLASH = Pattern.compile("\\\\(?!\\|)");

    private static final String INDENT = "    ";

    private ScreenTexts() {
    }

    public record Problem(int line, String message) {
    }

    public record Plural(String one, String other) {
    }

    /** One row of a section 3 table. */
    public static final class Entry {
        public final String key;
        public final String ko;
        public final String en;
        public final String note;
        public final String section;
        public final int line;
        /** Not null when the English cell holds two forms. */
        public final Plural plural;
        /** For {@code X_play}: the key {@code X} it replaces in the play edition. */
        public String playOf;
        /** For {@code X}: the key {@code X_play} that replaces it in the play edition. */
        public String playVariant;

        Entry(String key, String ko, String en, String note, String section, int line, Plural plural) {
            this.key = key;
            this.ko = ko;
            this.en = en;
            this.note = note;
            this.section = section;
            this.line = line;
            this.plural = plural;
        }

        public String text(String language) {
            return language.equals("ko") ? ko : en;
        }
    }

    /** One row of the section 4 table. */
    public record RecipeRow(int line, String country, boolean playOnly, String nameKo, String nameEn,
                            String descriptionKo, String descriptionEn) {
    }

    /** A resource of one edition: its name and the row its text comes from. */
    public record Resource(String name, String section, Entry source) {
    }

    public static final class Document {
        public final List<Entry> entries = new ArrayList<>();
        public final Map<String, Entry> byKey = new LinkedHashMap<>();
        public final List<RecipeRow> recipeRows = new ArrayList<>();
        public final List<Problem> problems = new ArrayList<>();

        /** The resources of one edition, in table order. */
        public List<Resource> resources(String edition) {
            List<Resource> resources = new ArrayList<>();
            for (Entry entry : entries) {
                if (entry.playOf != null) {
                    continue;
                }
                Entry source = entry;
                if (edition.equals("play") && entry.playVariant != null) {
                    source = byKey.get(entry.playVariant);
                }
                resources.add(new Resource(entry.key, entry.section, source));
            }
            return resources;
        }

        /** The {@code strings.xml} of one edition and language ({@code en} or {@code ko}). */
        public String stringsXml(String edition, String language, boolean withBrandKey) {
            StringBuilder out = new StringBuilder();
            out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
            out.append("<!-- 손으로 고치지 않는다. 화면 글 표(화면-글.md)에서 만든 파일이다. 판: ").append(edition)
                    .append(" · 언어: ").append(language).append(" -->\n");
            out.append("<resources>\n");
            String section = null;
            for (Resource resource : resources(edition)) {
                if (!withBrandKey && resource.name().equals(BRAND_KEY)) {
                    continue;
                }
                if (!resource.section().equals(section)) {
                    section = resource.section();
                    out.append(INDENT).append("<!-- ").append(section).append(" -->\n");
                }
                Entry source = resource.source();
                if (source.plural != null) {
                    out.append(INDENT).append("<plurals name=\"").append(resource.name()).append("\">\n");
                    if (language.equals("en")) {
                        item(out, "one", source.plural.one());
                        item(out, "other", source.plural.other());
                    } else {
                        item(out, "other", source.text(language));
                    }
                    out.append(INDENT).append("</plurals>\n");
                } else {
                    out.append(INDENT).append("<string name=\"").append(resource.name()).append("\">")
                            .append(AndroidText.escape(source.text(language))).append("</string>\n");
                }
            }
            out.append("</resources>\n");
            return out.toString();
        }

        private static void item(StringBuilder out, String quantity, String text) {
            out.append(INDENT).append(INDENT).append("<item quantity=\"").append(quantity).append("\">")
                    .append(AndroidText.escape(text)).append("</item>\n");
        }

        /**
         * The recipe texts of section 4 as a small recipe list for one edition. A row marked {@code (Play판)}
         * replaces the row of the same country and recipe in the play edition.
         */
        public String sampleRecipesJson(String edition) {
            StringBuilder out = new StringBuilder("{\n  \"recipes\": [");
            boolean first = true;
            for (RecipeRow row : recipeRows) {
                if (row.playOnly()) {
                    continue;
                }
                RecipeRow shown = row;
                if (edition.equals("play")) {
                    for (RecipeRow other : recipeRows) {
                        if (other.playOnly() && other.country().equals(row.country()) && other.nameKo().equals(row.nameKo())) {
                            shown = other;
                        }
                    }
                }
                String code = COUNTRY_CODES.get(row.country());
                out.append(first ? "\n" : ",\n");
                first = false;
                out.append("    {\n      \"country\": ").append(code == null ? "null" : json(code)).append(",\n")
                        .append("      \"name\": { \"en\": ").append(json(shown.nameEn())).append(", \"ko\": ")
                        .append(json(shown.nameKo())).append(" },\n")
                        .append("      \"description\": { \"en\": ").append(json(shown.descriptionEn())).append(", \"ko\": ")
                        .append(json(shown.descriptionKo())).append(" }\n    }");
            }
            return out.append("\n  ]\n}\n").toString();
        }
    }

    static String json(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    /** Reads the whole document. A BOM is dropped and CRLF becomes LF first, so the result is the same everywhere. */
    public static Document parse(String content) {
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        text = text.replace("\r\n", "\n").replace('\r', '\n');
        List<String> lines = new ArrayList<>(List.of(text.split("\n", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }

        Document document = new Document();
        List<Problem> problems = document.problems;
        Map<String, int[]> sections = new LinkedHashMap<>();   // id -> {heading line, table line, rows}
        int recipeHeadingLine = 0;
        int recipeTableLine = 0;
        int major = 0;
        String current = null;
        boolean inFence = false;
        int index = 0;
        while (index < lines.size()) {
            String line = lines.get(index);
            int lineNo = index + 1;
            if (FENCE.matcher(line).lookingAt()) {
                inFence = !inFence;
                index++;
                continue;
            }
            if (inFence) {
                index++;
                continue;
            }
            Matcher h2 = H2.matcher(line);
            if (h2.matches()) {
                major = Integer.parseInt(h2.group(1));
                current = null;
                if (major == 4) {
                    recipeHeadingLine = lineNo;
                }
                index++;
                continue;
            }
            if (line.startsWith("# ") || line.startsWith("## ")) {
                major = 0;
                current = null;
                index++;
                continue;
            }
            if (major == 3 && line.startsWith("### ")) {
                Matcher h3 = H3.matcher(line);
                if (!h3.matches() || !h3.group(1).equals("3")) {
                    problems.add(new Problem(lineNo, "a level 3 heading inside section 3 must look like \"### 3-N. title\""));
                    current = null;
                } else {
                    current = "3-" + h3.group(2);
                    sections.put(current, new int[] {lineNo, 0, 0});
                }
                index++;
                continue;
            }
            if (!line.startsWith("|")) {
                index++;
                continue;
            }
            int start = index;
            while (index < lines.size() && lines.get(index).startsWith("|")) {
                index++;
            }
            List<String> block = lines.subList(start, index);
            if (major == 3) {
                if (current == null) {
                    problems.add(new Problem(start + 1, "a table inside section 3 must sit under a \"### 3-N.\" heading"));
                    continue;
                }
                int[] section = sections.get(current);
                if (section[1] != 0) {
                    problems.add(new Problem(start + 1, "section " + current + " has more than one table"));
                    continue;
                }
                section[1] = start + 1;
                for (Row row : readTable(block, start + 1, STRING_HEADER, problems)) {
                    Entry entry = makeEntry(row, current, problems);
                    if (entry != null) {
                        document.entries.add(entry);
                        section[2]++;
                    }
                }
            } else if (major == 4) {
                if (recipeTableLine != 0) {
                    problems.add(new Problem(start + 1, "section 4 has more than one table"));
                    continue;
                }
                recipeTableLine = start + 1;
                for (Row row : readTable(block, start + 1, RECIPE_HEADER, problems)) {
                    RecipeRow recipe = makeRecipeRow(row, problems);
                    if (recipe != null) {
                        document.recipeRows.add(recipe);
                    }
                }
            }
            // Tables anywhere else (the glossary, the change lists) are not screen texts.
        }

        if (sections.isEmpty()) {
            problems.add(new Problem(1, "no \"### 3-N.\" section with a text table was found"));
        }
        for (Map.Entry<String, int[]> section : sections.entrySet()) {
            if (section.getValue()[1] == 0) {
                problems.add(new Problem(section.getValue()[0], "section " + section.getKey() + " has no table"));
            } else if (section.getValue()[2] == 0) {
                problems.add(new Problem(section.getValue()[1], "section " + section.getKey() + " has a table without rows"));
            }
        }
        if (recipeTableLine == 0) {
            problems.add(new Problem(Math.max(recipeHeadingLine, 1), "section 4 has no recipe table"));
        }
        linkPlayKeys(document);
        checkRecipes(document);
        problems.sort((a, b) -> Integer.compare(a.line(), b.line()));
        return document;
    }

    private record Row(int line, List<String> cells) {
    }

    private static List<Row> readTable(List<String> block, int firstLine, List<String> header, List<Problem> problems) {
        List<Row> rows = new ArrayList<>();
        List<String> head = splitRow(block.get(0), firstLine, problems);
        if (head == null) {
            return rows;
        }
        if (!head.equals(header)) {
            problems.add(new Problem(firstLine, "table header must be exactly: | " + String.join(" | ", header) + " |"));
            return rows;
        }
        if (block.size() < 2) {
            problems.add(new Problem(firstLine, "table has no delimiter row"));
            return rows;
        }
        List<String> delimiter = splitRow(block.get(1), firstLine + 1, problems);
        if (delimiter == null) {
            return rows;
        }
        if (delimiter.size() != header.size() || !delimiter.stream().allMatch(cell -> DELIMITER_CELL.matcher(cell).matches())) {
            problems.add(new Problem(firstLine + 1, "the second row of a table must be the delimiter row (|---|…)"));
            return rows;
        }
        for (int i = 2; i < block.size(); i++) {
            int lineNo = firstLine + i;
            List<String> cells = splitRow(block.get(i), lineNo, problems);
            if (cells == null) {
                continue;
            }
            if (cells.size() != header.size()) {
                problems.add(new Problem(lineNo, "row has " + cells.size() + " cells, expected " + header.size()
                        + " (a \"|\" inside a cell is written \"\\|\")"));
                continue;
            }
            rows.add(new Row(lineNo, cells));
        }
        return rows;
    }

    private static String trimBlanks(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && (text.charAt(start) == ' ' || text.charAt(start) == '\t')) {
            start++;
        }
        while (end > start && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == '\t')) {
            end--;
        }
        return text.substring(start, end);
    }

    private static List<String> splitRow(String line, int lineNo, List<Problem> problems) {
        String stripped = line;
        while (stripped.endsWith(" ") || stripped.endsWith("\t")) {
            stripped = stripped.substring(0, stripped.length() - 1);
        }
        if (!stripped.startsWith("|") || !stripped.endsWith("|") || stripped.length() < 2) {
            problems.add(new Problem(lineNo, "table row must start and end with \"|\""));
            return null;
        }
        if (stripped.endsWith("\\|")) {
            problems.add(new Problem(lineNo, "table row must end with an unescaped \"|\""));
            return null;
        }
        if (BAD_BACKSLASH.matcher(stripped).find()) {
            problems.add(new Problem(lineNo, "a backslash is only defined as \"\\|\" (a pipe inside a cell)"));
            return null;
        }
        List<String> cells = new ArrayList<>();
        for (String part : UNESCAPED_PIPE.split(stripped.substring(1, stripped.length() - 1), -1)) {
            cells.add(trimBlanks(part).replace("\\|", "|"));
        }
        return cells;
    }

    private static String cellText(String raw, int lineNo, String column, List<Problem> problems) {
        if (raw.contains("`")) {
            problems.add(new Problem(lineNo, column + ": a backtick is not defined inside a text cell"));
        }
        String text = BR.matcher(raw).replaceAll("\n");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '\n' && Character.getType(c) == Character.CONTROL) {
                problems.add(new Problem(lineNo, column + String.format(": control character U+%04X", (int) c)));
                break;
            }
        }
        return text;
    }

    private static Entry makeEntry(Row row, String section, List<Problem> problems) {
        int lineNo = row.line();
        Matcher keyCell = KEY_CELL.matcher(row.cells().get(0));
        if (!keyCell.matches()) {
            problems.add(new Problem(lineNo, "the first cell must be the key between backticks, like `common_back`"));
            return null;
        }
        String key = keyCell.group(1);
        if (!KEY.matcher(key).matches()) {
            problems.add(new Problem(lineNo, "key \"" + key + "\" must match [a-z][a-z0-9_]*"));
            return null;
        }
        String ko = cellText(row.cells().get(1), lineNo, "한국어", problems);
        String en = cellText(row.cells().get(2), lineNo, "English", problems);
        if (ko.isEmpty()) {
            problems.add(new Problem(lineNo, "key \"" + key + "\" has no Korean text"));
        }
        if (en.isEmpty()) {
            problems.add(new Problem(lineNo, "key \"" + key + "\" has no English text"));
        }
        if (ko.isEmpty() || en.isEmpty()) {
            return null;
        }
        Plural plural = null;
        if (ko.contains(PLURAL_SEPARATOR)) {
            problems.add(new Problem(lineNo, "key \"" + key + "\": \" / \" is only defined in the English cell (one / other)"));
        }
        if (en.contains(PLURAL_SEPARATOR)) {
            String[] forms = en.split(Pattern.quote(PLURAL_SEPARATOR), -1);
            boolean clean = forms.length == 2;
            for (String form : forms) {
                clean = clean && !form.isEmpty() && form.equals(form.strip());
            }
            if (!clean) {
                problems.add(new Problem(lineNo, "key \"" + key
                        + "\": the English cell must be \"one form / other form\" with exactly one \" / \""));
                return null;
            }
            plural = new Plural(forms[0], forms[1]);
        }
        return new Entry(key, ko, en, row.cells().get(3), section, lineNo, plural);
    }

    private static void linkPlayKeys(Document document) {
        for (Entry entry : document.entries) {
            Entry first = document.byKey.putIfAbsent(entry.key, entry);
            if (first != null) {
                document.problems.add(new Problem(entry.line,
                        "key \"" + entry.key + "\" appears twice (first on line " + first.line + ")"));
            }
        }
        for (Entry entry : document.entries) {
            if (!entry.key.endsWith(PLAY_SUFFIX) || document.byKey.get(entry.key) != entry) {
                continue;
            }
            Entry base = document.byKey.get(entry.key.substring(0, entry.key.length() - PLAY_SUFFIX.length()));
            if (base == null) {
                continue;   // a play-only text: it keeps its own name in both editions
            }
            if (base.key.endsWith(PLAY_SUFFIX)) {
                document.problems.add(new Problem(entry.line,
                        "key \"" + entry.key + "\" would replace \"" + base.key + "\", which is itself a play text"));
                continue;
            }
            if ((base.plural == null) != (entry.plural == null)) {
                document.problems.add(new Problem(entry.line, "key \"" + entry.key + "\" and \"" + base.key
                        + "\" must be the same kind of resource (both plain, or both with two forms)"));
                continue;
            }
            entry.playOf = base.key;
            base.playVariant = entry.key;
        }
    }

    private static RecipeRow makeRecipeRow(Row row, List<Problem> problems) {
        int lineNo = row.line();
        String countryCell = row.cells().get(0);
        String nameKo = cellText(row.cells().get(1), lineNo, "레시피", problems);
        String nameEn = cellText(row.cells().get(2), lineNo, "Recipe", problems);
        String descriptionKo = cellText(row.cells().get(3), lineNo, "설명", problems);
        String descriptionEn = cellText(row.cells().get(4), lineNo, "Description", problems);
        if (countryCell.isEmpty() || nameKo.isEmpty() || nameEn.isEmpty() || descriptionKo.isEmpty() || descriptionEn.isEmpty()) {
            problems.add(new Problem(lineNo, "recipe row has an empty cell"));
            return null;
        }
        boolean playOnly = countryCell.endsWith(RECIPE_PLAY_MARK);
        String country = playOnly
                ? countryCell.substring(0, countryCell.length() - RECIPE_PLAY_MARK.length()).stripTrailing()
                : countryCell;
        if (country.isEmpty()) {
            problems.add(new Problem(lineNo, "recipe row has no country before " + RECIPE_PLAY_MARK));
            return null;
        }
        if (!country.equals(RECIPE_COMMON) && !COUNTRY_CODES.containsKey(country)) {
            problems.add(new Problem(lineNo, "country \"" + country + "\" is not known to the converter (add its code)"));
            return null;
        }
        return new RecipeRow(lineNo, country, playOnly, nameKo, nameEn, descriptionKo, descriptionEn);
    }

    private static void checkRecipes(Document document) {
        for (RecipeRow row : document.recipeRows) {
            int same = 0;
            int base = 0;
            for (RecipeRow other : document.recipeRows) {
                if (other.country().equals(row.country()) && other.nameKo().equals(row.nameKo())) {
                    if (other.playOnly() == row.playOnly()) {
                        same++;
                    }
                    if (!other.playOnly()) {
                        base++;
                    }
                }
            }
            if (same > 1) {
                document.problems.add(new Problem(row.line(), "recipe \"" + row.nameKo() + "\" appears twice for " + row.country()));
            }
            if (row.playOnly() && base == 0) {
                document.problems.add(new Problem(row.line(),
                        "a " + RECIPE_PLAY_MARK + " row needs a row for the same country and recipe without the mark"));
            }
        }
    }
}
