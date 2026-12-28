package com.joechiboo.cardeduet;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.net.Uri;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;
import org.xmlpull.v1.XmlPullParser;

/**
 * 看看「這支手機上這一版的 Duet」對外開了哪些入口。只讀 Android 本來就讓其他 App 看的
 * 公開宣告（同桌面 App 能看到的程度），不讀 Duet 的任何資料。
 */
final class DuetProbe {
    static final String DUET = "com.anthropic.aibo";
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    static final class Entry {
        final String method;
        final String title;

        Entry(String method, String title) {
            this.method = method;
            this.title = title;
        }
    }

    final List<Entry> entries = new ArrayList<Entry>();
    final StringBuilder report = new StringBuilder();
    boolean installed;
    boolean isAssistant;

    static DuetProbe run(Context c) {
        DuetProbe p = new DuetProbe();
        p.look(c.getApplicationContext());
        return p;
    }

    /** 目前的預設助理；讀不到時回傳空字串。 */
    static String assistant(Context c) {
        try {
            String value = Settings.Secure.getString(c.getContentResolver(), "assistant");
            return value == null ? "" : value;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void look(Context c) {
        PackageManager pm = c.getPackageManager();
        PackageInfo info;
        try {
            info = pm.getPackageInfo(DUET, PackageManager.GET_ACTIVITIES);
        } catch (PackageManager.NameNotFoundException e) {
            line("找不到 Claude Duet（" + DUET + "）");
            return;
        }
        installed = true;
        String assistant = assistant(c);
        isAssistant = assistant.startsWith(DUET + "/");
        line("Android " + android.os.Build.VERSION.RELEASE + "，" + android.os.Build.MODEL);
        line("Duet " + info.versionName);
        line("預設助理 " + (assistant.isEmpty() ? "（讀不到）" : assistant));

        entries.add(new Entry(Prefs.TAP, "開啟 Duet，再代按語音鈕"));
        entries.add(new Entry(Prefs.ASSIST_SYSTEM, "叫出預設助理（等同長按電源鍵）"));
        entries.add(new Entry(Prefs.ASSIST_SHOW, "叫出預設助理（備用）"));

        line("\n[回應的動作]");
        String[] actions = {
            Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND, "android.intent.action.VOICE_ASSIST",
            "android.speech.action.VOICE_SEARCH_HANDS_FREE", "android.speech.action.WEB_SEARCH",
        };
        for (String action : actions) offer(pm, new Intent(action).setPackage(DUET), action);
        // 分享與連結不會開始語音，只列在報告裡參考。
        only(pm, new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(DUET), "分享文字");
        only(pm, new Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/messages")).setPackage(DUET), "claude.ai/messages 連結");

        line("\n[桌面捷徑]");
        shortcuts(c, pm);

        line("\n[小工具]");
        for (AppWidgetProviderInfo w : AppWidgetManager.getInstance(c).getInstalledProviders()) {
            if (DUET.equals(w.provider.getPackageName())) line("- " + w.loadLabel(pm) + "：" + w.provider.getClassName());
        }
        line("\n[快速設定方塊]");
        for (ResolveInfo r : pm.queryIntentServices(new Intent("android.service.quicksettings.action.QS_TILE").setPackage(DUET), 0)) {
            line("- " + r.loadLabel(pm) + "：" + r.serviceInfo.name);
        }
        line("\n[對外開放的畫面]");
        if (info.activities != null) {
            for (ActivityInfo a : info.activities) if (a.exported) line("- " + a.name + (a.permission == null ? "" : "（需權限 " + a.permission + "）"));
        }
    }

    private void offer(PackageManager pm, Intent intent, String name) {
        ResolveInfo found = pm.resolveActivity(intent, 0);
        if (found == null || !open(found.activityInfo)) return;
        Intent exact = new Intent(intent).setPackage(null)
            .setComponent(new ComponentName(found.activityInfo.packageName, found.activityInfo.name));
        entries.add(new Entry(Prefs.INTENT + exact.toUri(Intent.URI_INTENT_SCHEME), "Duet 入口：" + shortName(name)));
        line("- " + name + " → " + found.activityInfo.name);
    }

    private void only(PackageManager pm, Intent intent, String name) {
        ResolveInfo found = pm.resolveActivity(intent, 0);
        if (found != null) line("- " + name + " → " + found.activityInfo.name);
    }

    private static boolean open(ActivityInfo a) {
        return DUET.equals(a.packageName) && a.exported && a.permission == null;
    }

    private static String shortName(String action) {
        return action.substring(action.lastIndexOf('.') + 1);
    }

    /** 靜態捷徑寫在 Duet 的啟動畫面宣告裡（android.app.shortcuts）。動態捷徑只有桌面 App 讀得到。 */
    private void shortcuts(Context c, PackageManager pm) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(DUET);
        for (ResolveInfo r : pm.queryIntentActivities(main, PackageManager.GET_META_DATA)) {
            XmlResourceParser xml = r.activityInfo.loadXmlMetaData(pm, "android.app.shortcuts");
            if (xml == null) continue;
            try {
                readShortcuts(pm, pm.getResourcesForApplication(DUET), xml);
            } catch (Exception e) {
                line("- 讀不出來：" + e.getClass().getSimpleName());
            } finally {
                xml.close();
            }
        }
    }

    private void readShortcuts(PackageManager pm, Resources res, XmlResourceParser xml) throws Exception {
        String label = "";
        Intent last = null;
        for (int t = xml.getEventType(); t != XmlPullParser.END_DOCUMENT; t = xml.next()) {
            if (t == XmlPullParser.START_TAG && "shortcut".equals(xml.getName())) {
                last = null;
                String id = text(res, xml, "shortcutId");
                label = text(res, xml, "shortcutShortLabel");
                if (label.isEmpty()) label = id;
            } else if (t == XmlPullParser.START_TAG && "intent".equals(xml.getName())) {
                // 系統自己的解析方式：會一併讀入 action、目標、資料與 extra。
                last = Intent.parseIntent(res, xml, xml);
            } else if (t == XmlPullParser.END_TAG && "shortcut".equals(xml.getName()) && last != null) {
                ResolveInfo to = pm.resolveActivity(last, 0);
                boolean usable = to != null && open(to.activityInfo);
                line("- " + label + (usable ? "（可用）" : "（未對外開放）") + " " + last.toUri(Intent.URI_INTENT_SCHEME));
                if (usable) entries.add(new Entry(Prefs.INTENT + last.toUri(Intent.URI_INTENT_SCHEME), "Duet 捷徑：" + label));
            }
        }
    }

    private static String text(Resources res, XmlResourceParser xml, String name) {
        int id = xml.getAttributeResourceValue(ANDROID, name, 0);
        String value = id != 0 ? res.getString(id) : xml.getAttributeValue(ANDROID, name);
        return value == null ? "" : value;
    }

    private void line(String text) { report.append(text).append('\n'); }
}
