package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CopyLicenseTextsTaskTest {
    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static File repoRoot() {
        return new File(System.getProperty("pickyrelay.repoRoot"));
    }

    private File file(String name, String text) throws IOException {
        File file = temp.newFile(name);
        Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
        return file;
    }

    private static String read(File file) throws IOException {
        return Files.readString(file.toPath(), StandardCharsets.UTF_8);
    }

    @Test
    public void theAppCarriesEveryTextAsItIs() throws IOException {
        File assets = new File(temp.getRoot(), "assets");
        CopyLicenseTextsTask.write(assets, file("LICENSE", "apache\n"), file("OFL.txt", "ofl\n"), file("RE2J", "re2j\n"),
                List.of("com.squareup.okhttp3:okhttp", "com.google.re2j:re2j"));
        File dir = new File(assets, "licenses");
        String[] names = dir.list();
        Arrays.sort(names);
        assertArrayEquals(new String[] {"apache-2.0.txt", "list.json", "ofl-1.1.txt", "publicsuffix.txt", "re2j.txt"}, names);
        // The list goes with the texts, and every line of it names one of them.
        assertEquals(LicenseList.json(List.of("com.squareup.okhttp3:okhttp", "com.google.re2j:re2j")), read(new File(dir, "list.json")));
        assertEquals("apache\n", read(new File(dir, "apache-2.0.txt")));
        assertEquals("ofl\n", read(new File(dir, "ofl-1.1.txt")));
        assertEquals("re2j\n", read(new File(dir, "re2j.txt")));
        assertEquals(CopyLicenseTextsTask.PUBLIC_SUFFIX_NOTICE, read(new File(dir, "publicsuffix.txt")));
    }

    @Test
    public void thePublicSuffixNoticeNamesTheLicenceAndTheSource() {
        String notice = CopyLicenseTextsTask.PUBLIC_SUFFIX_NOTICE;
        assertTrue(notice, notice.contains("PublicSuffixDatabase.list"));
        assertTrue(notice, notice.contains("Mozilla Public License, v. 2.0"));
        assertTrue(notice, notice.contains("https://mozilla.org/MPL/2.0/"));
        assertTrue(notice, notice.contains("https://publicsuffix.org/list/"));
    }

    @Test
    public void theRe2jLicenceIsKeptWhole() throws IOException {
        // Its second clause is why the app carries it: a binary must reproduce the notice and the conditions.
        String licence = read(new File(repoRoot(), "third_party/re2j/LICENSE")).replace("\r\n", "\n");
        assertTrue(licence.startsWith("This is a work derived from Russ Cox's RE2 in Go, whose license\n"));
        assertTrue(licence.contains("Copyright (c) 2009 The Go Authors. All rights reserved."));
        assertTrue(licence.contains("* Redistributions in binary form must reproduce the above copyright"));
        assertTrue(licence.endsWith("OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.\n"));
    }

    @Test
    public void noticeNamesEveryBundledWork() throws IOException {
        String notice = read(new File(repoRoot(), "NOTICE"));
        File[] works = new File(repoRoot(), "third_party").listFiles(File::isDirectory);
        assertTrue("third_party/ holds the bundled works", works != null && works.length > 0);
        for (File work : works) {
            String folder = "third_party/" + work.getName() + "/";
            assertTrue("NOTICE names " + folder, notice.contains(folder));
            assertTrue(folder + "README.md says what it is and where it comes from", new File(work, "README.md").isFile());
        }
    }
}
