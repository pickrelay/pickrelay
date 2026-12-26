package io.github.pickyrelay.buildlogic;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.gradle.api.GradleException;

/**
 * The file an app downloads (contracts/list.md §3): the recipe list wrapped together with the maintainer's signatures.
 * The signatures are made outside the build, with a key that is never on this computer's disk; this only checks them
 * with the public keys the app carries and writes the file. No private key ever passes through here.
 */
public final class SignedList {
    /** In front of the signed bytes, so that something else signed with the same key cannot pass for a recipe list. */
    public static final String PREFIX = "pickyrelay-recipes/1\n";
    public static final int SCHEMA = 1;
    public static final int MAX_SIGNATURES = 8;
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    /** The prime of the curve P-256 (secp256r1), to tell its keys from those of other curves of the same size. */
    private static final String P256_PRIME = "ffffffff00000001000000000000000000000000ffffffffffffffffffffffff";

    private SignedList() {
    }

    /** The bytes the maintainer signs for {@code list}: the line in front, then the list. */
    public static byte[] toSign(byte[] list) {
        byte[] prefix = PREFIX.getBytes(StandardCharsets.US_ASCII);
        byte[] all = new byte[prefix.length + list.length];
        System.arraycopy(prefix, 0, all, 0, prefix.length);
        System.arraycopy(list, 0, all, prefix.length, list.length);
        return all;
    }

    /**
     * The file to offer for download.
     *
     * @param list the bytes of the list file
     * @param signatures ECDSA signatures (DER) over {@link #toSign}; the one an app is to take must be by a key of
     *     {@code publicKeys}
     * @param publicKeys the keys the app is built with, one Base64 line each
     */
    public static String seal(byte[] list, List<byte[]> signatures, List<String> publicKeys) {
        if (signatures.isEmpty() || signatures.size() > MAX_SIGNATURES) {
            throw new GradleException("A signed list carries 1 to " + MAX_SIGNATURES + " signatures, not " + signatures.size());
        }
        List<PublicKey> keys = new ArrayList<>();
        for (String line : publicKeys) {
            keys.add(publicKey(line));
        }
        if (keys.isEmpty()) {
            throw new GradleException("brand.json names no public key (recipes.publicKeys): no app would take a signed list");
        }
        boolean fits = false;
        for (byte[] signature : signatures) {
            for (PublicKey key : keys) {
                fits |= signs(key, list, signature);
            }
        }
        if (!fits) {
            throw new GradleException("No signature is by a key of brand.json (recipes.publicKeys): an app would refuse this "
                    + "list. Was it signed with another key file, or was the list changed after signing?");
        }
        StringBuilder out = new StringBuilder();
        out.append("{\"schema\":").append(SCHEMA).append(",\"list\":\"").append(Base64.getEncoder().encodeToString(list)).append("\",\"signatures\":[");
        for (int i = 0; i < signatures.size(); i++) {
            out.append(i == 0 ? "\"" : ",\"").append(Base64.getEncoder().encodeToString(signatures.get(i))).append("\"");
        }
        out.append("]}\n");
        if (out.length() > MAX_BYTES) {
            throw new GradleException("The signed list is bigger than " + MAX_BYTES + " bytes: apps would not take it");
        }
        return out.toString();
    }

    /** Whether {@code signature} is {@code key}'s signature of {@code list}. A signature that is none is just not one. */
    public static boolean signs(PublicKey key, byte[] list, byte[] signature) {
        try {
            Signature check = Signature.getInstance("SHA256withECDSA");
            check.initVerify(key);
            check.update(toSign(list));
            return check.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    /** The key of a line of {@code recipes.publicKeys}. Anything but an ECDSA P-256 public key stops the build. */
    public static PublicKey publicKey(String line) {
        try {
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(line)));
            if (key instanceof ECPublicKey ec && isP256(ec.getParams())) {
                return key;
            }
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Not a key of this kind at all: said below.
        }
        throw new GradleException("A line of recipes.publicKeys is not an ECDSA P-256 public key (the Base64 of its X.509 "
                + "SubjectPublicKeyInfo on one line, as `openssl pkey -pubout -outform DER | base64` prints it): " + shortened(line));
    }

    private static boolean isP256(ECParameterSpec params) {
        return params.getCurve().getField() instanceof ECFieldFp field && field.getP().toString(16).equals(P256_PRIME);
    }

    private static String shortened(String line) {
        return line.length() <= 24 ? line : line.substring(0, 24) + "…";
    }
}
