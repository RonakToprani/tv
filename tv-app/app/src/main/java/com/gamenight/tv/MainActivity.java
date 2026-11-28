package com.gamenight.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.Collections;

/**
 * Full-screen WebView that opens the Game Night hub hosted on the home server.
 * Remote: BACK = previous page (exits from the hub), MENU = change server URL.
 */
public class MainActivity extends Activity {
    private static final String PREFS = "gamenight";
    private static final String KEY_URL = "hub_url";

    private static final String KEY_DPR = "dpr";
    /** Render-resolution cap: the CSS viewport is 960x540 on a 1080p TV, so 1.0 renders games at 960x540 (measured sweet spot). */
    private static final float DEFAULT_DPR = 1.0f;

    /**
     * Injected before any page script. The TV's WebView reports devicePixelRatio 2, so WebGL games
     * render at full 1080p (or more) on a low-end TV chip; capping it lets the TV upscale instead.
     * Backdrop blur is also disabled: it is a large GPU cost on this hardware and only cosmetic.
     * Games can read window.GAMENIGHT_TV to lower other effects.
     */
    private static String perfScript(float cap) {
        return "(function(){try{var cap=" + cap + ";"
            + "Object.defineProperty(window,'devicePixelRatio',{get:function(){return cap;},configurable:true});"
            + "window.GAMENIGHT_TV={lowPower:true,pixelRatio:cap};"
            + "function addStyle(){if(document.getElementById('gn-tv-style'))return;"
            + "var st=document.createElement('style');st.id='gn-tv-style';"
            + "st.textContent='*{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}';"
            + "(document.head||document.documentElement).appendChild(st);}"
            + "if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',addStyle);}else{addStyle();}"
            + "}catch(e){}})();";
    }

    private String perfScript;

    private WebView web;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        // Tuning hook: adb shell am start -n com.gamenight.tv/.MainActivity --ef dpr 1.0  (persists)
        if (getIntent() != null && getIntent().hasExtra(KEY_DPR)) {
            prefs.edit().putFloat(KEY_DPR, getIntent().getFloatExtra(KEY_DPR, DEFAULT_DPR)).apply();
        }
        perfScript = perfScript(prefs.getFloat(KEY_DPR, DEFAULT_DPR));

        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0B14);
        setContentView(web);
        hideSystemUi();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " GameNightTV/1.0");

        WebView.setWebContentsDebuggingEnabled(true); // lets `adb forward` + Chrome DevTools profile games on the TV
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, perfScript, Collections.singleton("*"));
        }

        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false; // keep every link inside the app
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                // Fallback for WebViews without DOCUMENT_START_SCRIPT; harmless when both run.
                view.evaluateJavascript(perfScript, null);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    String url = request.getUrl().toString();
                    view.loadDataWithBaseURL(null,
                        "<body style='background:#0b0b14;color:#fff;font:28px sans-serif;"
                        + "display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;margin:0'>"
                        + "<h1>Can't reach the game server</h1><p>" + url + "</p>"
                        + "<p style='opacity:.7'>Press OK to retry &middot; MENU to change the server address</p>"
                        + "<button autofocus onclick=\"location.href='" + url + "'\" "
                        + "style='font-size:28px;padding:16px 40px'>Retry</button></body>",
                        "text/html", "utf-8", url);
                }
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(hubUrl());
        }
    }

    private String hubUrl() {
        return prefs.getString(KEY_URL, BuildConfig.HUB_URL);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void askForUrl() {
        final EditText input = new EditText(this);
        input.setText(hubUrl());
        input.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this)
            .setTitle("Game server address")
            .setView(input)
            .setPositiveButton("Save", (d, w) -> {
                String u = input.getText().toString().trim();
                if (!u.startsWith("http")) u = "http://" + u;
                prefs.edit().putString(KEY_URL, u).apply();
                web.loadUrl(u);
            })
            .setNeutralButton("Reset", (d, w) -> {
                prefs.edit().remove(KEY_URL).apply();
                web.loadUrl(BuildConfig.HUB_URL);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            askForUrl();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            String current = web.getUrl();
            boolean atHub = current != null && current.replaceAll("/+$", "").equals(hubUrl().replaceAll("/+$", ""));
            if (!atHub && web.canGoBack()) {
                web.goBack();
                return true;
            }
            if (!atHub) {
                web.loadUrl(hubUrl());
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
