package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

public class ScreenTextsTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z][a-z0-9_]*)\\}");

    private static File repoRoot() {
        return new File(System.getProperty("pickyrelay.repoRoot"));
    }

    private static ScreenTexts.Document real() throws IOException {
        return ScreenTexts.parse(Files.readString(new File(repoRoot(), "docs/화면-글.md").toPath(), StandardCharsets.UTF_8));
    }

    private static String doc(String... rows) {
        StringBuilder out = new StringBuilder("# t\n\n## 3. 화면마다 쓰는 글\n\n### 3-1. 어디서나 (1 · 2)\n\n"
                + "| 이름표 | 한국어 | English | 참고 |\n|---|---|---|---|\n");
        for (String row : rows) {
            out.append(row).append('\n');
        }
        return out.append("\n## 4. 레시피에서 오는 글\n\n| 나라 | 레시피 | Recipe | 설명 | Description |\n|---|---|---|---|---|\n"
                + "| 한국 | 은행 | Bank | 문자와 알림 | Texts and notifications |\n"
                + "| 한국(Play판) | 은행 | Bank | 알림 | Notifications |\n"
                + "| 공통 | 메신저 | Messenger | 대화방 | Chats |\n").toString();
    }

    private static Set<String> placeholders(String text) {
        Set<String> names = new HashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    @Test
    public void theRealDocumentBreaksNoRule() throws IOException {
        ScreenTexts.Document document = real();
        assertEquals(List.of(), document.problems);
        assertTrue("there should be several hundred texts", document.entries.size() > 500);
        assertEquals(document.resources("direct").size(), document.resources("play").size());
        assertNotNull(document.byKey.get("common_back"));
        assertTrue(document.recipeRows.size() >= 15);
    }

    @Test
    public void koreanAndEnglishNameTheSameValues() throws IOException {
        for (ScreenTexts.Entry entry : real().entries) {
            assertEquals(entry.key + " (line " + entry.line + "): the two languages must use the same {names}",
                    placeholders(entry.ko), placeholders(entry.en));
            if (entry.plural != null) {
                assertTrue(entry.key + ": the form for many must name every value the form for one names",
                        placeholders(entry.plural.other()).containsAll(placeholders(entry.plural.one())));
            }
            long stars = entry.ko.split("\\*\\*", -1).length - 1;
            assertEquals(entry.key + ": ** must come in pairs", 0, stars % 2);
            assertEquals(entry.key + ": ** must come in pairs", 0, (entry.en.split("\\*\\*", -1).length - 1) % 2);
        }
    }

    @Test
    public void theAppNameInTheDocumentIsTheNameOfTheOfficialBrand() throws IOException {
        ScreenTexts.Entry name = real().byKey.get(ScreenTexts.BRAND_KEY);
        Brand official = Brand.discover(new File(repoRoot(), "brands")).get("default");
        assertEquals(official.getNames().get("default"), name.en);
        assertEquals(official.getNames().get("ko"), name.ko);
    }

    @Test
    public void theAppNameIsLeftToTheBrand() throws IOException {
        ScreenTexts.Document document = real();
        assertFalse(document.stringsXml("direct", "en", false).contains("name=\"app_name\""));
        assertTrue(document.stringsXml("direct", "en", true).contains("name=\"app_name\""));
    }

    @Test
    public void aPlayTextReplacesItsBaseInThePlayEditionOnly() {
        ScreenTexts.Document document = ScreenTexts.parse(doc(
                "| `main_sub` | 문자와 알림 | Texts and notifications | |",
                "| `main_sub_play` | 알림 | Notifications | Play판 |",
                "| `pick_texting_play` | 플레이판에만 | Play only | |"));
        assertEquals(List.of(), document.problems);
        String direct = document.stringsXml("direct", "en", false);
        String play = document.stringsXml("play", "en", false);
        assertTrue(direct.contains("<string name=\"main_sub\">Texts and notifications</string>"));
        assertTrue(play.contains("<string name=\"main_sub\">Notifications</string>"));
        assertFalse(direct.contains("main_sub_play"));
        assertFalse(play.contains("main_sub_play"));
        assertTrue(direct.contains("<string name=\"pick_texting_play\">Play only</string>"));
        assertTrue(play.contains("<string name=\"pick_texting_play\">Play only</string>"));
        assertTrue(document.stringsXml("play", "ko", false).contains("<string name=\"main_sub\">알림</string>"));
    }

    @Test
    public void twoEnglishFormsBecomeAPlural() {
        ScreenTexts.Document document = ScreenTexts.parse(doc("| `one_count` | {n}건 | {n} item / {n} items | |"));
        assertEquals(List.of(), document.problems);
        String en = document.stringsXml("direct", "en", false);
        assertTrue(en, en.contains("<plurals name=\"one_count\">\n        <item quantity=\"one\">{n} item</item>\n"
                + "        <item quantity=\"other\">{n} items</item>\n    </plurals>"));
        String ko = document.stringsXml("direct", "ko", false);
        assertTrue(ko, ko.contains("<plurals name=\"one_count\">\n        <item quantity=\"other\">{n}건</item>\n    </plurals>"));
    }

    @Test
    public void cellsKeepBoldAndLineBreaksAndPipes() {
        ScreenTexts.Document document = ScreenTexts.parse(doc(
                "| `a_b` | 첫 줄<br>둘째 **굵게** | It's <b> & a \\| b <br/> next | |"));
        assertEquals(List.of(), document.problems);
        assertEquals("첫 줄\n둘째 **굵게**", document.byKey.get("a_b").ko);
        assertEquals("It's <b> & a | b\nnext", document.byKey.get("a_b").en);
        assertTrue(document.stringsXml("direct", "en", false)
                .contains("<string name=\"a_b\">It\\'s &lt;b&gt; &amp; a | b\\nnext</string>"));
    }

    @Test
    public void mistakesInTheTableAreReportedWithTheirLine() {
        ScreenTexts.Document document = ScreenTexts.parse(doc(
                "| `dup` | 가 | A | |",
                "| `dup` | 나 | B | |",
                "| `Bad-Key` | 다 | C | |",
                "| `no_english` | 라 |  | |",
                "| `cells` | 마 | E |",
                "| `x_play` | 바 | one / many | |",
                "| `x` | 사 | plain | |"));
        String all = document.problems.toString();
        assertTrue(all, all.contains("appears twice"));
        assertTrue(all, all.contains("must match [a-z][a-z0-9_]*"));
        assertTrue(all, all.contains("has no English text"));
        assertTrue(all, all.contains("cells, expected 4"));
        assertTrue(all, all.contains("same kind of resource"));
        assertEquals(10, document.problems.get(0).line());
    }

    @Test
    public void aTableOutsideSectionThreeIsNotAScreenText() {
        String text = "## 2. 낱말\n\n| 한국어 | English | 뜻 |\n|---|---|---|\n| 문자 | text | x |\n\n" + doc("| `a` | 가 | A | |")
                + "\n## 5. 고친 글\n\n| 이름표 | 한국어 | English | 참고 |\n|---|---|---|---|\n| `old` | 옛 | Old | |\n";
        ScreenTexts.Document document = ScreenTexts.parse(text);
        assertEquals(List.of(), document.problems);
        assertEquals(1, document.entries.size());
        assertNull(document.byKey.get("old"));
    }

    @Test
    public void theSampleRecipeListFollowsTheEdition() {
        ScreenTexts.Document document = ScreenTexts.parse(doc("| `a` | 가 | A | |"));
        String direct = document.sampleRecipesJson("direct");
        String play = document.sampleRecipesJson("play");
        assertTrue(direct, direct.contains("\"country\": \"KR\""));
        assertTrue(direct, direct.contains("\"en\": \"Texts and notifications\""));
        assertTrue(play, play.contains("\"en\": \"Notifications\""));
        assertFalse(play, play.contains("Texts and notifications"));
        assertTrue(direct, direct.contains("\"country\": null"));
        assertEquals(2, direct.split("\"country\"", -1).length - 1);
    }
}
