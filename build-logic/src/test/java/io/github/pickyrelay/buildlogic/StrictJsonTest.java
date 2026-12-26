package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.Test;

public class StrictJsonTest {
    @Test
    public void takesJson() {
        for (String good : List.of("{}", "[]", " { } ", "null", "true", "false", "0", "-0", "7", "-12.50", "1e9", "1E-9", "2.5e+3",
                "\"\"", "\"금액 — 1,000원\"", "\"a\\n\\t\\\"\\\\\\/\\b\\f\\r\\u00e9\"", "[1, 2, [3], {\"a\": null}]",
                "{\"a\":1,\"a\":2}", "\n{\r\n\t\"schema\": 1,\n  \"name\": {\"en\": \"A\", \"ko\": \"가\"}\n}\n")) {
            assertNull(good, StrictJson.problem(good));
        }
    }

    /** Everything here is read, wholly or half, by the reader the build otherwise uses. */
    @Test
    public void refusesWhatIsNotJson() {
        for (String bad : List.of("", " ", "{\"schema\":1,", "{\"schema\":1,}", "{\"a\":1} x", "{\"a\":1}{\"b\":2}", "{'a':1}", "{a:1}",
                "[1,]", "[1 2]", "{\"a\" 1}", "{\"a\":01}", "{\"a\":1.}", "{\"a\":.5}", "{\"a\":+1}", "{\"a\":-}", "{\"a\":1e}",
                "{\"a\":NaN}", "{\"a\":tru}", "{\"a\":1 /* c */}", "// c\n{}", "{\"a\":\"x\ny\"}", "{\"a\":\"\t\"}", "{\"a\":\"\\q\"}",
                "{\"a\":\"\\u12\"}", "{\"a\":\"\\u12g4\"}", "{\"a\":\"x}", "{\"a\":[}", "[", "]", "{\"a\":1]", "\uFEFF{}", "nullx", "1 2")) {
            assertNotNull(bad, StrictJson.problem(bad));
        }
    }

    @Test
    public void saysWhereItStopped() {
        assertEquals("a name in double quotes was expected (line 3, column 1)", StrictJson.problem("{\n  \"schema\": 1,\n}"));
        assertEquals("the text ends too early (line 1, column 13)", StrictJson.problem("{\"schema\":1,"));
        assertEquals("something follows the end of the JSON (line 2, column 1)", StrictJson.problem("{}\n{}"));
    }

    @Test
    public void aFileMadeToBeVeryDeepIsRefusedNotFollowed() {
        assertNull(StrictJson.problem("[".repeat(60) + "]".repeat(60)));
        String problem = StrictJson.problem("[".repeat(100_000) + "]".repeat(100_000));
        assertTrue(problem, problem.startsWith("nested deeper than"));
    }

    /** The JSON files of this repository are JSON to this check too. */
    @Test
    public void takesTheFilesOfTheRepository() throws IOException {
        File root = new File(System.getProperty("pickyrelay.repoRoot"));
        int checked = 0;
        for (String folder : List.of("recipes", "brands")) {
            try (Stream<Path> files = Files.walk(new File(root, folder).toPath())) {
                for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".json"))::iterator) {
                    assertNull(file.toString(), StrictJson.problem(Files.readString(file, StandardCharsets.UTF_8)));
                    checked++;
                }
            }
        }
        assertTrue("only " + checked + " files", checked >= 8);
    }
}
