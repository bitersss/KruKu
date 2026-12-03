package id.kruku.app.security

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import id.kruku.app.ui.theme.KruKuDimens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App lock (BLUEPRINT §10): biometric is asked ONLY when opening the app,
 * and again only after the inactivity auto-lock fires. Never per screen,
 * never when entering the Main Room.
 */
class AppLockManager(
    private val biometricEnabled: () -> Boolean,
    private val autoLockMinutes: () -> Int
) {
    // Start locked when biometric is on (audit fix): starting unlocked
    // let the app's content flash for one frame before ON_START locked it.
    private val _locked = MutableStateFlow(biometricEnabled())
    val locked: StateFlow<Boolean> = _locked

    private var backgroundedAtMs: Long = 0L
    private var hasUnlockedOnce = false

    /** Called when the activity stops (app sent to background). */
    fun onBackgrounded(nowMs: Long) {
        backgroundedAtMs = nowMs
    }

    /** Called when the activity starts; decides whether this open needs a lock. */
    fun onForegrounded(nowMs: Long) {
        if (!biometricEnabled()) {
            _locked.value = false
            return
        }
        val firstOpen = !hasUnlockedOnce
        val idleTooLong = backgroundedAtMs > 0 &&
            (nowMs - backgroundedAtMs) >= autoLockMinutes() * 60_000L
        if (firstOpen || idleTooLong) _locked.value = true
    }

    fun unlock() {
        _locked.value = false
        hasUnlockedOnce = true
        backgroundedAtMs = 0L
    }
}

/** Launches the system biometric / device-credential prompt. */
object BiometricUnlocker {
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                    onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                    onError(errString.toString())

                override fun onAuthenticationFailed() = Unit // user can retry in the prompt
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka KruKu")
            .setSubtitle("Verifikasi untuk melanjutkan")
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    setDeviceCredentialAllowed(true)
                }
            }
            .build()
        prompt.authenticate(info)
    }
}

/** Full-screen lock shown instead of any app content while locked. */
@Composable
fun LockScreen(onUnlockClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(KruKuDimens.screenMargin),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Outlined.Fingerprint,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                "KruKu terkunci",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = KruKuDimens.space16, bottom = KruKuDimens.space24)
            )
            Button(onClick = onUnlockClick) { Text("Buka") }
        }
    }
}
