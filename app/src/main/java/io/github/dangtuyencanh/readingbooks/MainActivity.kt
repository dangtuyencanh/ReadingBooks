package io.github.dangtuyencanh.readingbooks

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dagger.hilt.android.AndroidEntryPoint
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPreferencesDataStore
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppPrefs
import io.github.dangtuyencanh.readingbooks.data.local.datastore.AppThemeMode
import io.github.dangtuyencanh.readingbooks.security.BiometricLockManager
import io.github.dangtuyencanh.readingbooks.ui.navigation.ReadingBooksNavHost
import io.github.dangtuyencanh.readingbooks.ui.theme.ReadingBooksTheme
import io.github.dangtuyencanh.readingbooks.utils.LanguageManager
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var appPrefsDataStore: AppPreferencesDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val loadedPrefs by produceState<AppPrefs?>(initialValue = null) {
                appPrefsDataStore.appPrefsFlow.collect { value = it }
            }

            LaunchedEffect(Unit) {
                val persisted = appPrefsDataStore.appPrefsFlow.first()
                val currentAppLocale = LanguageManager.getCurrentAppLocaleCode()
                if (currentAppLocale == null) {
                    LanguageManager.applyLanguage(persisted.languageCode)
                } else if (currentAppLocale != persisted.languageCode) {
                    appPrefsDataStore.setLanguage(currentAppLocale)
                }
            }

            val prefs = loadedPrefs
            val isDark = when (prefs?.themeMode ?: AppThemeMode.SYSTEM) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(prefs?.flagSecureEnabled) {
                if (prefs?.flagSecureEnabled == true) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            var isUnlocked by rememberSaveable { mutableStateOf(false) }
            var isAuthenticating by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, prefs?.biometricLockEnabled) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP &&
                        prefs?.biometricLockEnabled == true &&
                        !isAuthenticating &&
                        !isChangingConfigurations
                    ) {
                        isUnlocked = false
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val needsLock = prefs != null &&
                prefs.biometricLockEnabled &&
                !isUnlocked &&
                BiometricLockManager.canAuthenticate(this)

            LaunchedEffect(needsLock) {
                if (needsLock && !isAuthenticating) {
                    isAuthenticating = true
                    BiometricLockManager.authenticate(
                        activity = this@MainActivity,
                        onSuccess = {
                            isAuthenticating = false
                            authError = null
                            isUnlocked = true
                        },
                        onError = { err ->
                            isAuthenticating = false
                            authError = err
                        },
                    )
                }
            }

            ReadingBooksTheme(
                darkTheme = isDark,
                dynamicColor = true
            ) {
                when {
                    prefs == null -> {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                    needsLock -> {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.biometric_prompt_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = authError ?: stringResource(R.string.biometric_prompt_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Button(
                                    onClick = {
                                        if (!isAuthenticating) {
                                            isAuthenticating = true
                                            BiometricLockManager.authenticate(
                                                activity = this@MainActivity,
                                                onSuccess = {
                                                    isAuthenticating = false
                                                    authError = null
                                                    isUnlocked = true
                                                },
                                                onError = { err ->
                                                    isAuthenticating = false
                                                    authError = err
                                                },
                                            )
                                        }
                                    }
                                ) {
                                    Text(stringResource(R.string.biometric_unlock_button))
                                }
                            }
                        }
                    }
                    else -> {
                        ReadingBooksNavHost()
                    }
                }
            }
        }
    }
}
