package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URI;

public class UpdateCheckTest {
    private static final String TAG_V123 = "{\"tag_name\":\"v1.2.3\"}";

    @Test
    public void fixedUrlIsTheSingleGitHubReleasesPath() {
        URI uri = URI.create(UpdateCheck.LATEST_URL);
        assertEquals("https", uri.getScheme());
        assertEquals("api.github.com", uri.getHost());
        assertEquals(Net.GITHUB_LATEST_PATH, uri.getPath());
        assertEquals(-1, uri.getPort());
        assertNull(uri.getQuery());
        assertNull(uri.getFragment());
        assertNull(uri.getUserInfo());
        assertTrue(Net.jsonPathAllowed(uri.getHost(), uri.getPath()));
        assertTrue(UpdateCheck.MAX_RESPONSE_BYTES >= 32 * 1024);
        assertTrue(UpdateCheck.MAX_RESPONSE_BYTES <= 64 * 1024);
    }

    @Test
    public void parseTagAcceptsGitHubShapedJsonAndIgnoresExtraFields() {
        String json =
                "\n\t { \"url\": \"https://api.github.com/repos/x/y/releases/1\",\n"
                        + "  \"tag_name\" : \"v1.2.3\",\n"
                        + "  \"name\": \"Release <b>v1.2.3</b>\",\n"
                        + "  \"body\": \"<script>alert(1)</script>\",\n"
                        + "  \"draft\": false, \"assets\": [{\"id\": 1, \"size\": 2.5e3}],\n"
                        + "  \"nullish\": null, \"escaped\": \"quote \\\" slash \\\\ \\u00e9\" }\n";
        assertEquals("1.2.3", UpdateCheck.parseTag(json));
        assertFalse(UpdateCheck.parseTag(json).contains("<"));
        assertEquals(
                "1.2.3-beta.1",
                UpdateCheck.parseTag("{\"tag_name\": \"1.2.3-beta.1\", \"id\": 7}"));
        assertEquals("1.2.3", UpdateCheck.parseTag("{\"tag_name\":\"\\u00761.2.3\"}"));
        assertEquals(
                "1.2.3",
                UpdateCheck.parseTag("{\"tag_name\":\"v1.2.3\",\"nested\":{\"a\":[1,2,{}]}}"));
    }

    @Test
    public void parseTagRejectsMissingDuplicateNonStringAndMalformedInputs() {
        for (String bad :
                new String[] {
                    null,
                    "",
                    "   ",
                    "{}",
                    "{\"name\":\"Release\"}",
                    "{\"tag_name\":null}",
                    "{\"tag_name\":123}",
                    "{\"tag_name\":[\"v1.2.3\"]}",
                    "{\"tag_name\":{\"v\":\"1.2.3\"}}",
                    "{\"tag_name\":\"v1.2.3\",\"tag_name\":\"v1.2.4\"}",
                    "{\"tag_name\":\"v1.2.3\"",
                    "{\"tag_name\":\"v1.2.3\",}",
                    "{\"tag_name\" \"v1.2.3\"}",
                    "{'tag_name':'v1.2.3'}",
                    "{\"tag_name\":\"v1.2.3\"} trailing",
                    "{\"tag_name\":\"v1.2.3\"}{}",
                    "{\"tag_name\":\"v1.2.3\\n\"}",
                    "{\"tag_name\":\"v1.2.3\\x\"}",
                    "{\"tag_name\":\"v1.2.3\\uD800\"}",
                    "{\"tag_name\":\"v1.2.3\\uDC00\"}",
                    "{\"tag_name\":\"v1.2.3\\uD800\\u0041\"}",
                    "{\"other\":01,\"tag_name\":\"v1.2.3\"}",
                    "{\"other\":+1,\"tag_name\":\"v1.2.3\"}",
                    "{\"other\":.5,\"tag_name\":\"v1.2.3\"}",
                    "{\"other\":1.,\"tag_name\":\"v1.2.3\"}",
                    "{\"other\":tru,\"tag_name\":\"v1.2.3\"}",
                    "{\"tag_name\":\"<b>v1.2.3</b>\"}",
                    "{\"tag_name\":\"<script>alert(1)</script>\"}",
                    "{\"tag_name\":\"v1.2.3 &amp;\"}",
                    "{\"tag_name\":\"v1.2\"}",
                    "{\"tag_name\":\"V1.2.3\"}",
                    "<html><body>v1.2.3</body></html>",
                    "v1.2.3"
                }) {
            assertNull(String.valueOf(bad), UpdateCheck.parseTag(bad));
        }
        // A valid but too-deep nested value next to tag_name.
        StringBuilder tooDeep = new StringBuilder("{\"a\":");
        for (int i = 0; i < 40; i++) tooDeep.append("[");
        tooDeep.append("1");
        for (int i = 0; i < 40; i++) tooDeep.append("]");
        tooDeep.append(",\"tag_name\":\"v1.2.3\"}");
        assertNull(UpdateCheck.parseTag(tooDeep.toString()));
    }

    @Test
    public void parseTagRejectsOversizedResponses() {
        StringBuilder huge = new StringBuilder("{\"tag_name\":\"v1.2.3\",\"pad\":\"");
        while (huge.length() <= UpdateCheck.MAX_RESPONSE_BYTES) huge.append("x");
        huge.append("\"}");
        assertTrue(huge.length() > UpdateCheck.MAX_RESPONSE_BYTES);
        assertNull(UpdateCheck.parseTag(huge.toString()));
        assertNull(
                UpdateCheck.parseTag(
                        "{\"tag_name\":\"" + "1".repeat(UpdateCheck.MAX_RESPONSE_BYTES) + "\"}"));
    }

