package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Makes the string files of one edition from the screen-text tables ({@code docs/화면-글.md}): English as the
 * default language and Korean. Nobody copies a text by hand; a text is changed in the document and nowhere else.
 * It also writes the recipe texts of the document as a sample recipe list for the screens.
 */
@CacheableTask
public abstract class GenerateScreenTextsTask extends DefaultTask {
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getTextsFile();

    /** {@code direct} or {@code play}. */
    @Input
    public abstract Property<String> getEdition();

    @OutputDirectory
    public abstract DirectoryProperty getResDir();

    @OutputDirectory
    public abstract DirectoryProperty getAssetsDir();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    public void generate() throws IOException {
        File source = getTextsFile().get().getAsFile();
        String edition = getEdition().get();
        if (!Brand.EDITIONS.contains(edition)) {
            throw new GradleException("Unknown edition: " + edition);
        }
        ScreenTexts.Document document = ScreenTexts.parse(Files.readString(source.toPath(), StandardCharsets.UTF_8));
        if (!document.problems.isEmpty()) {
            StringBuilder message = new StringBuilder("화면 글 표를 읽을 수 없습니다 / The screen-text tables break a rule:\n");
            for (ScreenTexts.Problem problem : document.problems) {
                message.append("  ").append(source.getName()).append(':').append(problem.line()).append(": ")
                        .append(problem.message()).append('\n');
            }
            throw new GradleException(message.toString());
        }

        File res = getResDir().get().getAsFile();
        File assets = getAssetsDir().get().getAsFile();
        getFileSystem().delete(spec -> spec.delete(res, assets));
        write(new File(res, "values/strings.xml"), document.stringsXml(edition, "en", false));
        write(new File(res, "values-ko/strings.xml"), document.stringsXml(edition, "ko", false));
        write(new File(assets, "sample/recipes.json"), document.sampleRecipesJson(edition));
    }

    private static void write(File file, String text) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
    }
}
