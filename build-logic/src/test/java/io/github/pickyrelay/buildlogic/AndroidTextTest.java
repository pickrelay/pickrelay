package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AndroidTextTest {
    @Test
    public void plainTextIsUntouched() {
        assertEquals("피키릴레이", AndroidText.escape("피키릴레이"));
        assertEquals("입금 73,000원 → 내 서버", AndroidText.escape("입금 73,000원 → 내 서버"));
        assertEquals("100% {n}", AndroidText.escape("100% {n}"));
    }

    @Test
    public void quotesAndBackslashesAreEscaped() {
        assertEquals("today\\'s \\\"alerts\\\"", AndroidText.escape("today's \"alerts\""));
        assertEquals("a\\\\b", AndroidText.escape("a\\b"));
        assertEquals("one\\ntwo", AndroidText.escape("one\ntwo"));
    }

    @Test
    public void xmlCharactersAreEscaped() {
        assertEquals("a &amp; b &lt;c&gt;", AndroidText.escape("a & b <c>"));
    }

    @Test
    public void leadingReferenceCharactersAreEscaped() {
        assertEquals("\\@home", AndroidText.escape("@home"));
        assertEquals("\\?", AndroidText.escape("?"));
        assertEquals("a@b?", AndroidText.escape("a@b?"));
    }

    @Test
    public void spacesAtTheEdgesAreKept() {
        assertEquals("\\u0020padded\\u0020", AndroidText.escape(" padded "));
        assertEquals("two \\u0020spaces", AndroidText.escape("two  spaces"));
        assertEquals("no\\u00A0break", AndroidText.escape("no\u00A0break"));
    }

    @Test
    public void languageTagsBecomeValuesFolders() {
        assertEquals("values", AndroidText.valuesFolder("default"));
        assertEquals("values-ko", AndroidText.valuesFolder("ko"));
        assertEquals("values-pt-rBR", AndroidText.valuesFolder("pt-BR"));
        assertEquals("values-b+zh+Hans", AndroidText.valuesFolder("zh-Hans"));
    }
}
