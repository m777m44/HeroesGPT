package com.heroes.gpt;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Titan's original compiled web interface (dark-ps/Titan), powered by the native Android adapter. */
public class TitanActivity extends Activity {
    private static final int FILE_CHOOSER = 4317;
    private static final int REQ_AUDIO = 4318;

    private WebView web;
    private ProgressBar progress;
    private TitanServer server;
    private String base;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingAudioPermission;
    private final DownloadBridge downloads = new DownloadBridge();

    /** Receives app-generated Blob/data downloads in chunked, memory-safe pieces plus theme/exit cues. */
    private final class DownloadBridge {
        private final Map<String, PendingDownload> open = new ConcurrentHashMap<>();

        private final class PendingDownload {
            final OutputStream out;
            final Uri uri;
            final File file;
            PendingDownload(OutputStream out, Uri uri, File file) {
                this.out = out; this.uri = uri; this.file = file;
            }
        }

        @JavascriptInterface
        public String begin(String requestedName) {
            String name = new File(requestedName == null ? "" : requestedName).getName()
                    .replaceAll("[^A-Za-z0-9_. \\-\\u0600-\\u06FF]+", "_");
            if (name.trim().isEmpty()) name = "titan-download.bin";
            String id = UUID.randomUUID().toString();
            try {
                PendingDownload pending;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS + "/HeroesGPT");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) throw new IllegalStateException("Downloads is unavailable");
                    pending = new PendingDownload(getContentResolver().openOutputStream(uri), uri, null);
                } else {
                    File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                            "HeroesGPT");
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, name);
                    int n = 1;
                    while (file.exists()) {
                        int dot = name.lastIndexOf('.');
                        String stem = dot > 0 ? name.substring(0, dot) : name;
                        String ext = dot > 0 ? name.substring(dot) : "";
                        file = new File(dir, stem + "-" + (n++) + ext);
                    }
                    pending = new PendingDownload(new FileOutputStream(file), null, file);
                }
                open.put(id, pending);
                return id;
            } catch (Exception e) {
                message("Download failed: " + e.getMessage());
                return "";
            }
        }

        @JavascriptInterface
        public void append(String id, String base64) {
            PendingDownload p = open.get(id);
            if (p == null) return;
            try {
                byte[] data = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
                p.out.write(data);
            } catch (Exception e) {
                message("Download failed: " + e.getMessage());
            }
        }

        @JavascriptInterface
        public void finish(String id, String requestedName) {
            PendingDownload p = open.remove(id);
            if (p == null) return;
            try {
                p.out.flush();
                p.out.close();
                if (Build.VERSION.SDK_INT >= 29 && p.uri != null) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(p.uri, values, null, null);
                    message("Saved to Downloads/HeroesGPT/" + (requestedName == null ? "" : requestedName));
                } else if (p.file != null) {
                    message("Saved: " + p.file.getAbsolutePath());
                }
            } catch (Exception e) {
                message("Download failed: " + e.getMessage());
            }
        }

        @JavascriptInterface
        public void setTheme(boolean dark) {
            runOnUiThread(() -> applySystemBarColors(dark));
        }

        @JavascriptInterface
        public void exitToConsole() {
            runOnUiThread(TitanActivity.this::finish);
        }

        @JavascriptInterface
        public void message(String text) {
            runOnUiThread(() -> Toast.makeText(TitanActivity.this,
                    text == null ? "" : text, Toast.LENGTH_LONG).show());
        }

        void closeAll() {
            for (PendingDownload p : open.values()) {
                try { p.out.close(); } catch (Exception ignored) { }
            }
            open.clear();
        }
    }

    private void applySystemBarColors(boolean dark) {
        try {
            Window w = getWindow();
            if (w == null) return;
            int bg = dark ? 0xFF0B0D10 : 0xFFF7F7F8;
            w.setStatusBarColor(bg);
            w.setNavigationBarColor(bg);
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        } catch (Exception ignored) { }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applySystemBarColors(true);
        try {
            TitanStore.init(this);
            server = TitanServer.get(this);
            server.start();
            base = server.baseUrl();

            FrameLayout root = new FrameLayout(this);
            root.setBackgroundColor(0xFF0B0D10);
            web = new WebView(this);
            web.setBackgroundColor(0xFF0B0D10);
            root.addView(web, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 5);
            root.addView(progress, pp);
            setContentView(root);

            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setDatabaseEnabled(true);
            s.setLoadWithOverviewMode(true);
            s.setUseWideViewPort(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            s.setBuiltInZoomControls(false);
            s.setDisplayZoomControls(false);
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
            web.addJavascriptInterface(downloads, "TitanNative");
            WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags
                    & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);

            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    progress.setProgress(newProgress);
                    progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                }

                @Override
                public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                 FileChooserParams params) {
                    if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                    filePathCallback = callback;
                    try {
                        Intent intent = params.createIntent();
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        }
                        String[] accepted = params.getAcceptTypes();
                        java.util.List<String> mime = new java.util.ArrayList<>();
                        for (String type : accepted) {
                            if (type != null && type.contains("/") && !type.equals("*/*"))
                                mime.add(type.trim());
                        }
                        if (mime.size() > 1) {
                            intent.setType("*/*");
                            intent.putExtra(Intent.EXTRA_MIME_TYPES, mime.toArray(new String[0]));
                        }
                        startActivityForResult(intent, FILE_CHOOSER);
                        return true;
                    } catch (Exception e) {
                        filePathCallback = null;
                        callback.onReceiveValue(null);
                        Toast.makeText(TitanActivity.this,
                                "No file picker is available", Toast.LENGTH_SHORT).show();
                        return false;
                    }
                }

                @Override
                public void onPermissionRequest(PermissionRequest request) {
                    runOnUiThread(() -> {
                        try {
                            boolean wantsAudio = false;
                            for (String resource : request.getResources()) {
                                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                                    wantsAudio = true;
                                    break;
                                }
                            }
                            if (!wantsAudio) {
                                request.deny();
                                return;
                            }
                            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                    == PackageManager.PERMISSION_GRANTED) {
                                request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                            } else {
                                if (pendingAudioPermission != null) {
                                    try { pendingAudioPermission.deny(); } catch (Exception ignored) { }
                                }
                                pendingAudioPermission = request;
                                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
                            }
                        } catch (Exception e) {
                            request.deny();
                        }
                    });
                }
            });
            web.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    String url = request.getUrl().toString();
                    if (url.startsWith(base)) return false;
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Exception ignored) { }
                    return true;
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    view.evaluateJavascript(NATIVE_HOOK_JS, null);
                    view.evaluateJavascript(TitanWebHelper.buildSyncScript(TitanActivity.this), null);
                }

                @Override
                public void onReceivedError(WebView view, int code, String description, String failingUrl) {
                    if (failingUrl != null && failingUrl.startsWith(base)) {
                        Toast.makeText(TitanActivity.this,
                                "HEROESGPT Studio is loading. " + description, Toast.LENGTH_SHORT).show();
                    }
                }
            });
            web.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
                String name = URLUtil.guessFileName(url, contentDisposition, mimetype);
                if (url != null && url.startsWith("blob:")) {
                    String js = "window.__titanSaveBlob && window.__titanSaveBlob("
                            + quoteJs(url) + "," + quoteJs(name) + ")";
                    web.evaluateJavascript(js, null);
                } else if (url != null && url.startsWith("data:")) {
                    saveDataUrl(url, name);
                } else if (url != null && url.startsWith(base)) {
                    String js = "window.__titanSaveUrl && window.__titanSaveUrl("
                            + quoteJs(url) + "," + quoteJs(name) + ")";
                    web.evaluateJavascript(js, null);
                } else if (url != null) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Exception e) {
                        Toast.makeText(this, "Cannot open this download", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            web.loadUrl(server.url());
        } catch (Throwable t) {
            CrashCatcher.showErrorScreen(this, t);
        }
    }

    private void saveDataUrl(String dataUrl, String name) {
        new Thread(() -> {
            try {
                int comma = dataUrl.indexOf(',');
                if (comma < 0) return;
                String meta = dataUrl.substring(5, comma);
                String payload = dataUrl.substring(comma + 1);
                String id = downloads.begin(name);
                if (id.isEmpty()) return;
                String b64 = meta.contains(";base64")
                        ? payload
                        : android.util.Base64.encodeToString(
                                Uri.decode(payload).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                android.util.Base64.NO_WRAP);
                downloads.append(id, b64);
                downloads.finish(id, name);
            } catch (Exception e) {
                downloads.message("Download failed: " + e.getMessage());
            }
        }).start();
    }

    private static String quoteJs(String value) {
        return "'" + (value == null ? "" : value.replace("\\", "\\\\")
                .replace("'", "\\'").replace("\n", "\\n").replace("\r", "")) + "'";
    }

    private static final String NATIVE_HOOK_JS = "(function(){if(window.__titanDlHook)return;"
            + "window.__titanDlHook=true;const orig=URL.createObjectURL.bind(URL);"
            + "window.__titanBlobs=new Map();"
            + "URL.createObjectURL=function(obj){const url=orig(obj);"
            + "try{window.__titanBlobs.set(url,obj)}catch(e){}return url};"
            + "async function writeBlob(blob,name){"
            + "const id=TitanNative.begin(name);if(!id)return;"
            + "const chunk=1024*1024;"
            + "for(let off=0;off<blob.size;off+=chunk){"
            + "const part=blob.slice(off,Math.min(blob.size,off+chunk));"
            + "const data=await new Promise((resolve,reject)=>{const r=new FileReader();"
            + "r.onerror=()=>reject(r.error);r.onload=()=>resolve(String(r.result).split(',')[1]||'');"
            + "r.readAsDataURL(part)});TitanNative.append(id,data)}"
            + "TitanNative.finish(id,name)}"
            + "window.__titanSaveBlob=async function(url,name){try{"
            + "const blob=window.__titanBlobs.get(url);if(!blob){"
            + "TitanNative.message('Download is no longer available');return}"
            + "await writeBlob(blob,name)"
            + "}catch(e){TitanNative.message('Download failed: '+e)}};"
            + "window.__titanSaveUrl=async function(url,name){try{"
            + "const res=await fetch(url);if(!res.ok)throw new Error('HTTP '+res.status);"
            + "await writeBlob(await res.blob(),name)"
            + "}catch(e){TitanNative.message('Download failed: '+e)}};"
            + "function syncTheme(){try{"
            + "const el=document.documentElement;"
            + "const t=el.getAttribute('data-theme')||el.dataset.theme||'';"
            + "const dark=t?t==='dark':!matchMedia('(prefers-color-scheme: light)').matches;"
            + "TitanNative.setTheme(dark)}catch(e){}}"
            + "syncTheme();"
            + "try{new MutationObserver(syncTheme).observe(document.documentElement,"
            + "{attributes:true,attributeFilter:['data-theme','class','style']})}catch(e){}"
            + "})();";

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO && pendingAudioPermission != null) {
            PermissionRequest req = pendingAudioPermission;
            pendingAudioPermission = null;
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            try {
                if (ok) req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else req.deny();
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.evaluateJavascript(TitanWebHelper.buildSyncScript(this), null);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER && filePathCallback != null) {
            filePathCallback.onReceiveValue(
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    private void grantMediaRequest(PermissionRequest request) {
        if (request == null) return;
        try {
            java.util.List<String> grant = new java.util.ArrayList<>();
            for (String resource : request.getResources()) {
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                        && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    grant.add(resource);
                }
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)
                        && checkSelfPermission(android.Manifest.permission.CAMERA)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    grant.add(resource);
                }
            }
            if (grant.isEmpty()) request.deny();
            else request.grant(grant.toArray(new String[0]));
        } catch (Exception e) {
            request.deny();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != MEDIA_PERMISSION) return;
        PermissionRequest request = pendingMediaRequest;
        pendingMediaRequest = null;
        if (request == null) return;
        grantMediaRequest(request);
        for (int result : grantResults) {
            if (result != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Microphone or camera permission was not granted",
                        Toast.LENGTH_SHORT).show());
                break;
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (pendingAudioPermission != null) {
            try { pendingAudioPermission.deny(); } catch (Exception ignored) { }
            pendingAudioPermission = null;
        }
        downloads.closeAll();
        if (web != null) {
            web.stopLoading();
            web.destroy();
        }
        if (isFinishing() && server != null) server.stop();
        super.onDestroy();
    }
}
