package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.ModuleDependency;
import org.gradle.api.artifacts.component.ComponentSelector;
import org.gradle.api.artifacts.component.ModuleComponentSelector;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.artifacts.result.DependencyResult;
import org.gradle.api.artifacts.result.UnresolvedDependencyResult;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class BuildLogicPluginTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void fileNamesInUtf8AreFine() {
        BuildLogicPlugin.checkFileNames("UTF-8");
    }

    @Test
    public void anUnknownOrMissingSettingIsLeftAlone() {
        BuildLogicPlugin.checkFileNames(null);
        BuildLogicPlugin.checkFileNames("no-such-charset");
    }

    @Test
    public void asciiFileNamesStopTheBuildWithAClearMessage() {
        for (String ascii : new String[] {"ANSI_X3.4-1968", "US-ASCII"}) {
            try {
                BuildLogicPlugin.checkFileNames(ascii);
                fail(ascii + " must stop the build");
            } catch (GradleException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("LC_ALL=C.UTF-8"));
            }
        }
    }

    /**
     * A project with the plugin applied, the way the app applies it, and a Maven folder of invented libraries:
     * com.example:sdk:1.0 brings Google Play services with it, com.example:plain:1.0 brings nothing.
     */
    private Project project() throws IOException {
        File repo = temp.newFolder("repo");
        pom(repo, "sdk", "<dependency><groupId>com.google.android.gms</groupId>"
                + "<artifactId>play-services-basement</artifactId><version>18.4.0</version></dependency>");
        pom(repo, "plain", "");
        Project project = ProjectBuilder.builder().withProjectDir(temp.newFolder("app")).build();
        project.getPluginManager().apply(BuildLogicPlugin.class);
        project.getRepositories().maven(maven -> maven.setUrl(repo.toURI()));
        return project;
    }

    private static void pom(File repo, String name, String dependencies) throws IOException {
        File dir = new File(repo, "com/example/" + name + "/1.0");
        Files.createDirectories(dir.toPath());
        Files.writeString(new File(dir, name + "-1.0.pom").toPath(),
                "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><modelVersion>4.0.0</modelVersion>"
                        + "<groupId>com.example</groupId><artifactId>" + name + "</artifactId><version>1.0</version>"
                        + "<dependencies>" + dependencies + "</dependencies></project>",
                StandardCharsets.UTF_8);
    }

    /**
     * Makes a configuration that asks for one library, and gives what it could not take, as
     * {@link #refused(Configuration)} does.
     */
    private static Map<String, List<String>> refused(Project project, String configurationName, String library) {
        Configuration configuration = project.getConfigurations().create(configurationName);
        project.getDependencies().add(configurationName, library);
        return refused(configuration);
    }

    /**
     * Works out the graph of a configuration and gives what it could not take: each library by group:name, with the
     * messages of its failure and of every cause.
     */
    private static Map<String, List<String>> refused(Configuration configuration) {
        Map<String, List<String>> refused = new TreeMap<>();
        for (DependencyResult dependency : configuration.getIncoming().getResolutionResult().getAllDependencies()) {
            if (dependency instanceof UnresolvedDependencyResult unresolved) {
                List<String> messages = new ArrayList<>();
                for (Throwable t = unresolved.getFailure(); t != null && messages.size() < 20; t = t.getCause()) {
                    messages.add(String.valueOf(t.getMessage()));
                }
                ComponentSelector requested = unresolved.getRequested();
                refused.put(requested instanceof ModuleComponentSelector module
                        ? module.getGroup() + ":" + module.getModule() : requested.getDisplayName(), messages);
            }
        }
        return refused;
    }

    @Test
    public void everyRuntimeClasspathRefusesABannedLibraryThatAnotherBringsIn() throws IOException {
        Project project = project();
        for (String name : List.of("directDefaultReleaseRuntimeClasspath", "playDefaultDebugUnitTestRuntimeClasspath")) {
            Map<String, List<String>> refused = refused(project, name, "com.example:sdk:1.0");
            assertEquals(name + ": " + refused, Set.of("com.google.android.gms:play-services-basement"), refused.keySet());
            String problem = BannedLibraries.problem(name, "com.google.android.gms", "play-services-basement");
            List<String> messages = refused.get("com.google.android.gms:play-services-basement");
            assertTrue(name + ": " + messages, messages.stream().anyMatch(message -> message.contains(problem)));
        }
    }

    @Test
    public void otherLibrariesAndOtherConfigurationsAreLeftAlone() throws IOException {
        Project project = project();
        assertEquals(Map.of(), refused(project, "directDefaultReleaseRuntimeClasspath", "com.example:plain:1.0"));

        // A compile classpath puts nothing into the app, so the rule is not on it: Gradle looks for the library in the
        // folder, and fails only because it is not there.
        Map<String, List<String>> compile = refused(project, "directDefaultReleaseCompileClasspath", "com.example:sdk:1.0");
        assertEquals(compile.toString(), Set.of("com.google.android.gms:play-services-basement"), compile.keySet());
        for (String message : compile.get("com.google.android.gms:play-services-basement")) {
            assertFalse(message, message.contains("no build of the app may hold"));
        }
    }

    @Test
    public void aBannedLibraryThatNeverComesInIsNotRefused() throws IOException {
        Project project = project();
        DependencyHandler dependencies = project.getDependencies();

        // Left out with exclude(...), as the build error suggests.
        Configuration excluded = project.getConfigurations().create("directDefaultReleaseRuntimeClasspath");
        ModuleDependency sdk = (ModuleDependency) dependencies.add(excluded.getName(), "com.example:sdk:1.0");
        sdk.exclude(Map.of("group", "com.google.android.gms", "module", "play-services-basement"));
        assertEquals(Map.of(), refused(excluded));

        // Named only in a constraint, the way a BOM names libraries: a constraint brings nothing in by itself.
        Configuration constrained = project.getConfigurations().create("playDefaultReleaseRuntimeClasspath");
        dependencies.add(constrained.getName(), "com.example:plain:1.0");
        dependencies.getConstraints().add(constrained.getName(), "com.google.android.gms:play-services-basement:18.4.0");
        assertEquals(Map.of(), refused(constrained));
    }
}
