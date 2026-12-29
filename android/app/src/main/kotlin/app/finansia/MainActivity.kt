package app.finansia

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.finansia.ui.FinansiaTheme
import app.finansia.ui.shell.AppShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Clerk opens the sign-in page from the activity on screen, and only
        // knows about activities that start after it does.
        (application as FinansiaApp).session
        super.onCreate(savedInstanceState)
        setContent {
            FinansiaTheme { AppShell() }
        }
    }
}
