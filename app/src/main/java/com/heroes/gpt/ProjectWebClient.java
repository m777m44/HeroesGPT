package com.heroes.gpt;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/** Serves only the current in-memory text project on a reserved, non-routable origin. */
final class ProjectWebClient extends WebViewClient {
    static final String HOST = "heroes-preview.invalid";
    private final ProjectWebPreview project;
    ProjectWebClient(ProjectWebPreview project) { this.project = project; }

    static String url(String path) {
        Uri.Builder url = new Uri.Builder().scheme("https").authority(HOST);
        for (String part : path.split("/")) url.appendPath(part);
        return url.build().toString();
    }

    @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        if (!"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost())) return null;
        String path = uri.getPath();
        path = path != null && path.startsWith("/") ? path.substring(1) : "";
        String body = "GET".equals(request.getMethod()) ? project.content(path) : null;
        if (body == null) return new WebResourceResponse("text/plain", "UTF-8", 404,
                "Not Found", Collections.emptyMap(),
                new ByteArrayInputStream("Project file not found".getBytes(StandardCharsets.UTF_8)));
        return new WebResourceResponse(ProjectWebPreview.mime(path), "UTF-8",
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }
}
