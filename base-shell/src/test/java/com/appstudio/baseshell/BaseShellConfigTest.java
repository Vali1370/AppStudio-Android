package com.appstudio.baseshell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
public class BaseShellConfigTest {
    private static final String VALID = "{"
        + "\"format\":\"appstudio-base-shell-config\","
        + "\"formatVersion\":1,"
        + "\"appLabel\":\"نمونه فارسی\","
        + "\"applicationId\":\"com.example.project\","
        + "\"versionCode\":3,"
        + "\"versionName\":\"1.2.0\","
        + "\"entryPoint\":\"pages/home.html\"}";

    @Test
    public void readsValidVersionedConfiguration() throws Exception {
        BaseShellConfig config = BaseShellConfig.read(stream(VALID));
        assertEquals("نمونه فارسی", config.appLabel);
        assertEquals("com.example.project", config.applicationId);
        assertEquals(3, config.versionCode);
        assertEquals("1.2.0", config.versionName);
        assertEquals("pages/home.html", config.entryPoint);
    }

    @Test
    public void rejectsPathTraversalInEntryPoint() throws Exception {
        assertInvalid(VALID.replace("pages/home.html", "../outside.html"));
    }

    @Test
    public void rejectsInvalidApplicationId() throws Exception {
        assertInvalid(VALID.replace("com.example.project", "com..project"));
    }

    @Test
    public void rejectsUnknownConfigVersion() throws Exception {
        assertInvalid(VALID.replace("\"formatVersion\":1", "\"formatVersion\":2"));
    }

    @Test
    public void rejectsEmptyOrOversizedLabel() throws Exception {
        assertInvalid(VALID.replace("نمونه فارسی", ""));
        assertInvalid(VALID.replace("نمونه فارسی", "x".repeat(51)));
    }

    private static ByteArrayInputStream stream(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertInvalid(String json) throws Exception {
        try {
            BaseShellConfig.read(stream(json));
            fail("Expected invalid Base Shell configuration");
        } catch (JSONException expected) {
            // Expected validation failure.
        }
    }
}
