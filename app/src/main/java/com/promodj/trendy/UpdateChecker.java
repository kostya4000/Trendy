package com.promodj.trendy;

import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Проверка новой версии в релизах GitHub. */
final class UpdateChecker {

    private static final String LATEST_URL =
            "https://api.github.com/repos/kostya4000/Trendy/releases/latest";

    static final class Release {
        String version;
        String apkUrl;
        String pageUrl;
        String notes;
    }

    private UpdateChecker() {
    }

    /** Версия установленного приложения из манифеста (пусто, если недоступна). */
    static String currentVersion(Context context) {
        try {
            String name = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** Последний релиз или null, если сети нет или ответ не разобрался. */
    static Release fetchLatest() {
        try {
            JSONObject json = new JSONObject(Http.getJson(LATEST_URL));
            Release release = new Release();
            release.version = cleanVersion(json.optString("tag_name"));
            if (release.version.length() == 0) {
                return null;
            }
            release.pageUrl = json.optString("html_url");
            release.notes = json.optString("body").trim();
            JSONArray assets = json.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) {
                        continue;
                    }
                    String name = asset.optString("name");
                    if (name.toLowerCase(Locale.US).endsWith(".apk")) {
                        release.apkUrl = asset.optString("browser_download_url");
                        break;
                    }
                }
            }
            return release;
        } catch (Exception e) {
            // Молча: проверка обновлений не должна мешать запуску.
            return null;
        }
    }

    static boolean isNewer(String available, String installed) {
        return compareVersions(available, installed) > 0;
    }

    /** Сравнение по числовым частям: "1.10" новее "1.9.3", суффиксы вроде -rc1 отбрасываются. */
    static int compareVersions(String first, String second) {
        List<Integer> left = numbers(first);
        List<Integer> right = numbers(second);
        int count = Math.max(left.size(), right.size());
        for (int i = 0; i < count; i++) {
            int a = i < left.size() ? left.get(i) : 0;
            int b = i < right.size() ? right.get(i) : 0;
            if (a != b) {
                return a < b ? -1 : 1;
            }
        }
        return 0;
    }

    static String cleanVersion(String tag) {
        if (tag == null) {
            return "";
        }
        String value = tag.trim();
        while (value.startsWith("v") || value.startsWith("V")) {
            value = value.substring(1);
        }
        return value;
    }

    private static List<Integer> numbers(String version) {
        String value = cleanVersion(version);
        List<Integer> parts = new ArrayList<>();
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                int number = 0;
                while (i < value.length()) {
                    char digit = value.charAt(i);
                    if (digit < '0' || digit > '9') {
                        break;
                    }
                    number = number * 10 + (digit - '0');
                    i++;
                }
                parts.add(number);
            } else if (c == '.') {
                i++;
            } else {
                break;
            }
        }
        if (parts.isEmpty()) {
            parts.add(0);
        }
        return parts;
    }
}
