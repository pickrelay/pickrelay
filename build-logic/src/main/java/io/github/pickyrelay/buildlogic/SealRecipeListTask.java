package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

/**
 * The last step of publishing a recipe list (tools/sign-recipe-list.sh): wraps the list and the signatures the
 * maintainer just made into the file apps download, after checking with the public keys of {@code brand.json} that an
 * app would take it. The private key is never read here: the signatures come in as files.
 */
@DisableCachingByDefault(because = "It runs once for each list that is published, by hand")
public abstract class SealRecipeListTask extends DefaultTask {
    /** The list that was signed: recipes/list.json as {@link BuildRecipeListTask} made it. */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getListFile();

    /** The signatures (DER), one file each, as {@code openssl dgst -sha256 -sign} writes them. */
    @InputFiles
    @PathSensitive(PathSensitivity.NONE)
    public abstract ConfigurableFileCollection getSignatureFiles();

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getBrandJson();

    @OutputFile
    public abstract RegularFileProperty getSignedFile();

    @TaskAction
    public void seal() throws IOException {
        byte[] list = Files.readAllBytes(getListFile().get().getAsFile().toPath());
        List<byte[]> signatures = new ArrayList<>();
        // In the order of their names, so that the same signatures always give the same file.
        for (File file : new TreeSet<>(getSignatureFiles().getFiles())) {
            signatures.add(Files.readAllBytes(file.toPath()));
        }
        if (signatures.isEmpty()) {
            throw new GradleException("There is no signature to wrap. This task is the last step of tools/sign-recipe-list.sh: "
                    + "run that with the key file (recipes/README.md).");
        }
        Brand brand = Brand.read(getBrandJson().get().getAsFile());
        String signed = SignedList.seal(list, signatures, brand.getRecipePublicKeys());
        File target = getSignedFile().get().getAsFile();
        Files.createDirectories(target.getParentFile().toPath());
        Files.writeString(target.toPath(), signed, StandardCharsets.UTF_8);
    }
}
