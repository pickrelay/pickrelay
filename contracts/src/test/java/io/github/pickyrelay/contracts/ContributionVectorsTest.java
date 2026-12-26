package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import com.networknt.schema.regex.JoniRegularExpressionFactory;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.junit.Test;

/**
 * {@code contracts/contribution/vectors.json} is what the app and the relay are both tested with. Here it is checked
 * against the parts of {@code contracts/contribution.md} that need no implementation of the rules: what the vectors
 * call valid passes the schema, the removal marks are the SHA-256 of their secrets, and every issue begins and ends
 * the way the document says. Whether an implementation gives the same answers is the test of each implementation
 * (the app's {@code ContributionVectorsTest}, the relay's {@code contribution.test.mjs}).
 */
public class ContributionVectorsTest {
    private static final Set<String> PROBLEMS = Set.of("shape", "unknown-field", "type", "via", "country", "language",
            "app", "label", "from", "samples", "title", "text", "removal", "link", "mail");
    private static final String MARKER = "<!-- pickyrelay:contribution.v1 -->";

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

    private static JsonNode vectors() throws Exception {
        return new ObjectMapper().readTree(new File(repoRoot(), "contracts/contribution/vectors.json"));
    }

    private static JsonSchema schema() throws Exception {
        SchemaValidatorsConfig config = SchemaValidatorsConfig.builder()
                .formatAssertionsEnabled(true)
                .regularExpressionFactory(JoniRegularExpressionFactory.getInstance())
                .build();
        JsonNode schema = new ObjectMapper().readTree(new File(repoRoot(), "contracts/contribution/contribution.schema.json"));
        return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(schema, config);
    }

    @Test
    public void whatTheVectorsCallValidPassesTheSchema() throws Exception {
        JsonSchema schema = schema();
        JsonNode valid = vectors().path("valid");
        assertTrue("there must be test values", valid.size() >= 15);
        for (JsonNode vector : valid) {
            Set<ValidationMessage> errors = schema.validate(vector.path("contribution"));
            assertTrue(vector.path("name").asText() + ": " + errors, errors.isEmpty());
        }
    }

    @Test
    public void everyIssueBeginsWithTheMarkerAndEndsWithTheRemovalMark() throws Exception {
        for (JsonNode vector : vectors().path("valid")) {
            String name = vector.path("name").asText();
            String mark = vector.path("contribution").path("removal").asText();
            String ending = "- 지움 표식 · Removal mark: `" + mark + "`\n";
            String body = vector.path("body").asText();
            assertTrue(name, body.startsWith(MARKER + "\n"));
            assertTrue(name, body.endsWith(ending));
            assertTrue(name, body.contains("\n- 올린 길 · Posted: 이름 없이 · without a name\n"));
            assertTrue(name, vector.path("title").asText().startsWith("모양 기부 · Format: "));
            assertFalse(name + ": a title is one line", vector.path("title").asText().contains("\n"));
            if (vector.has("bodyNamed")) {
                String named = vector.path("bodyNamed").asText();
                assertTrue(name, named.contains("\n- 올린 길 · Posted: 내 GitHub 이름으로 · with a GitHub name\n"));
                assertEquals(name + ": only that one line differs",
                        body.replace("이름 없이 · without a name", "내 GitHub 이름으로 · with a GitHub name"), named);
            }
        }
    }

    @Test
    public void whatTheVectorsCallInvalidNamesARuleOfTheDocument() throws Exception {
        JsonNode invalid = vectors().path("invalid");
        assertTrue("there must be test values", invalid.size() >= 40);
        for (JsonNode vector : invalid) {
            assertTrue(vector.path("name").asText() + ": " + vector.path("problem").asText(),
                    PROBLEMS.contains(vector.path("problem").asText()));
        }
        // Every rule has at least one value that breaks it.
        for (String problem : PROBLEMS) {
            boolean seen = false;
            for (JsonNode vector : invalid) {
                seen |= vector.path("problem").asText().equals(problem);
            }
            assertTrue("no value breaks the rule \"" + problem + "\"", seen);
        }
    }

    @Test
    public void aRemovalMarkIsTheSha256OfItsSecret() throws Exception {
        JsonNode marks = vectors().path("marks");
        assertTrue("there must be test values", marks.size() >= 3);
        for (JsonNode mark : marks) {
            String secret = mark.path("secret").asText();
            assertTrue("a secret is 32 bytes in Base64 for URLs, without padding", secret.matches("[A-Za-z0-9_-]{43}"));
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            assertEquals(hex.toString(), mark.path("mark").asText());
        }
    }
}
