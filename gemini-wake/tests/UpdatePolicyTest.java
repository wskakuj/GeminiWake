// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

public final class UpdatePolicyTest {
    private static void expect(boolean v, boolean expected, String message) {
        if (v != expected) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        String version = "0.3.2", tag = "geminiwake-v0.3.2", hash = "a".repeat(64), apk = "GeminiWake-0.3.2.apk";
        expect(UpdatePolicy.validRelease(tag, version, 6, 5, hash, 1000, apk), true, "valid release");
        expect(UpdatePolicy.validRelease(tag, version, 5, 5, hash, 1000, apk), false, "same version");
        expect(UpdatePolicy.validRelease(tag, version, 4, 5, hash, 1000, apk), false, "downgrade");
        expect(UpdatePolicy.validRelease("v0.3.2", version, 6, 5, hash, 1000, apk), false, "wrong tag");
        expect(UpdatePolicy.validRelease(tag, version, 6, 5, "invalid", 1000, apk), false, "bad digest");
        expect(UpdatePolicy.validRelease(tag, version, 6, 5, hash, UpdatePolicy.MAX_APK+1, apk), false, "oversize");
        expect(UpdatePolicy.validRelease(tag, version, 6, 5, hash, 1000, "../other.apk"), false, "wrong file");
        expect(UpdatePolicy.trustedUrl(UpdatePolicy.API), true, "API");
        expect(UpdatePolicy.trustedUrl(UpdatePolicy.assetUrl(tag, apk)), true, "release URL");
        expect(UpdatePolicy.trustedUrl("https://release-assets.githubusercontent.com/path"), true, "asset CDN");
        for (String bad : new String[] {"http://github.com/x", "https://github.com.evil.example/x",
                "https://evil.example/x", "https://evil@github.com/x", "https://github.com:123/x", "file:///x"})
            expect(UpdatePolicy.trustedUrl(bad), false, bad);
        System.out.println("UpdatePolicyTest passed");
    }
}
