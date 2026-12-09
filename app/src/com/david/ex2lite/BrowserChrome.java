package com.david.ex2lite;

import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

final class BrowserChrome extends WebChromeClient {
    private final BrowserHost host;
    BrowserChrome(BrowserHost host) { this.host = host; }

    @Override public void onProgressChanged(WebView v, int p) { host.onProgress(p); }
    @Override public void onShowCustomView(View v, CustomViewCallback cb) { host.onShowCustom(v, cb); }
    @Override public void onHideCustomView() { host.onHideCustom(); }
}
