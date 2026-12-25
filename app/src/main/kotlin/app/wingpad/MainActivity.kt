package app.wingpad

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.wingpad.ui.WingPadApp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel(application) } }
    }
    private val askForNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.setLocalNetworkAllowed(mayUseLocalNetwork())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(getColor(R.color.background))
        enableEdgeToEdge(dark, dark)
        setContent { WingPadApp(model, onAllowNetwork = ::requestLocalNetwork) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.settings.map { it.keepScreenOn }.distinctUntilChanged().collect { on ->
                        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                launch {
                    val bars = WindowCompat.getInsetsController(window, window.decorView)
                    bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    model.settings.map { it.fullScreen }.distinctUntilChanged().collect { on ->
                        if (on) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                launch {
                    model.settings.map { it.endpoint != null && !it.demo }.distinctUntilChanged().collect { needed ->
                        if (needed && !mayUseLocalNetwork()) requestLocalNetwork()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        model.setLocalNetworkAllowed(mayUseLocalNetwork())
        model.setForeground(true)
    }

    override fun onStop() {
        model.setForeground(false)
        super.onStop()
    }

    private fun requestLocalNetwork() {
        if (Build.VERSION.SDK_INT >= FIRST_SDK_WITH_PERMISSION) askForNetwork.launch(LOCAL_NETWORK)
    }

    private fun mayUseLocalNetwork(): Boolean = Build.VERSION.SDK_INT < FIRST_SDK_WITH_PERMISSION ||
        checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val FIRST_SDK_WITH_PERMISSION = 37
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
