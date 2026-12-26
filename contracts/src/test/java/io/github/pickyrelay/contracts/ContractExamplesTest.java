package io.github.pickyrelay.contracts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import com.networknt.schema.regex.JoniRegularExpressionFactory;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

/**
 * Every contract folder holds {@code <name>.schema.json}, {@code examples/valid/*.json} (must pass) and
 * {@code examples/invalid/*.json} (must fail). {@code examples/invalid-reasons.json} says where and by which rule
 * each invalid example must fail, so that an example cannot fail by accident for another reason.
 * The real {@code brands/<id>/brand.json} files must pass too.
 */
@RunWith(Parameterized.class)
public class ContractExamplesTest {
    private static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";
    private static final List<String> CONTRACTS = List.of("event", "recipe", "recipe-tests", "list", "brand", "contribution", "settings");

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    // Patterns are read the ECMAScript way, as JSON Schema asks: "$" matches at the very end only.
    private static final SchemaValidatorsConfig CONFIG = SchemaValidatorsConfig.builder()
            .formatAssertionsEnabled(true)
            .regularExpressionFactory(JoniRegularExpressionFactory.getInstance())
            .build();

    private enum Expect { VALID_SCHEMA, PASS, FAIL }

    private final String contract;
    private final File file;
    private final Expect expect;

    public ContractExamplesTest(String label, String contract, File file, Expect expect) {
        this.contract = contract;
        this.file = file;
        this.expect = expect;
    }

    /** The repository root: the nearest folder above the working directory that holds settings.gradle.kts. */
    private static File repoRoot() {
        File dir = new File("").getAbsoluteFile();
        while (dir != null && !new File(dir, "settings.gradle.kts").isFile()) {
            dir = dir.getParentFile();
        }
        if (dir == null || !new File(dir, "contracts").isDirectory()) {
            throw new IllegalStateException("Run this test from inside the repository");
        }
        return dir;
    }

    private static File schemaFile(String contract) {
        return new File(repoRoot(), "contracts/" + contract + "/" + contract + ".schema.json");
    }

    private static File[] jsonFiles(File folder) {
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) {
            return new File[0];
        }
        Arrays.sort(files);
        return files;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> cases() {
        File root = repoRoot();
        List<Object[]> cases = new ArrayList<>();
        for (String contract : CONTRACTS) {
            cases.add(new Object[] {contract + ": the schema itself", contract, schemaFile(contract), Expect.VALID_SCHEMA});
            File examples = new File(root, "contracts/" + contract + "/examples");
            for (File file : jsonFiles(new File(examples, "valid"))) {
                cases.add(new Object[] {contract + ": valid/" + file.getName(), contract, file, Expect.PASS});
            }
            for (File file : jsonFiles(new File(examples, "invalid"))) {
                cases.add(new Object[] {contract + ": invalid/" + file.getName(), contract, file, Expect.FAIL});
            }
        }
        File[] brands = new File(root, "brands").listFiles(File::isDirectory);
        if (brands != null) {
            Arrays.sort(brands);
            for (File brand : brands) {
                File file = new File(brand, "brand.json");
                if (file.isFile()) {
                    cases.add(new Object[] {"brand: brands/" + brand.getName() + "/brand.json", "brand", file, Expect.PASS});
                }
            }
        }
        return cases;
    }

    /** Writes down why each invalid example was refused, so that a person can check it is for the intended reason. */
    private static synchronized void report(String text) throws IOException {
        File report = new File(repoRoot(), "contracts/build/reports/why-invalid.tsv");
        Files.createDirectories(report.getParentFile().toPath());
        Files.writeString(report.toPath(), text, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static JsonSchema schema(String contract) throws IOException {
        return FACTORY.getSchema(JSON.readTree(schemaFile(contract)), CONFIG);
    }

    @Test
    public void check() throws IOException {
        JsonNode document = JSON.readTree(file);
        switch (expect) {
            case VALID_SCHEMA -> {
                assertEquals("the schema must say which JSON Schema version it uses", DIALECT, document.path("$schema").asText());
                assertTrue("the schema needs an $id", document.path("$id").isTextual());
                Set<ValidationMessage> errors = FACTORY.getSchema(SchemaLocation.of(DIALECT), CONFIG).validate(document);
                assertTrue("not a valid JSON Schema: " + errors, errors.isEmpty());
                File examples = new File(file.getParentFile(), "examples");
                assertTrue("at least one valid example is needed", jsonFiles(new File(examples, "valid")).length > 0);
                assertTrue("at least one invalid example is needed", jsonFiles(new File(examples, "invalid")).length > 0);
            }
            case PASS -> {
                Set<ValidationMessage> errors = schema(contract).validate(document);
                assertTrue("should be valid but: " + errors, errors.isEmpty());
            }
            case FAIL -> {
                Set<ValidationMessage> errors = schema(contract).validate(document);
                assertFalse("should be refused by the schema, but it passed", errors.isEmpty());
                Set<String> actual = new TreeSet<>();
                for (ValidationMessage error : errors) {
                    String where = error.getInstanceLocation().toString();
                    String property = error.getProperty() == null ? "" : "(" + error.getProperty() + ")";
                    actual.add((where.isEmpty() ? "/" : where) + " " + error.getType() + property);
                }
                report(contract + "/" + file.getName() + "\t" + String.join("\t", actual) + "\n");
                JsonNode reasons = JSON.readTree(new File(file.getParentFile().getParentFile(), "invalid-reasons.json"));
                Set<String> expected = new TreeSet<>();
                reasons.path(file.getName()).forEach(reason -> expected.add(reason.asText()));
                assertFalse("examples/invalid-reasons.json must say why " + file.getName() + " is refused. Now: " + actual,
                        expected.isEmpty());
                assertEquals("refused, but not for the reasons written in examples/invalid-reasons.json", expected, actual);
            }
        }
    }
}
