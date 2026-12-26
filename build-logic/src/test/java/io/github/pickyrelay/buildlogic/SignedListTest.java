package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import groovy.json.JsonSlurper;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.gradle.api.GradleException;
import org.junit.Test;

/** Wrapping a list with the maintainer's signature: the build writes only a file that an app would take. */
public class SignedListTest {
    private final TestKeys ours = new TestKeys();
    private final TestKeys other = new TestKeys();
    private final byte[] list = "{\"schema\":1,\"version\":2,\"published\":\"2026-12-22\",\"recipes\":[]}\n".getBytes(StandardCharsets.UTF_8);

    private static void refused(String word, Runnable action) {
        try {
            action.run();
            fail("should have been refused");
        } catch (GradleException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains(word));
        }
    }

    @Test
    public void whatIsSignedStartsWithTheLineOfTheContract() {
        byte[] toSign = SignedList.toSign(list);
        String text = new String(toSign, StandardCharsets.UTF_8);
        assertTrue(text.startsWith("pickyrelay-recipes/1\n{\"schema\":1"));
        assertEquals(21 + list.length, toSign.length);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sealsAListSignedWithAKeyOfTheBrand() {
        byte[] signature = ours.sign(SignedList.toSign(list));
        String file = SignedList.seal(list, List.of(signature), List.of(other.publicKey(), ours.publicKey()));
        Map<String, Object> wrapping = (Map<String, Object>) new JsonSlurper().parseText(file);
        assertEquals(1, wrapping.get("schema"));
        assertEquals(Base64.getEncoder().encodeToString(list), wrapping.get("list"));
        assertEquals(List.of(Base64.getEncoder().encodeToString(signature)), wrapping.get("signatures"));
        assertTrue("one line, with a line break at its end", file.endsWith("]}\n") && file.indexOf('\n') == file.length() - 1);
    }

    /** While a key is being changed, the file carries the signature of the old key and of the new one. */
    @Test
    @SuppressWarnings("unchecked")
    public void carriesEverySignatureItIsGiven() {
        byte[] first = other.sign(SignedList.toSign(list));
        byte[] second = ours.sign(SignedList.toSign(list));
        String file = SignedList.seal(list, List.of(first, second), List.of(ours.publicKey()));
        Map<String, Object> wrapping = (Map<String, Object>) new JsonSlurper().parseText(file);
        assertEquals(2, ((List<Object>) wrapping.get("signatures")).size());
    }

    @Test
    public void refusesWhatAnAppWouldRefuse() {
        byte[] good = ours.sign(SignedList.toSign(list));
        refused("No signature is by a key", () -> SignedList.seal(list, List.of(other.sign(SignedList.toSign(list))), List.of(ours.publicKey())));
        refused("No signature is by a key", () -> SignedList.seal(list, List.of(ours.sign(list)), List.of(ours.publicKey())));
        byte[] changed = list.clone();
        changed[20] ^= 1;
        refused("No signature is by a key", () -> SignedList.seal(changed, List.of(good), List.of(ours.publicKey())));
        refused("No signature is by a key", () -> SignedList.seal(list, List.of("not a signature".getBytes(StandardCharsets.UTF_8)), List.of(ours.publicKey())));
        refused("names no public key", () -> SignedList.seal(list, List.of(good), List.of()));
        refused("1 to 8 signatures", () -> SignedList.seal(list, List.of(), List.of(ours.publicKey())));
        refused("1 to 8 signatures", () -> SignedList.seal(list, List.of(good, good, good, good, good, good, good, good, good), List.of(ours.publicKey())));
        refused("bigger than", () -> {
            byte[] huge = new byte[SignedList.MAX_BYTES];
            java.util.Arrays.fill(huge, (byte) ' ');
            SignedList.seal(huge, List.of(ours.sign(SignedList.toSign(huge))), List.of(ours.publicKey()));
        });
    }

    @Test
    public void onlyP256KeysAreKeys() throws Exception {
        assertTrue(SignedList.signs(SignedList.publicKey(ours.publicKey()), list, ours.sign(SignedList.toSign(list))));
        assertFalse(SignedList.signs(SignedList.publicKey(ours.publicKey()), list, other.sign(SignedList.toSign(list))));
        String rsa = Base64.getEncoder().encodeToString(KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic().getEncoded());
        refused("not an ECDSA P-256 public key", () -> SignedList.publicKey(rsa));
        refused("not an ECDSA P-256 public key", () -> SignedList.publicKey(new TestKeys("secp384r1").publicKey()));
        for (String junk : List.of("", "my-key", "AAAA", "%%%")) {
            refused("not an ECDSA P-256 public key", () -> SignedList.publicKey(junk));
        }
    }

    /** The keys of the contract's test values are keys to this build too, and its files pass or fail the same way. */
    @Test
    @SuppressWarnings("unchecked")
    public void agreesWithTheTestValuesOfTheContract() {
        File vectors = new File(System.getProperty("pickyrelay.repoRoot"), "contracts/list/signature-vectors.json");
        Map<String, Object> root = (Map<String, Object>) new JsonSlurper().parse(vectors, "UTF-8");
        assertEquals(SignedList.PREFIX, root.get("prefix"));
        Map<String, String> keys = (Map<String, String>) root.get("publicKeys");
        int checked = 0;
        for (Map<String, Object> vector : (List<Map<String, Object>>) root.get("vectors")) {
            Object parsed;
            try {
                parsed = new JsonSlurper().parseText((String) vector.get("file"));
            } catch (RuntimeException e) {
                continue;
            }
            if (!(parsed instanceof Map<?, ?> wrapping) || !Integer.valueOf(1).equals(wrapping.get("schema"))
                    || !(wrapping.get("list") instanceof String inside) || !(wrapping.get("signatures") instanceof List<?> signatures)) {
                continue;
            }
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(inside);
            } catch (IllegalArgumentException e) {
                continue;
            }
            boolean fits = false;
            int looked = 0;
            for (Object signature : signatures) {
                if (++looked > SignedList.MAX_SIGNATURES) {
                    break;
                }
                byte[] der;
                try {
                    der = Base64.getDecoder().decode(String.valueOf(signature));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                for (String name : (List<String>) vector.get("keys")) {
                    fits |= SignedList.signs(SignedList.publicKey(keys.get(name)), bytes, der);
                }
            }
            assertEquals(String.valueOf(vector.get("name")), vector.get("accept"), fits);
            checked++;
        }
        assertTrue("only " + checked + " files were checked", checked >= 12);
    }
}
