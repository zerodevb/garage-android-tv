package com.thegaragedevs.player;

import android.content.res.AssetManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.Collections;

import javax.net.ssl.SSLException;

/** Serves the app's pages from inside the app, and downloads playlists and guides for them (/proxy?url=). */
final class Web extends WebViewClient {
    // A made-up address that is never looked up. It is http so that http logos and playlists are allowed.
    static final String HOST = "garageplayer.invalid", HOME = "http://" + HOST + "/";
    private final AssetManager assets;
    Web(AssetManager a) { assets = a; }

    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !HOST.equals(r.getUrl().getHost()); }

    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        if (!HOST.equals(r.getUrl().getHost())) return null;
        String path = r.getUrl().getPath();
        if ("/proxy".equals(path)) return download(r.getUrl().getQueryParameter("url"), r.getUrl().getQueryParameter("ua"));
        try {
            String type = path.endsWith(".js") ? "text/javascript" : path.endsWith(".css") ? "text/css" : "text/html";
            return new WebResourceResponse(type, "utf-8", assets.open("web" + path));
        } catch (IOException e) { return reply(404, "Not found", new ByteArrayInputStream(new byte[0])); }
    }

    private static WebResourceResponse reply(int code, String reason, InputStream in) {
        return new WebResourceResponse("application/octet-stream", null, code, reason, Collections.singletonMap("Cache-Control", "no-store"), in);
    }
    private static WebResourceResponse fail(int code, String why) {
        return reply(code, "Failed", new ByteArrayInputStream(("{\"error\":" + JSONObject.quote(why) + "}").getBytes()));
    }
    private static WebResourceResponse download(String address, String ua) {
        try {
            for (int hop = 0; hop < 6; hop++) {
                URL u = new URL(address);
                if (!u.getProtocol().equals("http") && !u.getProtocol().equals("https")) return fail(400, "Only http and https addresses work");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(false);   // Java does not follow http to https by itself
                c.setRequestProperty("User-Agent", ua == null || ua.isEmpty() ? Video.AGENT : ua);
                int code = c.getResponseCode();
                String to = c.getHeaderField("Location");
                if (code >= 300 && code < 400 && to != null) { address = new URL(u, to).toString(); c.disconnect(); continue; }
                if (code >= 400) { c.disconnect(); return fail(code, ""); }
                return reply(200, "OK", c.getInputStream());
            }
            return fail(502, "Too many redirects");
        } catch (UnknownHostException e) { return fail(502, "ENOTFOUND");
        } catch (ConnectException e) { return fail(502, "ECONNREFUSED");
        } catch (SocketTimeoutException e) { return fail(504, "");
        } catch (SSLException e) { return fail(502, "EPROTO");
        } catch (Exception e) { return fail(502, String.valueOf(e.getMessage())); }
    }
}
