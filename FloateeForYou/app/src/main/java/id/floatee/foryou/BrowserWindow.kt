package id.floatee.foryou

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min

/** Browser mini yang melayang, bisa digeser dan diubah ukurannya. */
class BrowserWindow(
    private val ctx: Context,
    private val wm: WindowManager
) {
    private class KeyFrame(ctx: Context, val onBack: () -> Unit) : FrameLayout(ctx) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private val d = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d + 0.5f).toInt()

    private var root: KeyFrame? = null
    private var lp: WindowManager.LayoutParams? = null
    private var web: WebView? = null
    private var urlField: EditText? = null
    private var progress: View? = null
    private var added = false

    val isShown: Boolean get() = added

    fun show() {
        if (root == null) build()
        val r = root ?: return
        if (!added) {
            r.alpha = 0f
            r.scaleX = 0.96f
            r.scaleY = 0.96f
            wm.addView(r, lp)
            added = true
            web?.onResume()
            r.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        }
    }

    fun hide() {
        if (!added) return
        added = false
        hideKeyboard()
        web?.onPause()
        try { wm.removeView(root) } catch (_: Exception) {}
    }

    fun close() {
        hide()
        web?.let {
            it.stopLoading()
            it.destroy()
        }
        web = null
        root = null
        urlField = null
        progress = null
    }

    fun search(text: String) {
        val q = text.replace(Regex("\\s+"), " ").trim().take(400)
        show()
        web?.loadUrl("https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8"))
    }

    fun searchImages(text: String) {
        val q = text.replace(Regex("\\s+"), " ").trim().take(300)
        show()
        web?.loadUrl("https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode(q, "UTF-8"))
    }

    private fun go() {
        val t = urlField?.text?.toString()?.trim().orEmpty()
        if (t.isEmpty()) return
        val url = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
        }
        hideKeyboard()
        web?.loadUrl(url)
    }

    private fun hideKeyboard() {
        val f = urlField ?: return
        try {
            ctx.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        } catch (_: Exception) {
        }
        f.clearFocus()
    }

    private fun backOrHide() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else hide()
    }

    private fun iconButton(kind: GlyphView.Kind, size: Int, click: () -> Unit): View {
        val f = FrameLayout(ctx).apply {
            background = ovalBg(intArrayOf(0x26FFFFFF, 0x26FFFFFF))
            setOnClickListener { click() }
            pressable()
        }
        f.addView(GlyphView(ctx, kind), FrameLayout.LayoutParams(dp(size - 12), dp(size - 12), Gravity.CENTER))
        return f
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun build() {
        val size = U.realSize(ctx)
        val wpx = (size.x * 0.92f).toInt()
        val hpx = (size.y * 0.58f).toInt()
        val params = overlayParams(
            wpx, hpx,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        ).apply {
            x = (size.x - wpx) / 2
            y = (size.y * 0.07f).toInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        lp = params

        val frame = KeyFrame(ctx) { backOrHide() }
        frame.isFocusable = true
        frame.isFocusableInTouchMode = true

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = gradientBg(intArrayOf(0xFF2E1580.toInt(), 0xFF1B0B4B.toInt()), 22f * d)
            roundClip(22f * d)
        }

        /* --- kepala (bisa digeser) --- */
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        header.addView(GlyphView(ctx, GlyphView.Kind.STAR, 0xFFD8C6FF.toInt()),
            LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(6) })
        header.addView(TextView(ctx).apply {
            text = "Floatee for You"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = displayTypeface()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(iconButton(GlyphView.Kind.MINUS, 30) { hide() },
            LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(6) })
        header.addView(iconButton(GlyphView.Kind.CLOSE, 30) { close() },
            LinearLayout.LayoutParams(dp(30), dp(30)))
        col.addView(header, LinearLayout.LayoutParams(-1, dp(42)))

        var sx = 0f
        var sy = 0f
        var ox = 0
        var oy = 0
        header.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    sx = e.rawX; sy = e.rawY; ox = params.x; oy = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val s = U.realSize(ctx)
                    params.x = (ox + (e.rawX - sx)).toInt().coerceIn(0, max(0, s.x - params.width))
                    params.y = (oy + (e.rawY - sy)).toInt().coerceIn(0, max(0, s.y - params.height))
                    if (added) wm.updateViewLayout(frame, params)
                }
            }
            true
        }

        /* --- bilah alamat --- */
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), dp(6))
        }
        bar.addView(iconButton(GlyphView.Kind.BACK, 34) { web?.let { if (it.canGoBack()) it.goBack() } },
            LinearLayout.LayoutParams(dp(34), dp(34)))
        val urlBox = EditText(ctx).apply {
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(0x99FFFFFF.toInt())
            hint = "Cari atau ketik alamat"
            textSize = 13.5f
            setPadding(dp(14), 0, dp(14), 0)
            background = gradientBg(intArrayOf(0x2EFFFFFF, 0x2EFFFFFF), 18f * d)
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    go(); true
                } else false
            }
        }
        urlField = urlBox
        bar.addView(urlBox, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
            leftMargin = dp(8); rightMargin = dp(8)
        })
        bar.addView(iconButton(GlyphView.Kind.RELOAD, 34) { web?.reload() },
            LinearLayout.LayoutParams(dp(34), dp(34)))
        col.addView(bar, LinearLayout.LayoutParams(-1, -2))

        /* --- progres --- */
        val prog = View(ctx).apply {
            setBackgroundColor(Pal.SKY)
            pivotX = 0f
            scaleX = 0f
            visibility = View.GONE
        }
        progress = prog
        col.addView(prog, LinearLayout.LayoutParams(-1, dp(2)))

        /* --- WebView --- */
        val wv = WebView(ctx)
        wv.setBackgroundColor(Color.WHITE)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            userAgentString = userAgentString.replace("; wv", "")
        }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val s = request?.url?.scheme ?: return true
                return s != "http" && s != "https"
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (url != null && !urlBox.hasFocus()) urlBox.setText(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url != null && !urlBox.hasFocus()) urlBox.setText(url)
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                prog.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                prog.scaleX = newProgress / 100f
            }
        }
        web = wv
        col.addView(wv, LinearLayout.LayoutParams(-1, 0, 1f))
        frame.addView(col, FrameLayout.LayoutParams(-1, -1))

        /* --- gagang ubah ukuran (kanan bawah) --- */
        val grip = object : View(ctx) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xAAFFFFFF.toInt()
                strokeWidth = 2f * d
                strokeCap = Paint.Cap.ROUND
            }

            override fun onDraw(c: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                for (i in 1..3) {
                    val o = i * 5f * d
                    c.drawLine(w - 6f * d, h - 6f * d - o, w - 6f * d - o, h - 6f * d, p)
                }
            }
        }
        var gx = 0f
        var gy = 0f
        var w0 = 0
        var h0 = 0
        var ww = 1
        var wh = 1
        grip.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gx = e.rawX; gy = e.rawY; w0 = params.width; h0 = params.height
                    // Selama ditarik, ukuran WebView dibekukan dan hanya diskalakan sebagai pratinjau,
                    // jadi isi halaman tidak terpotong. Ukuran aslinya dipulihkan saat jari dilepas.
                    ww = max(1, wv.width)
                    wh = max(1, wv.height)
                    wv.layoutParams = LinearLayout.LayoutParams(ww, wh)
                    wv.pivotX = 0f
                    wv.pivotY = 0f
                }
                MotionEvent.ACTION_MOVE -> {
                    val s = U.realSize(ctx)
                    params.width = (w0 + (e.rawX - gx)).toInt()
                        .coerceIn(min(dp(240), s.x - params.x), max(dp(240), s.x - params.x))
                    params.height = (h0 + (e.rawY - gy)).toInt()
                        .coerceIn(min(dp(220), s.y - params.y), max(dp(220), s.y - params.y))
                    wv.scaleX = (ww + (params.width - w0)).toFloat() / ww
                    wv.scaleY = (wh + (params.height - h0)).toFloat() / wh
                    if (added) wm.updateViewLayout(frame, params)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    wv.scaleX = 1f
                    wv.scaleY = 1f
                    wv.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
                }
            }
            true
        }
        frame.addView(grip, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END))

        root = frame
        wv.loadUrl("https://www.google.com")
    }
}
