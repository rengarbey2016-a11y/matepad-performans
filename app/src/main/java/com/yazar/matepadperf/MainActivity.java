package com.yazar.matepadperf;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

import org.json.JSONObject;

import java.util.List;

public class MainActivity extends Activity {

    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestHighestRefreshRate();

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0e1116"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(true);

        web.addJavascriptInterface(new Bridge(), "Native");
        web.loadUrl("file:///android_asset/index.html");
    }

    /** Bu uygulamanın ekranı için aynı çözünürlükteki en yüksek yenileme hızını ister (örn. 120 Hz). */
    private void requestHighestRefreshRate() {
        try {
            Display d = getWindowManager().getDefaultDisplay();
            Display.Mode cur = d.getMode();
            float best = 0f;
            int id = cur.getModeId();
            for (Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() == cur.getPhysicalWidth()
                        && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && m.getRefreshRate() > best) {
                    best = m.getRefreshRate();
                    id = m.getModeId();
                }
            }
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = id;
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("Native");
            web.destroy();
        }
        super.onDestroy();
    }

    /** Sayfadan çağrılan, yalnızca bu uygulamanın kendi yerel sayfasına açık köprü. */
    private class Bridge {

        @JavascriptInterface
        public String getSystemInfo() {
            try {
                JSONObject o = new JSONObject();

                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                o.put("ramTotalMb", mi.totalMem / 1048576L);
                o.put("ramAvailMb", mi.availMem / 1048576L);
                o.put("lowMemory", mi.lowMemory);

                StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
                o.put("storTotalGb", sf.getTotalBytes() / 1073741824.0);
                o.put("storFreeGb", sf.getAvailableBytes() / 1073741824.0);

                Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (bi != null) {
                    int level = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    o.put("batLevel", scale > 0 ? level * 100 / scale : -1);
                    o.put("batTempC", bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10.0);
                    o.put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL);
                }

                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                o.put("thermal", Build.VERSION.SDK_INT >= 29 ? pm.getCurrentThermalStatus() : -1);
                o.put("powerSave", pm.isPowerSaveMode());

                o.put("hz", getWindowManager().getDefaultDisplay().getRefreshRate());
                o.put("sdk", Build.VERSION.SDK_INT);
                o.put("release", Build.VERSION.RELEASE);
                o.put("model", Build.MODEL);
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        /** Arka plandaki kullanıcı uygulamaları için bellek temizleme ister. Sonucu sayfa ölçerek gösterir. */
        @JavascriptInterface
        public String cleanBackground() {
            int n = 0;
            try {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                List<ApplicationInfo> apps = getPackageManager().getInstalledApplications(0);
                for (ApplicationInfo a : apps) {
                    if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                    if (a.packageName.equals(getPackageName())) continue;
                    am.killBackgroundProcesses(a.packageName);
                    n++;
                }
            } catch (Throwable ignored) {
            }
            return "{\"requested\":" + n + "}";
        }

        @JavascriptInterface
        public void openSettings(final String key) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String action;
                    switch (key) {
                        case "battery": action = Settings.ACTION_BATTERY_SAVER_SETTINGS; break;
                        case "display": action = Settings.ACTION_DISPLAY_SETTINGS; break;
                        case "dev": action = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS; break;
                        case "about": action = Settings.ACTION_DEVICE_INFO_SETTINGS; break;
                        case "storage": action = Settings.ACTION_INTERNAL_STORAGE_SETTINGS; break;
                        case "apps": action = Settings.ACTION_APPLICATION_SETTINGS; break;
                        default: action = Settings.ACTION_SETTINGS;
                    }
                    try {
                        startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Throwable t) {
                        try {
                            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        }
    }
}
