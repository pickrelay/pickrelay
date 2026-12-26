package io.github.pickyrelay.buildlogic;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Puts the licence texts that the "about" screen shows into the app's assets, with the notices of the third-party
 * work the app carries (see NOTICE). They are copied from the files of the repository, so the app always shows the
 * very text the code, the font and the libraries come with.
 *
 * <p>With them goes the list of what the app is made of ({@code licenses/list.json}, {@link LicenseList}): it is
 * gathered from the libraries this very build holds, and each of its lines names one of the texts.
 */
@CacheableTask
public abstract class CopyLicenseTextsTask extends DefaultTask {
    /**
     * What the Mozilla Public License asks to tell about the Public Suffix List, which OkHttp puts into the app as
     * PublicSuffixDatabase.list: the licence, and where the source is (third_party/publicsuffix/README.md). Its lines
     * are cut like those of a licence file, so that the screen joins them the same way.
     */
    static final String PUBLIC_SUFFIX_NOTICE = """
            Public Suffix List

            OkHttp, the library this app sends with, puts the Public Suffix List into
            the app as PublicSuffixDatabase.list. The list is subject to the terms of
            the Mozilla Public License, v. 2.0. A copy of the licence is at
            https://mozilla.org/MPL/2.0/.

            The source of the list is at https://publicsuffix.org/list/.
            """;

    /** The licence of the app's own code and of the Apache-licensed libraries. */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getApacheLicense();

    /** The licence of the bundled font. */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getFontLicense();

    /** The licence of re2j, which the bank rules run on. Its jar carries no licence file. */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getRe2jLicense();

    /** The libraries this build of the app holds, as group:name ({@link LicenseList#modulesOf}). */
    @Input
    public abstract ListProperty<String> getModules();

    @OutputDirectory
    public abstract DirectoryProperty getAssetsDir();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    public void copy() throws IOException {
        File assets = getAssetsDir().get().getAsFile();
        getFileSystem().delete(spec -> spec.delete(assets));
        write(assets, getApacheLicense().get().getAsFile(), getFontLicense().get().getAsFile(),
                getRe2jLicense().get().getAsFile(), getModules().get());
    }

    /**
     * Writes every text and the list into {@code licenses/} inside {@code assets}, a folder that is empty or not
     * there yet.
     *
     * @param modules the libraries the build holds, as group:name
     */
    static void write(File assets, File apacheLicense, File fontLicense, File re2jLicense, Collection<String> modules)
            throws IOException {
        // First, so that a library without a line stops the build before anything is written.
        String list = LicenseList.json(modules);
        File dir = new File(assets, "licenses");
        Files.createDirectories(dir.toPath());
        Files.copy(apacheLicense.toPath(), new File(dir, "apache-2.0.txt").toPath());
        Files.copy(fontLicense.toPath(), new File(dir, "ofl-1.1.txt").toPath());
        Files.copy(re2jLicense.toPath(), new File(dir, "re2j.txt").toPath());
        Files.writeString(new File(dir, "publicsuffix.txt").toPath(), PUBLIC_SUFFIX_NOTICE, StandardCharsets.UTF_8);
        for (LicenseList.Entry entry : LicenseList.entries(modules)) {
            if (!new File(assets, entry.text()).isFile()) {
                throw new IOException("the licence list names " + entry.text() + ", but no such text was written");
            }
        }
        Files.writeString(new File(dir, "list.json").toPath(), list, StandardCharsets.UTF_8);
    }
}
