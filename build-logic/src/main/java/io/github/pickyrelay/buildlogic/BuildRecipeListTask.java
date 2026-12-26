package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Makes the recipe list of the app from {@code recipes/} ({@link RecipeListFile}) and writes it as
 * {@code recipes/list.json} into a folder of assets: the list every app has from the start. The same task, with
 * another folder, makes the file the maintainer signs.
 */
@CacheableTask
public abstract class BuildRecipeListTask extends DefaultTask {
    /**
     * The folder {@code recipes/} of the repository. Of it, list.json and every recipe.json go into the list; the
     * test texts next to them do not, though a change of them runs this again (the result is then the same file).
     */
    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getRecipesDir();

    @OutputDirectory
    public abstract DirectoryProperty getAssetsDir();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    public void build() throws IOException {
        File assets = getAssetsDir().get().getAsFile();
        getFileSystem().delete(spec -> spec.delete(assets));
        File target = new File(assets, "recipes/list.json");
        Files.createDirectories(target.getParentFile().toPath());
        Files.writeString(target.toPath(), RecipeListFile.build(getRecipesDir().get().getAsFile()), StandardCharsets.UTF_8);
    }
}
