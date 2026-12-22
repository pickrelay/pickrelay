package io.github.pickrelay.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Signatures of downloaded rule files: ECDSA P-256 with SHA-256 over "pickrelay-rules/1\n" followed by the file.
 * There is no signing key yet, so the keys here are made afresh for each test.
 */
class RuleSignatureTest {
    private val ours = newKeyPair()
    private val other = newKeyPair()
    private val key = keyLine(ours)
    private val otherKey = keyLine(other)
    private val body = """{"schema":1,"version":2,"note":"규칙 파일 예시"}""".toByteArray()
    private val sig = signed(ours, PREFIX, body)
    private val otherSig = signed(other, PREFIX, body)

    /** A file signed with any key in the list passes, wherever that key is in the list. */
    @Test
    fun acceptsASignedFile() {
        assertTrue(RuleSignature.verify(body, sig, listOf(key)))
        assertTrue("a line break after the signature does not matter", RuleSignature.verify(body, sig + "\n", listOf(otherKey, key)))
        assertTrue(RuleSignature.verify(body, otherSig, listOf(key, otherKey)))
    }

    @Test
    fun rejectsEverythingElse() {
        fun no(why: String, file: ByteArray = body, s: String = sig, keys: List<String> = listOf(key)) = assertFalse(why, RuleSignature.verify(file, s, keys))
        no("another key", keys = listOf(otherKey))
        no("signed with another key", s = otherSig)
        for (i in body.indices) no("byte $i changed", file = body.clone().also { it[i] = (it[i].toInt() xor 1).toByte() })
        no("cut short", file = body.copyOf(body.size - 1))
        no("a byte added", file = body + 10)
        no("empty file", file = ByteArray(0))
        val raw = Base64.getDecoder().decode(sig)
        for (i in raw.indices) no("signature byte $i changed", s = Base64.getEncoder().encodeToString(raw.clone().also { it[i] = (it[i].toInt() xor 1).toByte() }))
        for (s in listOf("", " ", "!!!", "AAAA", "A".repeat(10_000), Base64.getEncoder().encodeToString(ByteArray(8)), Base64.getEncoder().encodeToString(ByteArray(72)))) {
            no("not a signature: ${s.take(20)}", s = s)
        }
        no("no keys", keys = emptyList())
        val rsa = Base64.getEncoder().encodeToString(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public.encoded)
        for (k in listOf("", "abc", "%%%", Base64.getEncoder().encodeToString(ByteArray(91)), rsa)) no("not an EC key: ${k.take(20)}", keys = listOf(k))
        // A bad key in the list does not stop the check with the right one
        assertTrue(RuleSignature.verify(body, sig, listOf("%%%", key)))
    }

    /** The same key signing the file without the prefix, or with another one, does not make a rule file signature. */
    @Test
    fun signatureOfOtherThingsIsNotARuleFile() {
        assertFalse("no prefix", RuleSignature.verify(body, signed(ours, body), listOf(key)))
        assertFalse("another version", RuleSignature.verify(body, signed(ours, "pickrelay-rules/2\n".toByteArray(), body), listOf(key)))
        assertFalse("prefix without its line break", RuleSignature.verify(body, signed(ours, "pickrelay-rules/1".toByteArray(), body), listOf(key)))
        assertTrue(RuleSignature.verify(body, signed(ours, "pickrelay-rules/1\n".toByteArray(), body), listOf(key)))
    }

    /**
     * No key is built into the app yet, so with the default keys no downloaded file passes, not even a correctly
     * signed one, and the app keeps the rules it was built with. Adding a key changes this test.
     */
    @Test
    fun noKeyBuiltInYet() {
        assertEquals(emptyList<String>(), RuleSignature.PUBLIC_KEYS)
        assertFalse(RuleSignature.verify(body, sig))
        assertFalse(RuleSignature.verify(body, otherSig))
        val rules = RuleResources.text("rules.json")
        val rulesSig = signed(ours, PREFIX, rules.toByteArray())
        assertNotNull("the bundled file, signed, passes every check with the signing key given", RuleCheck.open(rules, rulesSig, listOf(key)))
        assertNull("but not with the keys built into the app", RuleCheck.open(rules, rulesSig))
    }

    /**
     * Every key built into the app is a P-256 key, the curve RuleSignature verifies with. Skipped while no key is
     * built in (noKeyBuiltInYet), so that it does not pass without checking anything.
     */
    @Test
    fun builtInKeysAreP256() {
        assumeTrue("no key is built into the app yet", RuleSignature.PUBLIC_KEYS.isNotEmpty())
        for (k in RuleSignature.PUBLIC_KEYS) {
            val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(k))) as ECPublicKey
            assertEquals(256, pub.params.curve.field.fieldSize)
        }
    }

    private companion object {
        val PREFIX = "pickrelay-rules/1\n".toByteArray()

        fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

        /** A public key the way RuleSignature takes it: X.509 SubjectPublicKeyInfo in Base64, on one line. */
        fun keyLine(pair: KeyPair): String = Base64.getEncoder().encodeToString(pair.public.encoded)

        /** A Base64 ECDSA (SHA-256) signature of [parts] one after another, made with [pair]'s private key. */
        fun signed(pair: KeyPair, vararg parts: ByteArray): String {
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(pair.private)
            for (part in parts) signer.update(part)
            return Base64.getEncoder().encodeToString(signer.sign())
        }
    }
}
