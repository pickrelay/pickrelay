package io.github.pickrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.SortedMap;
import org.gradle.api.GradleException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class BrandTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static File repoRoot() {
        return new File(System.getProperty("pickrelay.repoRoot"));
    }

    @Test
    public void readsTheOfficialBrand() {
        SortedMap<String, Brand> brands = Brand.discover(new File(repoRoot(), "brands"));
        Brand official = brands.get("default");
        assertEquals("PickRelay", official.getNames().get("default"));
        assertEquals("픽릴레이", official.getNames().get("ko"));
        assertEquals("io.github.pickrelay", official.applicationId("direct"));
        assertEquals("io.github.pickrelay.play", official.applicationId("play"));
        assertTrue(official.getIconDir().isDirectory());
    }

    @Test
    public void noBrandKeepsResourcesWhereTheBuildDoesNotLook() {
        // From brands/<id>/ the build reads brand.json and the icon folder only. Resources that replace the app's go in
        // app/src/<id>/res, the source set of the brand's product flavour (docs/구상.md §14-1).
        for (Brand brand : Brand.discover(new File(repoRoot(), "brands")).values()) {
            File res = new File(brand.getJsonFile().getParentFile(), "res");
            boolean holdsTheIcons = brand.getIconDir().toPath().startsWith(res.toPath());
            assertTrue("brands/" + brand.getId() + "/res is never read: put those files in app/src/" + brand.getId() + "/res",
                    holdsTheIcons || !res.exists());
        }
    }

    private File brand(String folderName, String json) throws IOException {
        File folder = temp.newFolder("brands", folderName);
        File icons = new File(folder, "icon");
        Files.createDirectories(icons.toPath());
        for (String name : Brand.ICON_FILES) {
            Files.writeString(new File(icons, name).toPath(),
                    "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path d=\"M1 2H3V4Z\"/></svg>",
                    StandardCharsets.UTF_8);
        }
        File file = new File(folder, "brand.json");
        Files.writeString(file.toPath(), json, StandardCharsets.UTF_8);
        return file;
    }

    private static String json(String id, String direct, String play) {
        return "{\"schema\":1,\"id\":\"" + id + "\",\"name\":{\"default\":\"Shop Relay\",\"pt-BR\":\"Loja\"},"
                + "\"applicationId\":{\"direct\":\"" + direct + "\",\"play\":\"" + play + "\"},\"icon\":\"icon\"}";
    }

    @Test
    public void readsADedicatedAppBrand() throws IOException {
        Brand brand = Brand.read(brand("shoprelay", json("shoprelay", "com.example.shop", "com.example.shop.play")));
        assertEquals("shoprelay", brand.getId());
        assertEquals("Loja", brand.getNames().get("pt-BR"));
    }

    private void assertRefused(String folderName, String json, String expectedWord) throws IOException {
        File file = brand(folderName, json);
        try {
            Brand.read(file);
            fail("should have been refused");
        } catch (GradleException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains(expectedWord));
        }
    }

    @Test
    public void idMustMatchTheFolder() throws IOException {
        assertRefused("one", json("two", "com.example.a", "com.example.b"), "folder name");
    }

    @Test
    public void idMustNotBeAnEditionName() throws IOException {
        assertRefused("play", json("play", "com.example.a", "com.example.b"), "reserved word");
    }

    @Test
    public void bothEditionsNeedTheirOwnPackageName() throws IOException {
        assertRefused("same", json("same", "com.example.a", "com.example.a"), "must differ");
        assertRefused("bad", json("bad", "not a package", "com.example.b"), "applicationId");
    }

    @Test
    public void aBrandMayBuildOneEditionOnly() throws IOException {
        String onlyDirect = json("solo", "com.example.solo", "x").replace(",\"play\":\"x\"", "");
        Brand brand = Brand.read(brand("solo", onlyDirect));
        assertTrue(brand.hasEdition("direct"));
        assertTrue(!brand.hasEdition("play"));
        assertEquals("com.example.solo", brand.applicationId("direct"));
    }

    @Test
    public void aBrandNeedsAtLeastOneKnownEdition() throws IOException {
        String none = json("none", "a", "b").replace("{\"direct\":\"a\",\"play\":\"b\"}", "{}");
        assertRefused("none", none, "at least one edition");
        String other = json("other", "com.example.a", "com.example.b").replace("\"play\"", "\"fdroid\"");
        assertRefused("other", other, "is not an edition");
    }

    @Test
    public void idMustNotStartWithAWordTheBuildToolsKeep() throws IOException {
        assertRefused("testshop", json("testshop", "com.example.a", "com.example.b"), "reserved word");
    }

    @Test
    public void unknownSchemaIsRefused() throws IOException {
        assertRefused("next", json("next", "com.example.a", "com.example.b").replace("\"schema\":1", "\"schema\":2"),
                "schema");
    }

    @Test
    public void iconFolderCannotLeaveTheBrandFolder() throws IOException {
        assertRefused("out", json("out", "com.example.a", "com.example.b").replace("\"icon\":\"icon\"", "\"icon\":\"../x\""),
                "icon");
    }
}
