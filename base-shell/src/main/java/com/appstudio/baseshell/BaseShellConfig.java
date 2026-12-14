package com.appstudio.baseshell;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Validated, versioned metadata consumed by the reusable Base Shell. */
public final class BaseShellConfig {
    public static final String DEFAULT_LABEL = "AppStudio Base";
    private static final int MAX_CONFIG_BYTES = 64 * 1024;
    private static final Pattern APPLICATION_ID =
        Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\\\.[A-Za-z][A-Za-z0-9_]*)+");
    private static final Pattern ENTRY_POINT =
        Pattern.compile("[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*\\\\.html");

    public final String appLabel;
    public final String applicationId;
    public final int versionCode;
    public final String versionName;
    public final String entryPoint;

    private BaseShellConfig(String appLabel, String applicationId, int versionCode,
                            String versionName, String entryPoint) {
        this.appLabel = appLabel;
        this.applicationId = applicationId;
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.entryPoint = entryPoint;
    }

    public static BaseShellConfig read(InputStream input) throws IOException, JSONException {
        if (input == null) throw new IOException("Missing Base Shell configuration");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int count;
        while ((count = input.read(chunk)) != -1) {
            if (output.size() + count > MAX_CONFIG_BYTES) {
                throw new IOException("Base Shell configuration exceeds 64 KiB");
            }
            output.write(chunk, 0, count);
        }
        JSONObject json = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        if (!"appstudio-base-shell-config".equals(json.optString("format"))) {
            throw new JSONException("Unsupported Base Shell configuration format");
        }
        if (json.optInt("formatVersion", -1) != 1) {
            throw new JSONException("Unsupported Base Shell configuration version");
        }

        String label = json.optString("appLabel", "").trim();
        String appId = json.optString("applicationId", "").trim();
        int versionCode = json.optInt("versionCode", -1);
        String versionName = json.optString("versionName", "").trim();
        String entryPoint = json.optString("entryPoint", "").trim();

        if (label.isEmpty() || label.length() > 50) {
            throw new JSONException("appLabel must contain 1 to 50 characters");
        }
        if (!APPLICATION_ID.matcher(appId).matches()) {
            throw new JSONException("applicationId is not a valid Android package identifier");
        }
        if (versionCode < 1) throw new JSONException("versionCode must be positive");
        if (versionName.isEmpty() || versionName.length() > 32) {
            throw new JSONException("versionName must contain 1 to 32 characters");
        }
        if (!ENTRY_POINT.matcher(entryPoint).matches() || entryPoint.contains("..")) {
            throw new JSONException("entryPoint must be a relative HTML asset path");
        }
        return new BaseShellConfig(label, appId, versionCode, versionName, entryPoint);
    }

    public static BaseShellConfig defaults() {
        return new BaseShellConfig(DEFAULT_LABEL, "com.appstudio.baseshell", 1, "1.0.0", "index.html");
    }
}