    @Test
    public void guardMapsOfflineBuildOfflineModeAndOffWithoutNetwork() {
        assertEquals(UpdateCheck.Reason.OFFLINE_BUILD, UpdateCheck.guard(false, false, true));
        assertEquals(UpdateCheck.Reason.OFFLINE_BUILD, UpdateCheck.guard(false, true, false));
        assertEquals(UpdateCheck.Reason.OFFLINE_MODE, UpdateCheck.guard(true, true, true));
        assertEquals(UpdateCheck.Reason.OFF, UpdateCheck.guard(true, false, false));
        assertEquals(UpdateCheck.Reason.NONE, UpdateCheck.guard(true, false, true));
        assertEquals(
                new UpdateCheck.Outcome(UpdateCheck.Result.UNAVAILABLE, UpdateCheck.Reason.OFF, ""),
                UpdateCheck.check(true, false, false, "0.9.2", TAG_V123));
        assertEquals(
                new UpdateCheck.Outcome(
                        UpdateCheck.Result.UNAVAILABLE, UpdateCheck.Reason.OFFLINE_BUILD, ""),
                UpdateCheck.check(false, false, true, "0.9.2", TAG_V123));
        assertEquals(
                new UpdateCheck.Outcome(
                        UpdateCheck.Result.UNAVAILABLE, UpdateCheck.Reason.OFFLINE_MODE, ""),
                UpdateCheck.check(true, true, true, "0.9.2", TAG_V123));
    }

    @Test
    public void resultMappingComparesInstalledVersionWithLatestTag() {
        UpdateCheck.Outcome available = UpdateCheck.fromJson("0.9.2", TAG_V123);
        assertEquals(UpdateCheck.Result.UPDATE_AVAILABLE, available.result);
        assertEquals(UpdateCheck.Reason.NONE, available.reason);
        assertEquals("1.2.3", available.version);

        assertEquals(UpdateCheck.Result.UP_TO_DATE, UpdateCheck.fromJson("1.2.3", TAG_V123).result);
        assertEquals(UpdateCheck.Result.UP_TO_DATE, UpdateCheck.fromJson("2.0.0", TAG_V123).result);
        assertEquals(
                UpdateCheck.Result.UPDATE_AVAILABLE,
                UpdateCheck.fromJson("1.2.3-beta.1", TAG_V123).result);
        assertEquals(
                UpdateCheck.Result.UP_TO_DATE,
                UpdateCheck.fromJson("1.2.3+local", TAG_V123).result);
    }

    @Test
    public void shouldShowDropsRemoteResultsAfterOptOutButKeepsGuardNotices() {
        UpdateCheck.Outcome available =
                new UpdateCheck.Outcome(
                        UpdateCheck.Result.UPDATE_AVAILABLE, UpdateCheck.Reason.NONE, "1.2.3");
        UpdateCheck.Outcome upToDate =
                new UpdateCheck.Outcome(
                        UpdateCheck.Result.UP_TO_DATE, UpdateCheck.Reason.NONE, "1.2.3");
        UpdateCheck.Outcome failed = UpdateCheck.unavailable(UpdateCheck.Reason.NETWORK);
        UpdateCheck.Outcome badResponse = UpdateCheck.unavailable(UpdateCheck.Reason.RESPONSE);
        UpdateCheck.Outcome badInstalled = UpdateCheck.unavailable(UpdateCheck.Reason.INSTALLED);
        assertTrue(UpdateCheck.shouldShow(available, true));
        assertTrue(UpdateCheck.shouldShow(upToDate, true));
        assertTrue(UpdateCheck.shouldShow(failed, true));
        assertFalse(UpdateCheck.shouldShow(available, false));
        assertFalse(UpdateCheck.shouldShow(upToDate, false));
        assertFalse(UpdateCheck.shouldShow(failed, false));
        assertFalse(UpdateCheck.shouldShow(badResponse, false));
        assertFalse(UpdateCheck.shouldShow(badInstalled, false));
        assertTrue(UpdateCheck.shouldShow(UpdateCheck.unavailable(UpdateCheck.Reason.OFF), false));
        assertTrue(
                UpdateCheck.shouldShow(
                        UpdateCheck.unavailable(UpdateCheck.Reason.OFFLINE_BUILD), false));
        assertTrue(
                UpdateCheck.shouldShow(
                        UpdateCheck.unavailable(UpdateCheck.Reason.OFFLINE_MODE), false));
        assertFalse(UpdateCheck.shouldShow(null, true));
    }

    @Test
    public void malformedInstalledVersionOrResponseIsUnavailableAndNeverRendersHtml() {
        UpdateCheck.Outcome badResponse =
                UpdateCheck.fromJson("0.9.2", "{\"tag_name\":\"<b>1.2.3</b>\"}");
        assertEquals(UpdateCheck.Result.UNAVAILABLE, badResponse.result);
        assertEquals(UpdateCheck.Reason.RESPONSE, badResponse.reason);
        assertEquals("", badResponse.version);
        UpdateCheck.Outcome badInstalled = UpdateCheck.fromJson("dev-build", TAG_V123);
        assertEquals(UpdateCheck.Result.UNAVAILABLE, badInstalled.result);
        assertEquals(UpdateCheck.Reason.INSTALLED, badInstalled.reason);
        UpdateCheck.Outcome htmlPage = UpdateCheck.fromJson("0.9.2", "<html>v1.2.3</html>");
        assertEquals(UpdateCheck.Result.UNAVAILABLE, htmlPage.result);
        assertEquals("", htmlPage.version);
    }
}
