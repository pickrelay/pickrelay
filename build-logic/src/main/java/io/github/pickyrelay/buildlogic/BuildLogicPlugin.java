package io.github.pickyrelay.buildlogic;

import java.nio.charset.Charset;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ModuleVersionSelector;

/**
 * Puts the task types of this build on the classpath of the project that applies it.
 * The wiring lives in the build script of the app. This checks that the build can read its own files, and makes every
 * runtime classpath of the project refuse the libraries that no build may hold ({@link BannedLibraries}).
 */
public final class BuildLogicPlugin implements Plugin<Project> {
    /** The one file the build reads whose name is not plain ASCII (the screen texts). */
    static final String KOREAN_FILE_NAME = "화면-글.md";

    @Override
    public void apply(Project project) {
        checkFileNames(System.getProperty("sun.jnu.encoding"));
        refuseBannedLibraries(project);
    }

    /**
     * Java turns file names into bytes with the system's language setting (sun.jnu.encoding), which -Dfile.encoding
     * does not change. Under a bare "C" or "POSIX" setting it is ASCII, and docs/화면-글.md cannot even be named, so
     * the build would stop later with a message that is hard to read. Say what to do instead.
     *
     * @param jnuEncoding the value of sun.jnu.encoding; null or unknown counts as fine
     */
    static void checkFileNames(String jnuEncoding) {
        if (jnuEncoding == null) {
            return;
        }
        Charset charset;
        try {
            charset = Charset.forName(jnuEncoding);
        } catch (IllegalArgumentException e) {
            return;
        }
        if (!charset.newEncoder().canEncode(KOREAN_FILE_NAME)) {
            throw new GradleException("This build reads docs/" + KOREAN_FILE_NAME + ", but Java writes file names as "
                    + jnuEncoding + " here, which cannot hold that name. Run the build with a UTF-8 language setting, "
                    + "for example: LC_ALL=C.UTF-8 ./gradlew … (stop the Gradle daemon first: ./gradlew --stop).");
        }
    }

    /**
     * Makes every runtime classpath of the project (each variant's, release included, and each test's) fail to resolve
     * when it would hold a library that no build may hold, whether the build script asks for it or another library
     * brings it in. Gradle runs the rule for each dependency of each library in the graph while it works the graph
     * out; a library that is only excluded, or only named in a constraint (a BOM), never comes in and is not refused.
     *
     * <p>The rule looks at the dependency's target: what it asks for, unless a rule that ran before this one points it
     * elsewhere. It holds only the configuration's name, nothing of the project, so it works with the configuration
     * cache.
     */
    static void refuseBannedLibraries(Project project) {
        project.getConfigurations().configureEach(configuration -> {
            String configurationName = configuration.getName();
            if (!BannedLibraries.guards(configurationName)) {
                return;
            }
            configuration.getResolutionStrategy().eachDependency(details -> {
                ModuleVersionSelector target = details.getTarget();
                String problem = BannedLibraries.problem(configurationName, target.getGroup(), target.getName());
                if (problem != null) {
                    throw new GradleException(problem);
                }
            });
        });
    }
}
