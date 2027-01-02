package work.doubao.gesture.runtime;

import static org.junit.Assert.*;

import android.app.Activity;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.IOException;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class UpdateSourceTest {
    @Test public void gitHubOnlyUsesTheReleaseTag() throws Exception {
        JSONObject release = new JSONObject().put("tag_name", "v2.1.66")
                .put("body", "Gradle 9.3.0 Wrapper").put("name", "使用 Gradle 9.3.0");
        assertEquals("v2.1.66", UpdateChecker.tagFromApi(release));
        release.put("prerelease", true);
        assertThrows(IOException.class, () -> UpdateChecker.tagFromApi(release));
        release.put("prerelease", false).put("draft", true);
        assertThrows(IOException.class, () -> UpdateChecker.tagFromApi(release));
        release.put("draft", false).remove("tag_name");
        assertThrows(IOException.class, () -> UpdateChecker.tagFromApi(release));
    }

    @Test public void fallbackOnlyUsesExplicitStableProjectVersions() throws Exception {
        JSONObject data = new JSONObject().put("description", "Gradle 9.3.0");
        assertThrows(IOException.class, () -> UpdateChecker.tagFromIndex(data));
        JSONArray tags = new JSONArray();
        data.put("versions", tags);
        for (String tag : new String[]{"2.1.59", "v2.1.66", "2.1.65", "2.2.0-beta", "Gradle 9.3.0"}) {
            tags.put(new JSONObject().put("version", tag));
        }
        assertEquals("v2.1.66", UpdateChecker.tagFromIndex(data));
    }

    @Test public void onlyAnAvailableUpdateLinksToTheReleasePage() {
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        TextView status = new TextView(host);
        host.setContentView(status);
        UpdateChecker.showResult(status, "前往下载", true);
        assertNull(ShadowAlertDialog.getLatestAlertDialog());
        assertTrue(status.performClick());
        assertEquals(UpdateChecker.RELEASES_PAGE,
                org.robolectric.Shadows.shadowOf(host).getNextStartedActivity().getDataString());
        UpdateChecker.showResult(status, "当前已是最新版本", false);
        assertFalse(status.isClickable());
        assertFalse(status.performClick());
    }
}
