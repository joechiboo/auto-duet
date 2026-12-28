package com.joechiboo.cardeduet;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 手機上的設定與測試畫面。所有選擇都在停車或在家時做，車上只剩一顆按鈕。 */
public final class SetupActivity extends Activity {
    private static final int TEST_SECONDS = 8;

    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout page;
    private TextView stateLine;
    /** 平常用不到的兩段（預設助理、檢查報告）是否展開。 */
    private boolean advanced;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        page.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    /** 從系統設定回來時，重新檢查一次。 */
    @Override protected void onResume() {
        super.onResume();
        build();
        main.post(watch);
    }

    @Override protected void onPause() {
        main.removeCallbacks(watch);
        super.onPause();
    }

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            stateLine.setText("目前狀態：" + DuetCall.state().title + "（" + DuetCall.state().detail + "）");
            main.postDelayed(this, 500);
        }
    };

    private void build() {
        page.removeAllViews();
        final DuetProbe probe = DuetProbe.run(this);
        final String method = Prefs.method(this);

        stateLine = text("", 14);
        heading("1. 必要設定");
        check(probe.installed, "已安裝 Claude Duet", "請先安裝並登入 Claude Duet");
        check(Settings.canDrawOverlays(this), "已允許顯示在其他應用程式上層", "尚未允許顯示在其他應用程式上層，車機按了不會有反應");
        button("開啟「顯示在其他應用程式上層」設定", new View.OnClickListener() {
            @Override public void onClick(View v) {
                open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            }
        });

        heading("2. 選一種開啟方式並測試");
        text("按「" + TEST_SECONDS + " 秒後測試」後，請回到桌面等待，模擬在車機按下的情況。Duet 開始聽您說話就算成功。", 14);
        for (final DuetProbe.Entry e : probe.entries) entry(e, e.method.equals(method));

        heading("3. 代按語音鈕（保留 Gemini 時使用）");
        check(DuetTapService.isOn(), "代按服務已開啟", "代按服務未開啟；沒開時只會打開 Duet，要自己點語音鈕");
        button("開啟無障礙設定", new View.OnClickListener() {
            @Override public void onClick(View v) { open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        });
        text("按不到時，把 Duet 語音鈕的名稱填在這裡：", 14);
        final EditText label = new EditText(this);
        label.setSingleLine(true);
        label.setHint("留空＝自動判斷");
        label.setText(Prefs.talkLabel(this));
        page.addView(label);
        button("儲存名稱", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setTalkLabel(SetupActivity.this, label.getText().toString());
                toast("已儲存");
            }
        });
        if (!DuetTapService.seen.isEmpty()) text("上次在 Duet 看到的按鈕：" + DuetTapService.seen, 13);

        heading("4. 車機上的頻道快捷（選用）");
        text("勾選的頻道會列在車機的清單裡，點了會先切到那個頻道再開始聽，比直接開始多兩三秒。"
            + "頻道名稱會顯示在車機螢幕上，同車的人看得到。需要開啟代按服務。", 14);
        button("重新讀取頻道", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent duet = getPackageManager().getLaunchIntentForPackage(DuetProbe.DUET);
                if (!DuetTapService.isOn() || duet == null) { toast("請先安裝 Duet 並開啟代按服務"); return; }
                toast("正在打開 Duet 的頻道清單，讀完會自己回來");
                DuetTapService.armScan();
                open(duet.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });
        java.util.List<String> known = Prefs.channels(this);
        final java.util.List<String> onCar = Prefs.carChannels(this);
        if (known.isEmpty()) text("還沒讀過頻道。", 14);
        for (final String name : known) {
            CheckBox box = new CheckBox(this);
            box.setText(name);
            box.setTextSize(16);
            box.setChecked(onCar.contains(name));
            box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                    Prefs.setCarChannel(SetupActivity.this, name, checked);
                    DuetMediaService.refresh();
                }
            });
            page.addView(box);
        }

        button(advanced ? "收起進階設定" : "顯示進階設定（預設助理、檢查報告）", new View.OnClickListener() {
            @Override public void onClick(View v) { advanced = !advanced; build(); }
        });
        if (!advanced) return;

        heading("5. 預設助理（選用）");
        text(probe.isAssistant ? "目前是 Claude Duet。" : "目前不是 Claude Duet，「叫出預設助理」兩項不能用。", 14);
        text("改成 Duet 後，車上的「Hey Google」與 Gemini 可能失效；改回來也在同一個畫面。", 14);
        button("開啟預設助理設定", new View.OnClickListener() {
            @Override public void onClick(View v) { open(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); }
        });

        heading("6. 檢查報告");
        text("列出這版 Duet 對外開放的入口，不含對話或帳號資料。", 14);
        button("複製報告", new View.OnClickListener() {
            @Override public void onClick(View v) {
                String all = probe.report + "\n[選用方式] " + method + "\n[代按服務] " + DuetTapService.isOn()
                    + "\n[看到的按鈕] " + DuetTapService.seen + "\n[車機頻道數] " + onCar.size() + "\n[狀態] " + DuetCall.state();
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("車上 Duet", all));
                toast("已複製");
            }
        });
        TextView report = text(probe.report.toString(), 12);
        report.setTextIsSelectable(true);
    }

    private void entry(final DuetProbe.Entry e, boolean chosen) {
        text((chosen ? "● " : "○ ") + e.title, 16);
        LinearLayout row = new LinearLayout(this);
        Button use = new Button(this);
        use.setText(chosen ? "使用中" : "改用這個");
        use.setEnabled(!chosen);
        use.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Prefs.setMethod(SetupActivity.this, e.method); build(); }
        });
        Button test = new Button(this);
        test.setText(TEST_SECONDS + " 秒後測試");
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setMethod(SetupActivity.this, e.method);
                build();
                toast(TEST_SECONDS + " 秒後開啟，請回到桌面");
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() { DuetCall.start(getApplicationContext()); }
                }, TEST_SECONDS * 1000L);
            }
        });
        row.addView(use);
        row.addView(test);
        page.addView(row);
    }

    private void heading(String s) {
        TextView v = text(s, 18);
        v.setPadding(0, dp(24), 0, dp(4));
        v.setTypeface(null, android.graphics.Typeface.BOLD);
    }

    private void check(boolean ok, String yes, String no) { text(ok ? "✓ " + yes : "✗ " + no, 15); }

    private TextView text(String s, int sp) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setPadding(0, dp(4), 0, dp(4));
        page.addView(v);
        return v;
    }

    private void button(String s, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        page.addView(b);
    }

    private void open(Intent intent) {
        try { startActivity(intent); } catch (RuntimeException e) { toast("這支手機打不開該設定，請在設定中搜尋"); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
