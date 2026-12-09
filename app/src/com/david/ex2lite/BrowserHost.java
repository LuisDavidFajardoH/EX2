package com.david.ex2lite;

import android.view.View;
import android.webkit.WebChromeClient;

/** Lo que el WebViewClient / WebChromeClient necesitan de la pantalla del navegador. */
interface BrowserHost {
    void onUrl(String url);
    void onProgress(int percent);
    void onShowCustom(View v, WebChromeClient.CustomViewCallback cb);
    void onHideCustom();
}
