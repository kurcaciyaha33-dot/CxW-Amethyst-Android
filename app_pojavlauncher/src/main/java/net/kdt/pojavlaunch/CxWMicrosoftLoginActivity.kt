package net.kdt.pojavlaunch

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import net.kdt.pojavlaunch.extra.ExtraConstants
import net.kdt.pojavlaunch.extra.ExtraCore

/** Microsoft sign-in surface styled for CxW; the parent launcher performs Xbox/Minecraft auth. */
class CxWMicrosoftLoginActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(25, 25, 25)
        window.navigationBarColor = Color.rgb(25, 25, 25)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(36, 36, 36))
        }
        val heading = TextView(this).apply {
            text = "CxW Launcher  ·  Microsoft sign in"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding((18 * resources.displayMetrics.density).toInt(), (14 * resources.displayMetrics.density).toInt(), 8, (14 * resources.displayMetrics.density).toInt())
        }
        layout.addView(heading)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = intercept(url)

            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                intercept(request.url.toString())

            private fun intercept(url: String): Boolean {
                if (url.startsWith("ms-xal-${BuildConfig.AZURE_CLIENT_ID}")) {
                    ExtraCore.setValue(ExtraConstants.MICROSOFT_LOGIN_TODO, Uri.parse(url))
                    ToastMessage.show(this@CxWMicrosoftLoginActivity, "Microsoft sign-in diteruskan ke CxW Launcher")
                    finish()
                    return true
                }
                if (url.contains("res=cancel", true)) {
                    finish()
                    return true
                }
                return false
            }
        }
        layout.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(layout)

        CookieManager.getInstance().removeAllCookies {
            val clientId = Uri.encode(BuildConfig.AZURE_CLIENT_ID)
            web.loadUrl(
                "https://login.live.com/oauth20_authorize.srf" +
                    "?client_id=$clientId" +
                    "&response_type=code" +
                    "&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL" +
                    "&redirect_url=https%3A%2F%2Flogin.live.com%2Foauth20_desktop.srf"
            )
        }
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.destroy()
        }
        super.onDestroy()
    }

    private object ToastMessage {
        fun show(activity: Activity, message: String) = android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show()
    }
}
