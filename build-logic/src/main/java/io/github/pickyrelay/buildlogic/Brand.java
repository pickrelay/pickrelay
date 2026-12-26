package io.github.pickyrelay.buildlogic;

import groovy.json.JsonSlurper;
import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;

/**
 * The part of {@code brands/<id>/brand.json} that the build needs: the name, the package names, the icon folder, and
 * where the recipe list comes from and whose signature it carries.
 * The full shape of the file is described in {@code contracts/brand/}.
 *
 * <p>The build reads nothing else in the brand folder. Resources that replace the app's own (texts, colours, images)
 * go in {@code app/src/<id>/res}, the source set of the brand's product flavour, so that no file of the main project
 * changes (docs/구상.md §14-1). What the build makes itself comes later and wins over that folder: the app name and
 * the icons (from this folder) and the screen texts (from docs/화면-글.md).
 */
public final class Brand implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final int SCHEMA = 1;
    public static final List<String> EDITIONS = List.of("direct", "play");
    public static final List<String> ICON_FILES =
            List.of("background.svg", "foreground.svg", "monochrome.svg", "status-bar.svg", "icon.svg");

    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9]*");
    private static final Set<String> RESERVED_IDS =
            Set.of("main", "test", "androidtest", "debug", "release", "lint", "direct", "play");
    private static final Pattern APPLICATION_ID =
            Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+");
    private static final Pattern LANGUAGE_TAG = Pattern.compile("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*");
    private static final Pattern ICON_FOLDER = Pattern.compile("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*");
    private static final Pattern HTTPS_URL = Pattern.compile("https://[^\\s]+");
    private static final List<String> GIVE_FIELDS = List.of("repository", "relayUrl", "githubClientId");
    private static final Pattern GITHUB_REPOSITORY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9._-]{1,100}");
    private static final Pattern RELAY_URL = Pattern.compile("https://[^\\s/?#]+(/[^\\s?#]*[^\\s/?#])?");
    private static final Pattern GITHUB_CLIENT_ID = Pattern.compile("[A-Za-z0-9.]{16,40}");

    private final String id;
    private final File folder;
    private final TreeMap<String, String> names;
    private final TreeMap<String, String> applicationIds;
    private final String iconFolder;
    private final String recipeListUrl;
    private final ArrayList<String> recipePublicKeys;

    private Brand(String id, File folder, TreeMap<String, String> names, TreeMap<String, String> applicationIds,
            String iconFolder, String recipeListUrl, ArrayList<String> recipePublicKeys) {
        this.id = id;
        this.folder = folder;
        this.names = names;
        this.applicationIds = applicationIds;
        this.iconFolder = iconFolder;
        this.recipeListUrl = recipeListUrl;
        this.recipePublicKeys = recipePublicKeys;
    }

    public String getId() {
        return id;
    }

    /** App name per language tag. The key {@code default} is always present. */
    public Map<String, String> getNames() {
        return Collections.unmodifiableMap(names);
    }

    /** True when the brand builds this edition, that is when brand.json names a package name for it. */
    public boolean hasEdition(String edition) {
        return applicationIds.containsKey(edition);
    }

    public String applicationId(String edition) {
        String value = applicationIds.get(edition);
        if (value == null) {
            throw new GradleException("brands/" + id + "/brand.json has no applicationId for the edition '" + edition + "'");
        }
        return value;
    }

    public File getJsonFile() {
        return new File(folder, "brand.json");
    }

    public File getIconDir() {
        return new File(folder, iconFolder);
    }

    /** Where the app downloads newer recipe lists; null when the brand names no address (contracts/list.md §5). */
    public String getRecipeListUrl() {
        return recipeListUrl;
    }

    /** The keys a downloaded recipe list may be signed with, one Base64 line each. Not secret. */
    public List<String> getRecipePublicKeys() {
        return Collections.unmodifiableList(recipePublicKeys);
    }

    /** Finds every folder under {@code brands/} that holds a {@code brand.json}. */
    public static SortedMap<String, Brand> discover(File brandsDir) {
        File[] folders = brandsDir.listFiles(File::isDirectory);
        if (folders == null) {
            throw new GradleException("The brands folder is missing: " + brandsDir.getName() + "/");
        }
        Arrays.sort(folders);
        TreeMap<String, Brand> brands = new TreeMap<>();
        for (File folder : folders) {
            File json = new File(folder, "brand.json");
            if (json.isFile()) {
                Brand brand = read(json);
                brands.put(brand.getId(), brand);
            }
        }
        if (brands.isEmpty()) {
            throw new GradleException("No brand found: brands/<id>/brand.json is needed (the official app is brands/default)");
        }
        return brands;
    }

    public static Brand read(File brandJson) {
        File folder = brandJson.getParentFile();
        String where = "brands/" + folder.getName() + "/brand.json";
        Object parsed;
        try {
            parsed = new JsonSlurper().parse(brandJson, "UTF-8");
        } catch (RuntimeException e) {
            throw new GradleException(where + " is not valid JSON: " + e.getMessage(), e);
        }
        if (!(parsed instanceof Map<?, ?> root)) {
            throw new GradleException(where + " must be a JSON object");
        }
        List<String> problems = new ArrayList<>();

        Object schema = root.get("schema");
        if (!(schema instanceof Number number) || number.intValue() != SCHEMA) {
            problems.add("\"schema\" must be " + SCHEMA + " (this build does not know other versions)");
        }

        String id = text(root.get("id"));
        if (id == null || !ID.matcher(id).matches() || RESERVED_IDS.contains(id)
                || id.startsWith("test") || id.startsWith("androidtest")) {
            problems.add("\"id\" must be lower-case letters and digits, start with a letter, and not be a reserved word");
        } else if (!id.equals(folder.getName())) {
            problems.add("\"id\" (" + id + ") must be the same as the folder name (" + folder.getName() + ")");
        }

        TreeMap<String, String> names = new TreeMap<>();
        if (root.get("name") instanceof Map<?, ?> nameMap) {
            for (Map.Entry<?, ?> entry : nameMap.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String value = text(entry.getValue());
                if (value == null || value.isBlank()) {
                    problems.add("\"name\"." + key + " must be a non-empty text");
                } else if (!key.equals("default") && !LANGUAGE_TAG.matcher(key).matches()) {
                    problems.add("\"name\"." + key + " is not a language tag such as ko or pt-BR");
                } else {
                    names.put(key, value);
                }
            }
        }
        if (!names.containsKey("default")) {
            problems.add("\"name\".default is required (the name used when a language has no name of its own)");
        }

        TreeMap<String, String> applicationIds = new TreeMap<>();
        Map<?, ?> idMap = root.get("applicationId") instanceof Map<?, ?> map ? map : Map.of();
        for (Object key : idMap.keySet()) {
            if (!EDITIONS.contains(String.valueOf(key))) {
                problems.add("\"applicationId\"." + key + " is not an edition (the editions are " + EDITIONS + ")");
            }
        }
        for (String edition : EDITIONS) {
            if (!idMap.containsKey(edition)) {
                continue;   // this brand does not build that edition
            }
            String value = text(idMap.get(edition));
            if (value == null || !APPLICATION_ID.matcher(value).matches()) {
                problems.add("\"applicationId\"." + edition + " must be a package name such as com.example.app");
            } else {
                applicationIds.put(edition, value);
            }
        }
        if (idMap.isEmpty()) {
            problems.add("\"applicationId\" must name the package name of at least one edition (direct, play)");
        }
        if (applicationIds.size() == EDITIONS.size()
                && applicationIds.get("direct").equals(applicationIds.get("play"))) {
            problems.add("\"applicationId\".direct and .play must differ, or one edition would install over the other");
        }

        String iconFolder = text(root.get("icon"));
        if (iconFolder == null || !ICON_FOLDER.matcher(iconFolder).matches()) {
            problems.add("\"icon\" must name a folder inside the brand folder, for example \"icon\"");
        } else {
            for (String file : ICON_FILES) {
                if (!new File(new File(folder, iconFolder), file).isFile()) {
                    problems.add("the icon file " + iconFolder + "/" + file + " is missing");
                }
            }
        }

        String recipeListUrl = null;
        ArrayList<String> recipePublicKeys = new ArrayList<>();
        if (root.get("recipes") instanceof Map<?, ?> recipes) {
            Object url = recipes.get("listUrl");
            if (url != null) {
                recipeListUrl = text(url);
                if (recipeListUrl == null || !HTTPS_URL.matcher(recipeListUrl).matches()) {
                    problems.add("\"recipes\".listUrl must be an address that starts with https://, or null");
                }
            }
            Object keys = recipes.get("publicKeys");
            if (keys instanceof List<?> lines) {
                for (Object line : lines) {
                    String key = text(line);
                    try {
                        SignedList.publicKey(key == null ? "" : key);
                        if (recipePublicKeys.contains(key)) {
                            problems.add("\"recipes\".publicKeys names one key twice");
                        }
                        recipePublicKeys.add(key);
                    } catch (GradleException e) {
                        problems.add("\"recipes\".publicKeys: " + e.getMessage());
                    }
                }
            } else if (keys != null) {
                problems.add("\"recipes\".publicKeys must be a list of public keys");
            }
        } else if (root.get("recipes") != null) {
            problems.add("\"recipes\" must be an object with listUrl and publicKeys");
        }

        // Where contributed formats go (contracts/contribution.md). The app reads these values itself when it runs;
        // the build only refuses a file the app could not use.
        if (root.get("give") instanceof Map<?, ?> give) {
            for (Object key : give.keySet()) {
                if (!GIVE_FIELDS.contains(String.valueOf(key))) {
                    problems.add("\"give\"." + key + " is not a field (the fields are " + GIVE_FIELDS + ")");
                }
            }
            Object repository = give.get("repository");
            Object relayUrl = give.get("relayUrl");
            Object clientId = give.get("githubClientId");
            if (repository != null && (text(repository) == null || !GITHUB_REPOSITORY.matcher(text(repository)).matches())) {
                problems.add("\"give\".repository must be a GitHub repository written as owner/name, or null");
            }
            if (relayUrl != null && (text(relayUrl) == null || !RELAY_URL.matcher(text(relayUrl)).matches())) {
                problems.add("\"give\".relayUrl must be an address that starts with https:// and does not end with a slash, or null");
            }
            if (clientId != null && (text(clientId) == null || !GITHUB_CLIENT_ID.matcher(text(clientId)).matches())) {
                problems.add("\"give\".githubClientId must be the client ID of a GitHub App, or null");
            }
            if ((repository == null) != (relayUrl == null)) {
                problems.add("\"give\".repository and .relayUrl go together: name both, or neither");
            }
            if (clientId != null && repository == null) {
                problems.add("\"give\".githubClientId needs .repository and .relayUrl");
            }
        } else if (root.get("give") != null) {
            problems.add("\"give\" must be an object with repository, relayUrl and githubClientId");
        }

        if (!problems.isEmpty()) {
            throw new GradleException(where + " has problems:\n - " + String.join("\n - ", problems));
        }
        return new Brand(id, folder, names, applicationIds, iconFolder, recipeListUrl, recipePublicKeys);
    }

    private static String text(Object value) {
        return value instanceof CharSequence chars ? chars.toString() : null;
    }
}
