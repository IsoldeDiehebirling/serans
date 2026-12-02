package local.captureprobe;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** 新版 HTML 界面的容器：原样加载 assets/web/app-main-design-v11-native.html。 */
final class WebShell {

    static final String MAIN_PAGE = "file:///android_asset/web/app-main-design-v11-native.html";

    private WebShell() {
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    static WebView create(Context context, Object bridge) {
        WebView view = new WebView(context);
        view.setBackgroundColor(0xfff1f3ed);
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        view.setVerticalScrollBarEnabled(false);
        view.setHorizontalScrollBarEnabled(false);
        view.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setTextZoom(100);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        try {
            settings.setAlgorithmicDarkeningAllowed(false);
        } catch (Throwable ignored) {
            // 老 WebView 没这个开关
        }
        view.setWebViewClient(new WebViewClient());
        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage message) {
                android.util.Log.i("SeransWeb", message.message() + " @" + message.lineNumber());
                return true;
            }
        });
        view.addJavascriptInterface(bridge, "SeransBridge");
        view.loadUrl(MAIN_PAGE);
        return view;
    }
}
