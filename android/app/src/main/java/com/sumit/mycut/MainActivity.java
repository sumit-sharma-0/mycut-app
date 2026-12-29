package com.sumit.mycut;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * MyCut test app: single-Activity WebView wrapper around the bundled editor.
 * Editor is served from app assets over a fake https origin so that
 * IndexedDB/localStorage, getUserMedia and CORS fetches (GitHub store)
 * behave like a secure web origin.
 */
public class MainActivity extends Activity {

    private static final String TAG = "MyCut";
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final String START_URL =
            "https://" + ASSET_HOST + "/assets/www/index.html";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_WEB_PERMISSION = 1002;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingPermissionRequest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(0xFF050506);
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowContentAccess(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " MyCutApp/1.0-test");

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.addJavascriptInterface(new SaveBridge(), "MyCutNative");
        webView.setWebViewClient(new AssetWebViewClient());
        webView.setWebChromeClient(new EditorChromeClient());
        webView.setDownloadListener(new HttpDownloadListener());

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /* ---------------- asset serving ---------------- */

    private class AssetWebViewClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (ASSET_HOST.equals(url.getHost())) {
                String path = url.getPath();
                if (path != null && path.startsWith("/assets/")) {
                    String assetPath = path.substring("/assets/".length());
                    try {
                        InputStream in = getAssets().open(assetPath);
                        return new WebResourceResponse(
                                mimeFor(assetPath), "utf-8", 200, "OK", null, in);
                    } catch (IOException e) {
                        // Removed bundled fallbacks (assets/{filters,...}/catalog.json)
                        // land here: answer 404 so the page's honest error handling runs.
                        String body = "Not found: " + assetPath;
                        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                                null, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
                    }
                }
            }
            return null; // real network (GitHub store, AI model, ...)
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            String scheme = url.getScheme();
            if ("https".equals(scheme) || "http".equals(scheme)) {
                if (ASSET_HOST.equals(url.getHost())) return false;
                // External links open in the browser, editor stays put.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, url));
                } catch (Exception e) {
                    Log.w(TAG, "No browser for " + url, e);
                }
                return true;
            }
            return false;
        }
    }

    private static String mimeFor(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".html")) return "text/html";
        if (lower.endsWith(".js")) return "text/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".txt") || lower.endsWith(".srt")) return "text/plain";
        String ext = MimeTypeMap.getFileExtensionFromUrl(path);
        String mime = ext != null
                ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase())
                : null;
        return mime != null ? mime : "application/octet-stream";
    }

    /* ---------------- chrome: file chooser, permissions, dialogs ---------------- */

    private class EditorChromeClient extends WebChromeClient {

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
            }
            filePathCallback = callback;

            List<String> mimeTypes = new ArrayList<>();
            String[] accepts = params.getAcceptTypes();
            if (accepts != null) {
                for (String accept : accepts) {
                    if (accept == null) continue;
                    for (String part : accept.split(",")) {
                        String t = part.trim().toLowerCase();
                        if (t.isEmpty()) continue;
                        if (t.startsWith(".")) {
                            String mime = MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(t.substring(1));
                            if (mime != null) mimeTypes.add(mime);
                        } else {
                            mimeTypes.add(t);
                        }
                    }
                }
            }

            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            if (mimeTypes.isEmpty() || mimeTypes.contains("*/*")) {
                intent.setType("*/*");
            } else if (mimeTypes.size() == 1) {
                intent.setType(mimeTypes.get(0));
            } else {
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,
                        mimeTypes.toArray(new String[0]));
            }
            if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }

            try {
                startActivityForResult(intent, REQ_FILE_CHOOSER);
            } catch (Exception e) {
                Log.e(TAG, "File chooser failed", e);
                filePathCallback = null;
                callback.onReceiveValue(null);
                toast("File picker nahi khula");
            }
            return true;
        }

        @Override
        public void onPermissionRequest(final PermissionRequest request) {
            runOnUiThread(() -> {
                List<String> needed = new ArrayList<>();
                for (String resource : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                            && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                    != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.RECORD_AUDIO);
                    }
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)
                            && checkSelfPermission(Manifest.permission.CAMERA)
                                    != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.CAMERA);
                    }
                }
                if (needed.isEmpty()) {
                    request.grant(request.getResources());
                } else {
                    pendingPermissionRequest = request;
                    requestPermissions(needed.toArray(new String[0]), REQ_WEB_PERMISSION);
                }
            });
        }

        @Override
        public void onPermissionRequestCanceled(PermissionRequest request) {
            if (pendingPermissionRequest == request) pendingPermissionRequest = null;
        }

        @Override
        public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setPositiveButton("OK", (d, w) -> result.confirm())
                    .setOnCancelListener(d -> result.cancel())
                    .show();
            return true;
        }

        @Override
        public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setPositiveButton("OK", (d, w) -> result.confirm())
                    .setNegativeButton("Cancel", (d, w) -> result.cancel())
                    .setOnCancelListener(d -> result.cancel())
                    .show();
            return true;
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage msg) {
            Log.d(TAG + "-JS", msg.message() + " (" + msg.sourceId() + ":" + msg.lineNumber() + ")");
            return true;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER || filePathCallback == null) return;
        Uri[] results = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null && clip.getItemCount() > 0) {
                results = new Uri[clip.getItemCount()];
                for (int i = 0; i < clip.getItemCount(); i++) {
                    results[i] = clip.getItemAt(i).getUri();
                    takeReadPermission(results[i]);
                }
            } else if (data.getData() != null) {
                results = new Uri[]{data.getData()};
                takeReadPermission(results[0]);
            }
        }
        filePathCallback.onReceiveValue(results);
        filePathCallback = null;
    }

    private void takeReadPermission(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            // Not all providers grant persistable permission; session grant is enough.
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_WEB_PERMISSION || pendingPermissionRequest == null) return;
        boolean allGranted = grantResults.length > 0;
        for (int r : grantResults) {
            if (r != PackageManager.PERMISSION_GRANTED) allGranted = false;
        }
        if (allGranted) {
            pendingPermissionRequest.grant(pendingPermissionRequest.getResources());
        } else {
            pendingPermissionRequest.deny();
            toast("Permission nahi mili — mic/camera band rahega");
        }
        pendingPermissionRequest = null;
    }

    /* ---------------- http(s) download fallback ---------------- */

    private class HttpDownloadListener implements DownloadListener {
        @Override
        public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                    String mimeType, long contentLength) {
            try {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setMimeType(mimeType);
                req.setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, "MyCut-download");
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (dm != null) {
                    dm.enqueue(req);
                    toast("Download shuru ho gaya");
                    return;
                }
            } catch (Exception e) {
                Log.e(TAG, "DownloadManager failed", e);
            }
            toast("Download nahi ho paya");
        }
    }

    /* ---------------- export save bridge (blob: downloads) ---------------- */

    public class SaveBridge {
        private File tempFile;
        private FileOutputStream tempOut;
        private String fileName;
        private String mimeType;

        @JavascriptInterface
        public synchronized void saveStart(String name, String mime) {
            try {
                closeTempQuietly();
                fileName = sanitize(name);
                mimeType = (mime == null || mime.isEmpty())
                        ? mimeFor(fileName) : mime;
                File dir = new File(getCacheDir(), "exports");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                tempFile = new File(dir, fileName + ".part");
                tempOut = new FileOutputStream(tempFile, false);
            } catch (Exception e) {
                Log.e(TAG, "saveStart failed", e);
                toast("Save shuru nahi ho paya: " + e.getMessage());
            }
        }

        @JavascriptInterface
        public synchronized void saveChunk(String base64) {
            if (tempOut == null || base64 == null) return;
            try {
                tempOut.write(Base64.decode(base64, Base64.DEFAULT));
            } catch (Exception e) {
                Log.e(TAG, "saveChunk failed", e);
            }
        }

        @JavascriptInterface
        public synchronized void saveFinish() {
            try {
                if (tempOut != null) {
                    tempOut.flush();
                    tempOut.close();
                    tempOut = null;
                }
                if (tempFile == null || !tempFile.exists() || tempFile.length() == 0) {
                    toast("Save nahi hua — file khaali hai");
                    return;
                }
                String where = saveToMediaStore(tempFile, fileName, mimeType);
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                tempFile = null;
                toast("Save ho gaya: " + where + "/" + fileName);
                notifyPage(true, fileName);
            } catch (Exception e) {
                Log.e(TAG, "saveFinish failed", e);
                toast("Save nahi ho paya: " + e.getMessage());
                notifyPage(false, fileName);
            }
        }

        @JavascriptInterface
        public synchronized void saveAbort() {
            closeTempQuietly();
            if (tempFile != null) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
                tempFile = null;
            }
        }

        private void closeTempQuietly() {
            if (tempOut != null) {
                try { tempOut.close(); } catch (IOException ignored) {}
                tempOut = null;
            }
        }

        private String sanitize(String name) {
            String n = (name == null || name.trim().isEmpty()) ? "mycut-export" : name.trim();
            n = n.replaceAll("[\\\\/:*?\"<>|]", "_");
            return n;
        }

        private String saveToMediaStore(File src, String name, String mime) throws IOException {
            Uri collection;
            String relativePath;
            boolean pending = true;
            if (mime.startsWith("video/")) {
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                relativePath = Environment.DIRECTORY_MOVIES + "/MyCut";
            } else if (mime.startsWith("image/")) {
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                relativePath = Environment.DIRECTORY_PICTURES + "/MyCut";
            } else if (mime.startsWith("audio/")) {
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                relativePath = Environment.DIRECTORY_MUSIC + "/MyCut";
            } else {
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                relativePath = Environment.DIRECTORY_DOWNLOADS + "/MyCut";
                pending = false;
            }

            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
            if (pending) values.put(MediaStore.MediaColumns.IS_PENDING, 1);

            Uri item = getContentResolver().insert(collection, values);
            if (item == null) throw new IOException("MediaStore insert failed");
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = getContentResolver().openOutputStream(item)) {
                if (out == null) throw new IOException("MediaStore stream null");
                byte[] buf = new byte[64 * 1024];
                int read;
                while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
            }
            if (pending) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(item, done, null, null);
            }
            return relativePath;
        }

        private void notifyPage(boolean ok, String name) {
            runOnUiThread(() -> {
                if (webView != null) {
                    String js = "window.__mycutSaveDone&&window.__mycutSaveDone("
                            + ok + "," + org.json.JSONObject.quote(name == null ? "" : name) + ")";
                    webView.evaluateJavascript(js, null);
                }
            });
        }
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }
}
