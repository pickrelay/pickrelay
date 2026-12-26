package io.github.pickyrelay.buildlogic;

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
        return new File(System.getProperty("pickyrelay.repoRoot"));
    }

    @Test
    public void readsTheOfficialBrand() {
        SortedMap<String, Brand> brands = Brand.discover(new File(repoRoot(), "brands"));
        Brand official = brands.get("default");
        assertEquals("PickyRelay", official.getNames().get("default"));
        assertEquals("피키릴레이", official.getNames().get("ko"));
        assertEquals("io.github.pickyrelay", official.applicationId("direct"));
        assertEquals("io.github.pickyrelay.play", official.applicationId("play"));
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
        File folder = new File(temp.getRoot(), "brands/" + folderName);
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

    /** The official app names no address and no key until the maintainer's key exists: it uses its own list only. */
    @Test
    public void theOfficialBrandSaysWhereItsRecipeListComesFrom() {
        Brand official = Brand.discover(new File(repoRoot(), "brands")).get("default");
        assertEquals("an address and a key come together, or neither",
                official.getRecipeListUrl() == null, official.getRecipePublicKeys().isEmpty());
    }

    @Test
    public void readsWhereTheRecipeListComesFrom() throws IOException {
        String key = new TestKeys().publicKey();
        String other = new TestKeys().publicKey();
        String base = json("lists", "com.example.a", "com.example.b");
        Brand none = Brand.read(brand("lists", base));
        assertEquals(null, none.getRecipeListUrl());
        assertTrue(none.getRecipePublicKeys().isEmpty());

        String with = base.substring(0, base.length() - 1)
                + ",\"recipes\":{\"listUrl\":\"https://example.com/v1/list.json\",\"publicKeys\":[\"" + key + "\",\"" + other + "\"]}}";
        Brand brand = Brand.read(brand("lists2", with.replace("\"id\":\"lists\"", "\"id\":\"lists2\"")));
        assertEquals("https://example.com/v1/list.json", brand.getRecipeListUrl());
        assertEquals(java.util.List.of(key, other), brand.getRecipePublicKeys());

        Brand empty = Brand.read(brand("lists3", base.substring(0, base.length() - 1).replace("\"id\":\"lists\"", "\"id\":\"lists3\"")
                + ",\"recipes\":{\"listUrl\":null,\"publicKeys\":[]}}"));
        assertEquals(null, empty.getRecipeListUrl());
        assertTrue(empty.getRecipePublicKeys().isEmpty());
    }

    @Test
    public void refusesARecipeListThatCouldNotBeChecked() throws IOException {
        String key = new TestKeys().publicKey();
        String base = json("bad", "com.example.a", "com.example.b");
        String open = base.substring(0, base.length() - 1) + ",\"recipes\":";
        assertRefused("bad", open + "{\"listUrl\":\"http://example.com/v1/list.json\",\"publicKeys\":[\"" + key + "\"]}}", "https://");
        assertRefused("bad", open + "{\"listUrl\":7,\"publicKeys\":[]}}", "https://");
        assertRefused("bad", open + "{\"listUrl\":null,\"publicKeys\":[\"my-key\"]}}", "not an ECDSA P-256 public key");
        assertRefused("bad", open + "{\"listUrl\":null,\"publicKeys\":[7]}}", "not an ECDSA P-256 public key");
        assertRefused("bad", open + "{\"listUrl\":null,\"publicKeys\":[\"" + new TestKeys("secp384r1").publicKey() + "\"]}}",
                "not an ECDSA P-256 public key");
        assertRefused("bad", open + "{\"listUrl\":null,\"publicKeys\":[\"" + key + "\",\"" + key + "\"]}}", "twice");
        assertRefused("bad", open + "{\"listUrl\":null,\"publicKeys\":\"" + key + "\"}}", "must be a list");
        assertRefused("bad", open + "\"https://example.com/v1/list.json\"}", "must be an object");
    }

    @Test
    public void readsWhereContributionsGo() throws IOException {
        String base = json("gives", "com.example.a", "com.example.b");
        String open = base.substring(0, base.length() - 1) + ",\"give\":";
        // A brand that takes contributions, with and without the way to post under a GitHub name.
        Brand.read(brand("gives", open + "{\"repository\":\"example-org/formats\",\"relayUrl\":\"https://give.example.com\","
                + "\"githubClientId\":\"Iv23liEXAMPLEclientid\"}}"));
        Brand.read(brand("gives", open + "{\"repository\":\"example-org/formats\",\"relayUrl\":\"https://give.example.com/relay\","
                + "\"githubClientId\":null}}"));
        // A brand that takes none.
        Brand.read(brand("gives", open + "{\"repository\":null,\"relayUrl\":null,\"githubClientId\":null}}"));
        Brand.read(brand("gives", open + "{}}"));
        Brand.read(brand("gives", open + "null}"));
    }

    @Test
    public void refusesAPlaceForContributionsTheAppCouldNotUse() throws IOException {
        String base = json("bad", "com.example.a", "com.example.b");
        String open = base.substring(0, base.length() - 1) + ",\"give\":";
        String repository = "\"repository\":\"example-org/formats\"";
        String relay = "\"relayUrl\":\"https://give.example.com\"";
        assertRefused("bad", open + "{" + repository + ",\"relayUrl\":\"http://give.example.com\"}}", "https://");
        assertRefused("bad", open + "{" + repository + ",\"relayUrl\":\"https://give.example.com/\"}}", "does not end with a slash");
        assertRefused("bad", open + "{" + repository + ",\"relayUrl\":\"https://give.example.com/x?y=1\"}}", "https://");
        assertRefused("bad", open + "{\"repository\":\"https://github.com/example-org/formats\"," + relay + "}}", "owner/name");
        assertRefused("bad", open + "{\"repository\":\"formats\"," + relay + "}}", "owner/name");
        assertRefused("bad", open + "{" + repository + "}}", "go together");
        assertRefused("bad", open + "{" + relay + "}}", "go together");
        assertRefused("bad", open + "{\"githubClientId\":\"Iv23liEXAMPLEclientid\"}}", "needs .repository");
        assertRefused("bad", open + "{" + repository + "," + relay + ",\"githubClientId\":\"an id\"}}", "client ID");
        assertRefused("bad", open + "{" + repository + "," + relay + ",\"sendTo\":\"https://example.com\"}}", "is not a field");
        assertRefused("bad", open + "\"https://give.example.com\"}", "must be an object");
    }

    @Test
    public void iconFolderCannotLeaveTheBrandFolder() throws IOException {
        assertRefused("out", json("out", "com.example.a", "com.example.b").replace("\"icon\":\"icon\"", "\"icon\":\"../x\""),
                "icon");
    }
}
