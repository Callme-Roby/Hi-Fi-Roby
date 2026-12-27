package app.socle

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.socle.party.Guard
import app.socle.ui.SocleApp

class MainActivity : ComponentActivity(), Pickers {
    internal val model: SocleModel by viewModels()

    private val audioPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { model.filesPicked(it) }
    private val videoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> u?.let(model::clipPicked) }
    private val permissionAsker = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        when {
            ok -> model.refresh()
            // Android ne repose plus la question : il faut passer par ses réglages.
            !couldExplain && !shouldShowRequestPermissionRationale(musicPermission) -> {
                model.say("Autorise « Musique et audio » dans Autorisations")
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
            else -> model.say("Accès refusé. Tu peux aussi ajouter des fichiers un par un")
        }
    }
    private var couldExplain = false
    private val musicPermission get() = (application as SocleApplication).library.permission

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val s = model.state
        setContent {
            val c = LocalConfiguration.current
            val wide = c.screenWidthDp > c.screenHeightDp
            LaunchedEffect(wide, s.locked) { bars(wide, s.locked) }
            LaunchedEffect(s.locked, s.playing) { keepAwake(s.locked || s.playing) }
            SocleApp(s, model, model.covers, model.probe)
        }
    }

    override fun onResume() {
        super.onResume()
        model.activity = this
        Guard.resumed = true
        model.pickers = this
        model.resumed()
    }

    override fun onPause() {
        Guard.resumed = false
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        Guard.focused = hasFocus
    }

    override fun onStop() {
        model.saveQueue()
        super.onStop()
    }

    override fun onDestroy() {
        if (model.activity === this) { model.activity = null; model.pickers = null }
        super.onDestroy()
    }

    /** Couché, le téléphone est posé : pas de barre d'état. Pendant la soirée, plus aucune barre. */
    private fun bars(wide: Boolean, locked: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val all = WindowInsetsCompat.Type.systemBars()
        show(all)
        if (locked) hide(all) else if (wide) hide(WindowInsetsCompat.Type.statusBars())
    }

    private fun keepAwake(on: Boolean) =
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    /** Pendant la soirée, la touche volume + s'arrête au maximum choisi. */
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        val s = model.state
        if (code == KeyEvent.KEYCODE_VOLUME_UP && s.locked && s.volume >= s.settings.maxVolume) return true
        return super.onKeyDown(code, event)
    }

    override fun audio() = audioPicker.launch(arrayOf("audio/*"))
    override fun video() = videoPicker.launch(arrayOf("video/*"))
    override fun permission() {
        couldExplain = shouldShowRequestPermissionRationale(musicPermission)
        permissionAsker.launch(musicPermission)
    }
}
