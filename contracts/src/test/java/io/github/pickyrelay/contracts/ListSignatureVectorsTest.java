package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.Test;

/**
 * Checks {@code contracts/list/signature-vectors.json} the way {@code contracts/list.md} describes: which downloaded
 * files an app takes and which it refuses. The app's own tests read the same file.
 */
public class ListSignatureVectorsTest {
    private static final ObjectMapper JSON = new ObjectMapper();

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

    /** The bytes of the list when the file is taken, or null when it is refused. Written from list.md §3 alone. */
    static byte[] open(String file, List<String> publicKeys) {
        JsonNode wrapping;
        try {
            wrapping = JSON.readTree(file);
        } catch (Exception e) {
            return null;
        }
        if (wrapping == null || !wrapping.isObject() || !wrapping.path("schema").isInt() || wrapping.path("schema").asInt() != 1
                || !wrapping.path("list").isTextual() || !wrapping.path("signatures").isArray()) {
            return null;
        }
        byte[] list;
        try {
            list = Base64.getDecoder().decode(wrapping.path("list").asText());
        } catch (IllegalArgumentException e) {
            return null;
        }
        byte[] prefix = "pickyrelay-recipes/1\n".getBytes(StandardCharsets.US_ASCII);
        int looked = 0;
        for (JsonNode signature : wrapping.path("signatures")) {
            if (++looked > 8) {
                break;   // only the first eight are looked at
            }
            byte[] der;
            try {
                der = Base64.getDecoder().decode(signature.asText());
            } catch (IllegalArgumentException e) {
                continue;
            }
            for (String line : publicKeys) {
                try {
                    PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(line)));
                    if (!(key instanceof ECPublicKey ec) || ec.getParams().getCurve().getField().getFieldSize() != 256) {
                        continue;
                    }
                    Signature check = Signature.getInstance("SHA256withECDSA");
                    check.initVerify(key);
                    check.update(prefix);
                    check.update(list);
                    if (check.verify(der)) {
                        return list;
                    }
                } catch (GeneralSecurityException | IllegalArgumentException e) {
                    // not a key or not a signature: try the next
                }
            }
        }
        return null;
    }

    @Test
    public void everyVectorIsTakenOrRefusedAsWritten() throws Exception {
        JsonNode root = JSON.readTree(new File(repoRoot(), "contracts/list/signature-vectors.json"));
        assertEquals("pickyrelay-recipes/1\n", root.path("prefix").asText());
        int taken = 0;
        int refused = 0;
        for (JsonNode vector : root.path("vectors")) {
            String name = vector.path("name").asText();
            List<String> keys = new ArrayList<>();
            for (JsonNode key : vector.path("keys")) {
                String line = root.path("publicKeys").path(key.asText()).asText(null);
                assertNotNull(name + ": no such key: " + key.asText(), line);
                keys.add(line);
            }
            byte[] list = open(vector.path("file").asText(), keys);
            if (vector.path("accept").asBoolean()) {
                assertNotNull(name + ": must be taken", list);
                assertEquals(name, vector.path("list").asText(), new String(list, StandardCharsets.UTF_8));
                JsonNode inside = JSON.readTree(list);
                assertEquals(name + ": the list inside must be a list of schema 1", 1, inside.path("schema").asInt());
                taken++;
            } else {
                assertNull(name + ": must be refused", list);
                assertFalse(name + ": a refused file has no list to compare", vector.has("list"));
                refused++;
            }
        }
        assertTrue("files that are taken are needed", taken >= 4);
        assertTrue("files that are refused are needed", refused >= 9);
    }

    @Test
    public void theKeysAreP256() throws Exception {
        JsonNode keys = JSON.readTree(new File(repoRoot(), "contracts/list/signature-vectors.json")).path("publicKeys");
        assertTrue(keys.size() >= 2);
        for (JsonNode line : keys) {
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(line.asText())));
            assertEquals(256, ((ECPublicKey) key).getParams().getCurve().getField().getFieldSize());
        }
    }
}
