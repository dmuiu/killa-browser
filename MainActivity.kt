
package ro.killa.browser

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

class MainActivity : Activity() {

    private lateinit var runtime: GeckoRuntime
    private lateinit var session: GeckoSession
    private lateinit var geckoView: GeckoView
    private lateinit var addressBar: EditText
    private lateinit var backButton: Button
    private lateinit var forwardButton: Button

    private var canGoBack = false
    private var canGoForward = false

    private val backgroundColor = Color.rgb(15, 17, 23)
    private val surfaceColor = Color.rgb(29, 32, 42)
    private val textColor = Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor

        runtime = GeckoRuntime.getDefault(this)

        session = GeckoSession()

        session.setNavigationDelegate(
            object : GeckoSession.NavigationDelegate {

                override fun onCanGoBack(
                    session: GeckoSession,
                    canGoBack: Boolean
                ) {
                    this@MainActivity.canGoBack = canGoBack
                    updateNavigationButtons()
                }

                override fun onCanGoForward(
                    session: GeckoSession,
                    canGoForward: Boolean
                ) {
                    this@MainActivity.canGoForward = canGoForward
                    updateNavigationButtons()
                }
            }
        )

        session.open(runtime)

        createInterface()

        geckoView.setSession(session)

        loadPage("https://www.google.com")
    }

    private fun createInterface() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 8)
            setBackgroundColor(backgroundColor)
        }

        val title = TextView(this).apply {
            text = "KILLA BROWSER"
            textSize = 21f
            setTextColor(textColor)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 12)
        }

        header.addView(title)

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        addressBar = EditText(this).apply {
            hint = "Caută sau introdu o adresă"
            setHintTextColor(Color.LTGRAY)
            setTextColor(textColor)
            textSize = 14f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(14, 10, 14, 10)
            setBackgroundColor(surfaceColor)
        }

        addressBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadPage(addressBar.text.toString())
                true
            } else {
                false
            }
        }

        val goButton = createButton("GO") {
            loadPage(addressBar.text.toString())
        }

        addressRow.addView(
            addressBar,
            LinearLayout.LayoutParams(0, 48, 1f)
        )

        addressRow.addView(
            goButton,
            LinearLayout.LayoutParams(58, 48).apply {
                leftMargin = 8
            }
        )

        header.addView(addressRow)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 4)
        }

        backButton = createButton("←") {
            if (canGoBack) session.goBack()
        }

        forwardButton = createButton("→") {
            if (canGoForward) session.goForward()
        }

        controls.addView(backButton)
        controls.addView(forwardButton)

        controls.addView(createButton("↻") {
            session.reload()
        })

        controls.addView(createButton("⌂") {
            loadPage("https://www.google.com")
        })

        header.addView(controls)

        geckoView = GeckoView(this)

        root.addView(
            header,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(
            geckoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)

        updateNavigationButtons()
    }

    private fun createButton(
        label: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 14f
            setTextColor(textColor)
            setBackgroundColor(surfaceColor)
            isAllCaps = false
            setPadding(10, 4, 10, 4)
            setOnClickListener {
                action()
            }
        }
    }

    private fun updateNavigationButtons() {
        if (!::backButton.isInitialized) return
        if (!::forwardButton.isInitialized) return

        backButton.isEnabled = canGoBack
        forwardButton.isEnabled = canGoForward

        backButton.alpha = if (canGoBack) 1f else 0.4f
        forwardButton.alpha = if (canGoForward) 1f else 0.4f
    }

    private fun loadPage(input: String) {
        val value = input.trim()

        if (value.isEmpty()) return

        val url = when {
            value.startsWith("https://") ||
            value.startsWith("http://") -> value

            value.contains(".") && !value.contains(" ") ->
                "https://$value"

            else ->
                "https://www.google.com/search?q=" +
                java.net.URLEncoder.encode(value, "UTF-8")
        }

        addressBar.setText(url)
        session.loadUri(url)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (canGoBack) {
            session.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (::session.isInitialized) {
            session.close()
        }
        super.onDestroy()
    }
}
