package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Makes the Android resources of one brand from {@code brands/<id>/}: the app name in every language the brand
 * names, the launcher icon (background, foreground, one-colour), the status bar icon and the square icon the
 * screens show. It also copies {@code brand.json} into the assets so that the app can read the rest at run time.
 */
@CacheableTask
public abstract class GenerateBrandResourcesTask extends DefaultTask {
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getBrandJson();

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getIconDir();

    @OutputDirectory
    public abstract DirectoryProperty getResDir();

    @OutputDirectory
    public abstract DirectoryProperty getAssetsDir();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    public void generate() throws IOException {
        File res = getResDir().get().getAsFile();
        File assets = getAssetsDir().get().getAsFile();
        getFileSystem().delete(spec -> spec.delete(res, assets));

        File brandJson = getBrandJson().get().getAsFile();
        Brand brand = Brand.read(brandJson);

        for (Map.Entry<String, String> name : brand.getNames().entrySet()) {
            write(new File(res, AndroidText.valuesFolder(name.getKey()) + "/brand.xml"),
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                            + "<!-- Generated from brand.json. Do not edit. -->\n"
                            + "<resources>\n"
                            + "    <string name=\"app_name\">" + AndroidText.escape(name.getValue()) + "</string>\n"
                            + "</resources>\n");
        }

        File icons = getIconDir().get().getAsFile();
        vector(icons, "background.svg", new File(res, "drawable/ic_launcher_background.xml"));
        vector(icons, "foreground.svg", new File(res, "drawable/ic_launcher_foreground.xml"));
        vector(icons, "monochrome.svg", new File(res, "drawable/ic_launcher_monochrome.xml"));
        vector(icons, "status-bar.svg", new File(res, "drawable/ic_stat_brand.xml"));
        vector(icons, "icon.svg", new File(res, "drawable/brand_icon.xml"));

        String adaptive = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<!-- Generated. Do not edit. -->\n"
                + "<adaptive-icon xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <background android:drawable=\"@drawable/ic_launcher_background\" />\n"
                + "    <foreground android:drawable=\"@drawable/ic_launcher_foreground\" />\n"
                + "    <monochrome android:drawable=\"@drawable/ic_launcher_monochrome\" />\n"
                + "</adaptive-icon>\n";
        write(new File(res, "mipmap-anydpi-v26/ic_launcher.xml"), adaptive);
        write(new File(res, "mipmap-anydpi-v26/ic_launcher_round.xml"), adaptive);

        File assetCopy = new File(assets, "brand.json");
        Files.createDirectories(assetCopy.getParentFile().toPath());
        Files.copy(brandJson.toPath(), assetCopy.toPath());
    }

    private static void vector(File iconDir, String svgName, File target) throws IOException {
        File svg = new File(iconDir, svgName);
        if (!svg.isFile()) {
            throw new GradleException("The brand icon " + svgName + " is missing");
        }
        write(target, SvgToVector.convert(Files.readString(svg.toPath(), StandardCharsets.UTF_8), svgName));
    }

    private static void write(File file, String content) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
    }
}
