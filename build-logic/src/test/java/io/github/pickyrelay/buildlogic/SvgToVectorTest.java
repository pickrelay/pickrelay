package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.gradle.api.GradleException;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

public class SvgToVectorTest {
    private static final String ANDROID = ManifestPermissions.ANDROID_NS;

    private static Document parse(String xml) throws Exception {
        return SafeXml.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static File defaultIcon(String name) {
        return new File(System.getProperty("pickyrelay.repoRoot"), "brands/default/icon/" + name);
    }

    private static String svg(String inside) {
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\">" + inside + "</svg>";
    }

    @Test
    public void convertsEveryIconOfTheDefaultBrand() throws Exception {
        for (String name : Brand.ICON_FILES) {
            String source = Files.readString(defaultIcon(name).toPath(), StandardCharsets.UTF_8);
            String vector = SvgToVector.convert(source, name);
            Document svgDocument = parse(source);
            Document vectorDocument = parse(vector);
            assertEquals("vector", vectorDocument.getDocumentElement().getTagName());
            assertEquals(name + ": every path must be carried over",
                    svgDocument.getElementsByTagName("path").getLength(),
                    vectorDocument.getElementsByTagName("path").getLength());
        }
    }

    @Test
    public void keepsColourAlphaAndPathData() throws Exception {
        String vector = SvgToVector.convert(svg("<path d=\"M1 2H3V4Z\" fill=\"#FFF\" fill-opacity=\"0.5\"/>"), "test.svg");
        Element root = parse(vector).getDocumentElement();
        assertEquals("24dp", root.getAttributeNS(ANDROID, "width"));
        assertEquals("24", root.getAttributeNS(ANDROID, "viewportHeight"));
        Element path = (Element) root.getElementsByTagName("path").item(0);
        assertEquals("#ffffff", path.getAttributeNS(ANDROID, "fillColor"));
        assertEquals("0.5", path.getAttributeNS(ANDROID, "fillAlpha"));
        assertEquals("M1 2H3V4Z", path.getAttributeNS(ANDROID, "pathData"));
    }

    @Test
    public void viewBoxThatDoesNotStartAtZeroIsShifted() throws Exception {
        String source = Files.readString(defaultIcon("icon.svg").toPath(), StandardCharsets.UTF_8);
        Element root = parse(SvgToVector.convert(source, "icon.svg")).getDocumentElement();
        assertEquals("72", root.getAttributeNS(ANDROID, "viewportWidth"));
        Element group = (Element) root.getElementsByTagName("group").item(0);
        assertEquals("-18", group.getAttributeNS(ANDROID, "translateX"));
        assertEquals("-18", group.getAttributeNS(ANDROID, "translateY"));
    }

    @Test
    public void outputNamesOnlyTheFileNotItsFolder() {
        String vector = SvgToVector.convert(svg("<path d=\"M1 2H3V4Z\"/>"), "status-bar.svg");
        assertTrue(vector.contains("Generated from status-bar.svg"));
        assertTrue(vector.contains("android:fillColor=\"#000000\""));
    }

    @Test
    public void refusesWhatItCannotDraw() {
        String[] unsupported = {
            svg("<rect width=\"4\" height=\"4\"/>"),
            svg("<path d=\"M1 2H3\" stroke=\"#000\"/>"),
            svg("<g><path d=\"M1 2H3V4Z\"/></g>"),
            svg("<path d=\"M1 2H3V4Z\" fill=\"red\"/>"),
            svg("<path d=\"M1 2H3V4Z\" transform=\"scale(2)\"/>"),
            svg("<path d=\"not a path\"/>"),
            svg(""),
            "<svg xmlns=\"http://www.w3.org/2000/svg\"><path d=\"M1 2H3V4Z\"/></svg>",
        };
        for (String source : unsupported) {
            try {
                SvgToVector.convert(source, "bad.svg");
                fail("should have been refused: " + source);
            } catch (GradleException expected) {
                assertTrue(expected.getMessage().startsWith("bad.svg"));
            }
        }
    }
}
