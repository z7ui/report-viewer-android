package com.z7ui.reportviewer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    private static final String TAG = "ReportViewer";
    private static final int REQ_ZIP = 1001;
    private static final String MANIFEST = "https://www.z7ui.cn/apps-archive/version.json";
    private static final String SITE_BASE = "https://www.z7ui.cn/d/";

    private WebView web;
    private LinearLayout welcome;
    private LinearLayout toolbar;
    private LocalHttpServer server;
    private File site;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setDecorFitsSystemWindows(true);
        site = new File(getFilesDir(), "site");
        site.mkdirs();

        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setBackgroundColor(0xFFF4F7FA);
        setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 悬浮菜单按钮，不占垂直空间，全景画面尽量大
        toolbar = new LinearLayout(this);
        toolbar.setBackgroundColor(0xAA0B6E77);
        toolbar.setPadding(20, 10, 20, 10);
        toolbar.setVisibility(android.view.View.GONE);
        android.widget.FrameLayout.LayoutParams fp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.gravity = Gravity.TOP | Gravity.END;
        fp.setMargins(0, 150, 12, 0);
        root.addView(toolbar, fp);
        TextView menuIcon = new TextView(this);
        menuIcon.setText("≡ 菜单");
        menuIcon.setTextColor(0xFFFFFFFF);
        menuIcon.setTextSize(13);
        toolbar.addView(menuIcon);
        toolbar.setOnClickListener(v -> showMoreMenu());

        welcome = new LinearLayout(this);
        welcome.setOrientation(LinearLayout.VERTICAL);
        welcome.setGravity(Gravity.CENTER);
        welcome.setPadding(48, 48, 48, 48);
        root.addView(welcome, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(22);
        title.setTextColor(0xFF0B6E77);
        title.setGravity(Gravity.CENTER);
        welcome.addView(title);

        TextView ver = new TextView(this);
        ver.setText(getString(R.string.version_fmt, versionName(), versionCode()));
        ver.setTextSize(12);
        ver.setTextColor(0xFF6B7C8A);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, 6, 0, 0);
        welcome.addView(ver);

        TextView desc = new TextView(this);
        desc.setText("\n请导入原始数据 ZIP（包含 report/ 目录）。\n所有数据只保存在本机，不会上传。");
        desc.setTextSize(14);
        desc.setTextColor(0xFF4A5A66);
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, 16, 0, 16);
        welcome.addView(desc);

        TextView perm = new TextView(this);
        perm.setText("所需权限：仅 INTERNET（只监听 127.0.0.1 本机回环，不访问外网）\n"
                + "以及你主动选择 ZIP 时的临时读取授权；不申请存储、定位、通讯录等权限。");
        perm.setTextSize(12);
        perm.setTextColor(0xFF6B7C8A);
        perm.setGravity(Gravity.CENTER);
        perm.setPadding(0, 0, 0, 24);
        welcome.addView(perm);

        welcome.addView(primaryButton("选择原始数据 ZIP", v -> pickZip()));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(0, 16, 0, 0);
        welcome.addView(bar);
        bar.addView(smallButton(getString(R.string.btn_update), v -> checkUpdate()));
        bar.addView(smallButton(getString(R.string.btn_source), v -> openUrl("https://github.com/z7ui/report-viewer")));
        bar.addView(smallButton(getString(R.string.btn_article), v -> openUrl("https://www.z7ui.cn/report-viewer/")));
        bar.addView(smallButton(getString(R.string.btn_more), v -> openUrl("https://www.z7ui.cn/apps/")));

        welcome.addView(smallButton(getString(R.string.btn_about), v -> showAbout()),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUserAgentString(ws.getUserAgentString() + " ReportViewer/1.0");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u != null && "http".equals(u.getScheme()) && "127.0.0.1".equals(u.getHost())) {
                    return false;
                }
                if (u != null && ("https".equals(u.getScheme()) || "http".equals(u.getScheme()))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                return true;
            }
        });
        root.addView(web, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.setVisibility(android.view.View.GONE);

        if (new File(site, "report/ticket.json").exists()) {
            startViewer();
        }
        handleIntent(getIntent());
    }

    private Button toolButton(String text, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setBackgroundColor(0x00000000);
        b.setTextColor(0xFFFFFFFF);
        b.setPadding(18, 4, 18, 4);
        b.setOnClickListener(l);
        return b;
    }

    private void showHome() {
        toolbar.setVisibility(android.view.View.GONE);
        welcome.setVisibility(android.view.View.VISIBLE);
        web.setVisibility(android.view.View.GONE);
    }

    private void showMoreMenu() {
        final String[] items = {
                "返回首页",
                "换一份报告（重新导入 ZIP）",
                getString(R.string.btn_about),
                getString(R.string.btn_update),
                getString(R.string.btn_source),
                getString(R.string.btn_article),
                getString(R.string.btn_more)
        };
        new AlertDialog.Builder(this)
                .setTitle("菜单")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0 -> showHome();
                        case 1 -> pickZip();
                        case 2 -> showAbout();
                        case 3 -> checkUpdate();
                        case 4 -> openUrl("https://github.com/z7ui/report-viewer");
                        case 5 -> openUrl("https://www.z7ui.cn/report-viewer/");
                        case 6 -> openUrl("https://www.z7ui.cn/apps/");
                    }
                })
                .show();
    }

    private Button primaryButton(String text, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setBackgroundColor(0xFF0B6E77);
        b.setTextColor(0xFFFFFFFF);
        b.setOnClickListener(l);
        return b;
    }

    private Button smallButton(String text, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setBackgroundColor(0xFFE3EDF0);
        b.setTextColor(0xFF0B6E77);
        b.setTextSize(12);
        b.setPadding(12, 6, 12, 6);
        b.setOnClickListener(l);
        return b;
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.version_fmt, versionName(), versionCode())
                        + "\n\n用途：把已有的服务报告原始数据（JSON 与图片）在本地离线查看，"
                        + "包括工单信息、现场照片和 360° 全景管路图。\n\n"
                        + "所需权限：\n"
                        + "1. INTERNET —— 仅用于 127.0.0.1 本机回环 HTTP 服务，让全景引擎加载本地贴图，不访问外网。\n"
                        + "2. 选择 ZIP 时的临时读取授权 —— 由系统文件选择器授予，不申请存储权限。\n"
                        + "3. 不申请定位、通讯录、相机、麦克风等任何其它权限。\n\n"
                        + "隐私：所有数据只保存在本机应用私有目录，不上传、不分享。\n\n"
                        + "源码：https://github.com/z7ui/report-viewer")
                .setPositiveButton("知道了", null)
                .show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri uri = intent.getData();
        if (uri == null) return;
        try {
            importZip(uri);
            startViewer();
        } catch (Exception e) {
            Log.e(TAG, "intent import", e);
            Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void pickZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_ZIP);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ZIP || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            importZip(data.getData());
            startViewer();
        } catch (Exception e) {
            Log.e(TAG, "import", e);
            Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 仅解压 report/ 下的数据文件；HTML 与 krpano 始终来自内置 assets */
    private void importZip(Uri uri) throws IOException {
        File reportDir = new File(site, "report");
        deleteRecursive(reportDir);
        reportDir.mkdirs();
        ContentResolver cr = getContentResolver();
        try (InputStream raw = cr.openInputStream(uri); ZipInputStream zin = new ZipInputStream(raw)) {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                int idx = name.indexOf("report/");
                if (idx < 0) continue;
                String rel = name.substring(idx + "report/".length());
                if (rel.isEmpty() || e.isDirectory()) continue;
                File out = new File(reportDir, rel);
                out.getParentFile().mkdirs();
                try (OutputStream os = new FileOutputStream(out)) {
                    int n;
                    while ((n = zin.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
        if (!new File(reportDir, "ticket.json").exists()) {
            throw new IOException("ZIP 里未找到 report/ticket.json");
        }
        copyAssets();
    }

    private void copyAssets() throws IOException {
        copyAsset("viewer.html", new File(site, "viewer.html"));
        File kp = new File(site, "krpano");
        kp.mkdirs();
        copyAsset("krpano/tour.js", new File(kp, "tour.js"));
    }

    private void copyAsset(String from, File to) throws IOException {
        try (InputStream in = getAssets().open(from); OutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteRecursive(x);
        f.delete();
    }

    private void startViewer() {
        try {
            copyAssets();
            if (server != null) server.stop();
            server = new LocalHttpServer(site);
            int port = server.start();
            welcome.setVisibility(android.view.View.GONE);
            toolbar.setVisibility(android.view.View.VISIBLE);
            toolbar.bringToFront();
            web.setVisibility(android.view.View.VISIBLE);
            web.loadUrl("http://127.0.0.1:" + port + "/viewer.html");
        } catch (Exception e) {
            Log.e(TAG, "start", e);
            Toast.makeText(this, "启动失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private int versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
            Toast.makeText(this, "无法打开浏览器", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkUpdate() {
        new Thread(() -> {
            String version = "", notes = "", apk = "";
            int code = 0;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(MANIFEST).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(7000);
                if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IllegalStateException();
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONObject app = new JSONObject(sb.toString()).getJSONObject("apps").getJSONObject("reportviewer");
                version = app.optString("version", "");
                code = app.optInt("versionCode", 0);
                notes = app.optString("notes", "");
                apk = app.optString("apk", "");
            } catch (Exception ignored) {
                runOnUiThread(() -> Toast.makeText(this, R.string.update_fail, Toast.LENGTH_SHORT).show());
                return;
            } finally {
                if (conn != null) conn.disconnect();
            }
            final String fv = version, fn = notes, fu = SITE_BASE + apk.replaceFirst("\\.apk$", "");
            final int fc = code;
            runOnUiThread(() -> {
                if (fc <= versionCode()) {
                    Toast.makeText(this, R.string.update_latest, Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(this)
                        .setTitle(getString(R.string.update_new_title, fv))
                        .setMessage(fn)
                        .setPositiveButton(R.string.update_download, (d, w) -> openUrl(fu))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        }, "reportviewer-update").start();
    }

    @Override
    public void onBackPressed() {
        if (web.getVisibility() == android.view.View.VISIBLE) {
            showHome();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (server != null) server.stop();
        super.onDestroy();
    }
}
