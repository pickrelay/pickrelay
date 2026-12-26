package io.github.pickyrelay.buildlogic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class ManifestPermissionsTest {
    private static final Set<String> SMS = Set.of(
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.RECEIVE_MMS");

    private static ManifestPermissions.Found read(String body) throws Exception {
        String xml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"x.y\">\n"
                + body
                + "</manifest>\n";
        return ManifestPermissions.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String permission(String name) {
        return "<uses-permission android:name=\"" + name + "\" />\n";
    }

    @Test
    public void playManifestWithoutSmsPermissionsPasses() throws Exception {
        ManifestPermissions.Found found = read(permission("android.permission.INTERNET")
                + "<application><service android:name=\".Listener\""
                + " android:permission=\"android.permission.BIND_NOTIFICATION_LISTENER_SERVICE\" /></application>\n");
        assertEquals(List.of(), ManifestPermissions.problems(found, SMS, Set.of()));
    }

    @Test
    public void everySmsPermissionIsCaughtOneByOne() throws Exception {
        for (String name : SMS) {
            ManifestPermissions.Found found = read(permission(name));
            assertEquals(List.of("forbidden permission is present: " + name),
                    ManifestPermissions.problems(found, SMS, Set.of()));
        }
    }

    @Test
    public void permissionAskedOnlyFromAndroid6IsCaughtToo() throws Exception {
        ManifestPermissions.Found found = read(
                "<uses-permission-sdk-23 android:name=\"android.permission.RECEIVE_MMS\" />\n");
        assertEquals(List.of("forbidden permission is present: android.permission.RECEIVE_MMS"),
                ManifestPermissions.problems(found, SMS, Set.of()));
    }

    @Test
    public void permissionWithAnSdkLimitIsCaughtToo() throws Exception {
        ManifestPermissions.Found found = read(
                "<uses-permission android:maxSdkVersion=\"28\" android:name=\"android.permission.READ_SMS\" />\n");
        assertEquals(1, ManifestPermissions.problems(found, SMS, Set.of()).size());
    }

    @Test
    public void directManifestMustHoldItsSmsPermissions() throws Exception {
        ManifestPermissions.Found all = read(permission("android.permission.READ_SMS")
                + permission("android.permission.RECEIVE_SMS")
                + permission("android.permission.RECEIVE_MMS"));
        assertEquals(List.of(), ManifestPermissions.problems(all, Set.of(), SMS));

        ManifestPermissions.Found two = read(permission("android.permission.READ_SMS")
                + permission("android.permission.RECEIVE_SMS"));
        assertEquals(List.of("expected permission is missing: android.permission.RECEIVE_MMS"),
                ManifestPermissions.problems(two, Set.of(), SMS));
    }

    @Test
    public void accessibilityServiceIsNeverAllowed() throws Exception {
        ManifestPermissions.Found found = read(
                "<application><service android:name=\".ScreenHelper\""
                        + " android:permission=\"android.permission.BIND_ACCESSIBILITY_SERVICE\" /></application>\n");
        assertEquals(List.of("an accessibility service is declared: .ScreenHelper"),
                ManifestPermissions.problems(found, Set.of(), Set.of()));
    }

    @Test
    public void nameWithoutAndroidNamespaceDoesNotCount() throws Exception {
        // A permission only counts when it is written the way Android reads it.
        ManifestPermissions.Found found = read("<uses-permission name=\"android.permission.READ_SMS\" />\n");
        assertTrue(found.permissions().isEmpty());
    }

    @Test(expected = org.xml.sax.SAXException.class)
    public void documentTypeDeclarationIsRefused() throws Exception {
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE manifest><manifest/>";
        ManifestPermissions.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String specialUse(String description) {
        return "<application><service android:name=\".Alive\" android:foregroundServiceType=\"specialUse\">"
                + "<property android:name=\"android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE\" android:value=\"" + description + "\" />"
                + "</service></application>\n";
    }

    @Test
    public void aServiceOfThePlayEditionMustNotSayItHandlesTexts() throws Exception {
        for (String said : List.of("Forwards the texts the user picked.", "Forwards SMS and app notifications.",
                "Reads MMS too.", "Forwards a text message.", "문자를 보낸다")) {
            ManifestPermissions.Found found = read(specialUse(said));
            assertEquals(said, 1, ManifestPermissions.problems(found, SMS, Set.of(), false).size());
            assertEquals("the direct edition may say so: " + said, List.of(), ManifestPermissions.problems(found, Set.of(), Set.of(), true));
        }
    }

    @Test
    public void wordsThatOnlyContainTextAreFine() throws Exception {
        ManifestPermissions.Found found = read(specialUse("Forwards the app notifications the user picked, in context."));
        assertEquals(List.of(), ManifestPermissions.problems(found, SMS, Set.of(), false));
    }

    @Test
    public void aServiceMustSayWhatItDoes() throws Exception {
        for (String said : List.of("", "  ", "${fgsSubtype}")) {
            ManifestPermissions.Found found = read(specialUse(said));
            assertEquals("'" + said + "'", 1, ManifestPermissions.problems(found, Set.of(), Set.of(), true).size());
        }
    }
}
