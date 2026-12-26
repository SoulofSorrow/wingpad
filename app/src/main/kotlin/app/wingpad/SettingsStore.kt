package app.wingpad

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import app.wingpad.core.DEFAULT_PORT
import app.wingpad.core.DeckLayout
import app.wingpad.core.Endpoint
import app.wingpad.core.PanelLayout
import app.wingpad.core.Parsed
import app.wingpad.core.Passphrase
import app.wingpad.core.SplitLayout
import app.wingpad.core.encodeOwnPages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Settings(
    val demo: Boolean = false,
    val endpoint: Endpoint? = null,
    val passphrase: Passphrase? = null,
    val autoPage: Boolean = true,
    val keepScreenOn: Boolean = true,
    val fullScreen: Boolean = false,
    val vibrate: Boolean = true,
    val alertSound: Boolean = true,
    val alertFrame: Boolean = true,
    val banner: Boolean = true,
    /** Leave out the panels that WingView shows on the PC. */
    val shareLayout: Boolean = true,
    val holdMs: Int = 2_000,
    val layout: DeckLayout = DeckLayout.DEFAULT,
    /** Steps by which the buttons are larger than what fits the screen best. */
    val buttonSize: Int = 0,
    val panels: PanelLayout = PanelLayout.DEFAULT,
    val split: SplitLayout = SplitLayout(),
) {
    /** These settings with the arrangement of [other], for taking back an edit. */
    fun arrangedLike(other: Settings): Settings =
        copy(layout = other.layout, buttonSize = other.buttonSize, panels = other.panels, split = other.split)
}

/** Settings on this device. The passphrase is encrypted with a key that never leaves the keystore. */
class SettingsStore(context: Context, private val secrets: SecretBox = KeystoreSecretBox()) {
    private val preferences: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(load())
    val settings: StateFlow<Settings> = mutable.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        mutable.update(change)
        val now = mutable.value
        preferences.edit {
            putBoolean("demo", now.demo)
            putBoolean("autoPage", now.autoPage)
            putBoolean("keepScreenOn", now.keepScreenOn)
            putBoolean("fullScreen", now.fullScreen)
            putBoolean("vibrate", now.vibrate)
            putBoolean("alertSound", now.alertSound)
            putBoolean("alertFrame", now.alertFrame)
            putBoolean("banner", now.banner)
            putBoolean("shareLayout", now.shareLayout)
            putInt("holdMs", now.holdMs)
            putString("layout", now.layout.encode())
            putString("ownPages", encodeOwnPages(now.layout.own))
            putInt("buttonSize", now.buttonSize)
            putString("panels", now.panels.encode())
            putFloat("splitRatio", now.split.ratio)
            putBoolean("deckFirst", now.split.deckFirst)
        }
    }

    /**
     * Saves a connection. [typed] is the passphrase as entered, or null to keep the stored one.
     * Returns false when the passphrase could not be stored; it then lasts until the app closes.
     */
    fun connect(endpoint: Endpoint, passphrase: Passphrase?, typed: String?): Boolean {
        val sealed = typed?.trim()?.takeIf(String::isNotEmpty)?.let(secrets::seal)
        preferences.edit {
            putString("host", endpoint.host)
            putInt("port", endpoint.port)
            if (typed != null) putString("passphrase", sealed)
        }
        update { it.copy(demo = false, endpoint = endpoint, passphrase = if (typed == null) it.passphrase else passphrase) }
        return typed.isNullOrBlank() || sealed != null
    }

    fun forget() {
        preferences.edit { remove("host").remove("port").remove("passphrase") }
        update { it.copy(endpoint = null, passphrase = null) }
    }

    private fun load(): Settings {
        val defaults = Settings()
        val opened = preferences.getString("passphrase", null)?.let(secrets::open)
        return Settings(
            demo = preferences.getBoolean("demo", defaults.demo),
            endpoint = preferences.getString("host", null)?.let { Endpoint(it, preferences.getInt("port", DEFAULT_PORT)) },
            passphrase = opened?.let { (Passphrase.parse(it) as? Parsed.Ok)?.value },
            autoPage = preferences.getBoolean("autoPage", defaults.autoPage),
            keepScreenOn = preferences.getBoolean("keepScreenOn", defaults.keepScreenOn),
            fullScreen = preferences.getBoolean("fullScreen", defaults.fullScreen),
            vibrate = preferences.getBoolean("vibrate", defaults.vibrate),
            alertSound = preferences.getBoolean("alertSound", defaults.alertSound),
            alertFrame = preferences.getBoolean("alertFrame", defaults.alertFrame),
            banner = preferences.getBoolean("banner", defaults.banner),
            shareLayout = preferences.getBoolean("shareLayout", defaults.shareLayout),
            holdMs = preferences.getInt("holdMs", defaults.holdMs).coerceIn(HOLD_RANGE_MS),
            layout = DeckLayout.decode(preferences.getString("layout", null), preferences.getString("ownPages", null)),
            buttonSize = preferences.getInt("buttonSize", defaults.buttonSize),
            panels = PanelLayout.decode(preferences.getString("panels", null)),
            split = SplitLayout(deckFirst = preferences.getBoolean("deckFirst", defaults.split.deckFirst))
                .resized(preferences.getFloat("splitRatio", defaults.split.ratio)),
        )
    }

    companion object {
        val HOLD_RANGE_MS: IntRange = 500..10_000
    }
}

/** Encrypts short texts for storage. Both functions return null on failure. */
interface SecretBox {
    fun seal(text: String): String?
    fun open(sealed: String): String?
}

class KeystoreSecretBox : SecretBox {
    override fun seal(text: String): String? = guarded("encrypt") {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    override fun open(sealed: String): String? = guarded("decrypt") {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private fun guarded(what: String, block: () -> String): String? = try {
        block()
    } catch (error: GeneralSecurityException) {
        Log.w(TAG, "Cannot $what the passphrase", error)
        null
    } catch (error: IllegalArgumentException) {
        Log.w(TAG, "Stored passphrase is damaged", error)
        null
    }

    private companion object {
        const val TAG = "WingPad"
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "passphrase"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
