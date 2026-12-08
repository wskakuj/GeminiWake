// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import java.net.URI;

final class UpdatePolicy {
    static final String REPO = "wskakuj/GeminiWake";
    static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final long MAX_APK = 64L * 1024 * 1024;
    private UpdatePolicy() {}
    static boolean validVersion(String version) {
        return version != null && version.matches("[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}");
    }
    static String tag(String version) { return "geminiwake-v" + version; }
    static String apkName(String version) { return "GeminiWake-" + version + ".apk"; }
    static String assetUrl(String tag, String name) {
        return "https://github.com/" + REPO + "/releases/download/" + tag + "/" + name;
    }
    static boolean validRelease(String tag, String version, long code, long installed,
                                String hash, long size, String apk) {
        return validVersion(version) && tag(version).equals(tag) && code > installed
                && code <= Integer.MAX_VALUE && hash != null && hash.matches("[a-f0-9]{64}")
                && size > 0 && size <= MAX_APK && apkName(version).equals(apk);
    }
    static boolean trustedUrl(String url) {
        try {
            URI u = URI.create(url);
            String host = u.getHost();
            return "https".equals(u.getScheme()) && u.getRawUserInfo() == null
                    && (u.getPort() == -1 || u.getPort() == 443)
                    && ("api.github.com".equals(host) || "github.com".equals(host)
                    || "release-assets.githubusercontent.com".equals(host)
                    || "objects.githubusercontent.com".equals(host)
                    || "github-releases.githubusercontent.com".equals(host));
        } catch (RuntimeException e) { return false; }
    }
}
