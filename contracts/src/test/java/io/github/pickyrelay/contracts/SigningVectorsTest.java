package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;

/** Recomputes the signatures of {@code contracts/signing/vectors.json} the way {@code contracts/signing.md} describes. */
public class SigningVectorsTest {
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

    static String sign(String keyAsTyped, String timestamp, byte[] body) throws Exception {
        // Only space, tab, CR and LF are taken out, wherever they are. Nothing else is touched.
        byte[] key = keyAsTyped.replaceAll("[ \\t\\r\\n]", "").getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        mac.update(timestamp.getBytes(StandardCharsets.US_ASCII));
        mac.update((byte) '.');
        byte[] digest = mac.doFinal(body);
        StringBuilder hex = new StringBuilder("v1=");
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    @Test
    public void everyVectorMatchesTheDescribedCalculation() throws Exception {
        JsonNode vectors = new ObjectMapper().readTree(new File(repoRoot(), "contracts/signing/vectors.json")).path("vectors");
        assertTrue("there must be test values", vectors.size() >= 6);
        for (JsonNode vector : vectors) {
            String expected = vector.path("signature").asText();
            String actual = sign(vector.path("key").asText(), vector.path("timestamp").asText(),
                    vector.path("body").asText().getBytes(StandardCharsets.UTF_8));
            assertEquals(vector.path("name").asText(), expected, actual);
            assertTrue(expected.matches("v1=[0-9a-f]{64}"));
            assertTrue("the timestamp is seconds written as digits", vector.path("timestamp").asText().matches("[0-9]{10}"));
        }
    }

    /** signing.md is the document in English; every other language stands beside it (signing.ko.md). */
    @Test
    public void theValueInTheDocumentIsOneOfTheVectors() throws Exception {
        File[] documents = new File(repoRoot(), "contracts").listFiles((folder, name) -> name.matches("signing(\\.[A-Za-z-]+)?\\.md"));
        assertTrue("signing.md and signing.ko.md", documents != null && documents.length >= 2);
        JsonNode vectors = new ObjectMapper().readTree(new File(repoRoot(), "contracts/signing/vectors.json")).path("vectors");
        for (File document : documents) {
            theValueIsOneOfTheVectors(document.getName(), Files.readString(document.toPath(), StandardCharsets.UTF_8), vectors);
        }
    }

    private static void theValueIsOneOfTheVectors(String name, String document, JsonNode vectors) {
        java.util.Set<String> known = new java.util.HashSet<>();
        int complete = 0;
        for (JsonNode vector : vectors) {
            String signature = vector.path("signature").asText();
            known.add(signature);
            if (document.contains(signature)) {
                // A signature shown in the document must come with the key and the time it was made with.
                assertTrue(vector.path("name").asText() + ": the key is not in " + name,
                        document.contains(vector.path("key").asText().replaceAll("[ \\t\\r\\n]", "")));
                assertTrue(vector.path("name").asText() + ": the time is not in " + name,
                        document.contains(vector.path("timestamp").asText()));
                if (document.contains(vector.path("body").asText())) {
                    complete++;
                }
            }
        }
        assertTrue(name + " must show a vector with its body and its signature", complete >= 1);
        java.util.regex.Matcher shown = java.util.regex.Pattern.compile("v1=[0-9a-f]{64}").matcher(document);
        while (shown.find()) {
            assertTrue(name + " shows a signature that is not in vectors.json: " + shown.group(), known.contains(shown.group()));
        }
    }

    @Test
    public void aBodyChangedByOneByteGivesAnotherSignature() throws Exception {
        String a = sign("K7QF2M4X9RTD7Q2F", "1797639247", "{\"test\":true}".getBytes(StandardCharsets.UTF_8));
        String b = sign("K7QF2M4X9RTD7Q2F", "1797639247", "{\"test\": true}".getBytes(StandardCharsets.UTF_8));
        String c = sign("K7QF2M4X9RTD7Q2F", "1797639248", "{\"test\":true}".getBytes(StandardCharsets.UTF_8));
        assertTrue(!a.equals(b) && !a.equals(c));
    }
}
