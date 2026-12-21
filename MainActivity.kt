
package ro.killa.browser

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import android.graphics.Typeface
import android.net.Uri

import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

class MainActivity : Activity() {

    private lateinit var runtime: GeckoRuntime
    private lateinit var session: GeckoSession
    private lateinit var geckoView: GeckoView
    private lateinit var addressBar: EditText
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(18, 18, 22)
        window.navigationBarColor = Color.rgb(18, 18, 22)

        runtime = GeckoRuntime.getDefault(this)
        session = GeckoSession()
        session.open(runtime)

        createInterface()

        geckoView.setSession(session)
        loadWebsite("https://www.google.com")
    }

    private fun createInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 18, 22))
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 12, 10, 8)
            setBackgroundColor(Color.rgb(28, 28, 34))
        }

        val backButton = createButton("‹")
        backButton.setOnClickListener {
            if (session.isOpen) {
                session.goBack()
            }
        }

        val forwardButton = createButton("›")
        forwardButton.setOnClickListener {
            if (session.isOpen) {
                session.goForward()
            }
        }

        val refreshButton = createButton("↻")
        refreshButton.setOnClickListener {
            if (session.isOpen) {
                session.reload()
            }
        }

        addressBar = EditText(this).apply {
            hint = "Caută sau introdu o adresă"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 14f
            singleLine = true
            setPadding(14, 0, 14, 0)
            setBackgroundColor(Color.rgb(45, 45, 53))
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }

        addressBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadWebsite(addressBar.text.toString())
                true
            } else {
                false
            }
        }

        val goButton = createButton("GO")
        goButton.setOnClickListener {
            loadWebsite(addressBar.text.toString())
        }

        toolbar.addView(backButton)
        toolbar.addView(forwardButton)
        toolbar.addView(refreshButton)

        toolbar.addView(
            addressBar,
            LinearLayout.LayoutParams(0, 46, 1f)
        )

        toolbar.addView(goButton)

        progressBar = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            visibility = android.view.View.GONE
        }

        geckoView = GeckoView(this)

        root.addView(toolbar)
        root.addView(
            progressBar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                3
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
    }

    private fun createButton(label: String): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundColor(Color.TRANSPARENT)
            minWidth = 42
            minimumWidth = 42
            minHeight = 46
            minimumHeight = 46
            isAllCaps = false
        }
    }

    private fun loadWebsite(input: String) {
        val text = input.trim()

        if (text.isEmpty()) {
            Toast.makeText(
                this,
                "Introdu o adresă sau o căutare.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val url = when {
            text.contains(" ") ->
                "https://www.google.com/search?q=${Uri.encode(text)}"

            text.startsWith("http://") ||
                text.startsWith("https://") -> text

            text.contains(".") ->
                "https://$text"

            else ->
                "https://www.google.com/search?q=${Uri.encode(text)}"
        }

        addressBar.setText(url)
        session.loadUri(url)
    }

    override fun onDestroy() {
        if (::session.isInitialized && session.isOpen) {
            session.close()
        }
        super.onDestroy()
    }
}
