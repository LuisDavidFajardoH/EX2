package com.david.ex2lite;

import android.graphics.Bitmap;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

final class BrowserClient extends WebViewClient {
    private final BrowserHost host;
    BrowserClient(BrowserHost host) { this.host = host; }

    @Override public void onPageStarted(WebView v, String url, Bitmap icon) { host.onUrl(url); }

    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        String u = r.getUrl().toString();
        return !(u.startsWith("http://") || u.startsWith("https://")); // bloquea intent:, market:, etc.
    }
}
