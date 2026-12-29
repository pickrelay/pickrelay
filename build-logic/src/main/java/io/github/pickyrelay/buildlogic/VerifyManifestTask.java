package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.xml.sax.SAXException;

/**
 * Fails the build when the merged manifest of a variant breaks the permission rules of its edition.
 * An edition that reads texts must hold the permissions for it, and one that does not must not say in a service's
 * description that it handles them; no edition may use the accessibility service.
 *
 * <p>The task sits in the path of the manifest: it hands on an unchanged copy only when the rules hold,
 * so neither an APK nor a bundle can be packaged from a manifest that failed.
 */
@CacheableTask
public abstract class VerifyManifestTask extends DefaultTask {
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getMergedManifest();

    @Input
    public abstract SetProperty<String> getForbiddenPermissions();

    @Input
    public abstract SetProperty<String> getRequiredPermissions();

    @Input
    public abstract Property<String> getVariantName();

    /** Whether this edition reads texts. */
    @Input
    public abstract Property<Boolean> getReadsTexts();

    /** The same manifest, handed on once it has passed. */
    @OutputFile
    public abstract RegularFileProperty getVerifiedManifest();

    @OutputFile
    public abstract RegularFileProperty getReport();

    @TaskAction
    public void verify() throws IOException {
        File manifest = getMergedManifest().get().getAsFile();
        ManifestPermissions.Found found;
        try (InputStream in = Files.newInputStream(manifest.toPath())) {
            found = ManifestPermissions.read(in);
        } catch (SAXException e) {
            throw new GradleException("The merged manifest of " + getVariantName().get() + " cannot be read: " + e.getMessage(), e);
        }
        List<String> problems = ManifestPermissions.problems(
                found, getForbiddenPermissions().get(), getRequiredPermissions().get(), getReadsTexts().get());

        StringBuilder report = new StringBuilder();
        report.append("variant: ").append(getVariantName().get()).append('\n');
        report.append("permissions in the merged manifest (").append(found.permissions().size()).append("):\n");
        for (String permission : found.permissions()) {
            report.append("  ").append(permission).append('\n');
        }
        report.append(problems.isEmpty() ? "result: ok\n" : "result: FAILED\n");
        for (String problem : problems) {
            report.append("  ").append(problem).append('\n');
        }
        File reportFile = getReport().get().getAsFile();
        Files.createDirectories(reportFile.getParentFile().toPath());
        Files.writeString(reportFile.toPath(), report.toString(), StandardCharsets.UTF_8);

        File verified = getVerifiedManifest().get().getAsFile();
        if (!problems.isEmpty()) {
            Files.deleteIfExists(verified.toPath());
            throw new GradleException("The manifest of '" + getVariantName().get() + "' breaks the permission rules "
                    + "(docs/구상.md §7-1 — 문자를 읽는 권한은 셋뿐이고, 접근성 권한은 어느 판에도 쓰지 않는다):\n - "
                    + String.join("\n - ", problems));
        }
        Files.createDirectories(verified.getParentFile().toPath());
        Files.copy(manifest.toPath(), verified.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
}
