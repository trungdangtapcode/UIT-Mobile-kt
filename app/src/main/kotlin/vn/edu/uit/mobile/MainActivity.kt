package vn.edu.uit.mobile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.edit
import androidx.core.os.BundleCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import vn.edu.uit.mobile.auth.UmaSsoLoginController
import vn.edu.uit.mobile.auth.UnifiedSsoLoginController
import vn.edu.uit.mobile.authui.*
import vn.edu.uit.mobile.data.AnnouncementSyncWorker
import vn.edu.uit.mobile.designsystem.*
import vn.edu.uit.mobile.model.Account
import vn.edu.uit.mobile.model.PortalType
import vn.edu.uit.mobile.widgets.*

class MainActivity : ComponentActivity() {
    private val models by lazy { WorkspaceModels(this) }
    private var announcementRoute by mutableStateOf<String?>(null)
    private var widgetRoute by mutableStateOf<WidgetRoute?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLanguage(LanguagePreference.read(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            receiveRoute(intent)
        } else {
            val pending = BundleCompat.getParcelable(savedInstanceState, WIDGET_ROUTE, Intent::class.java)
            widgetRoute = WidgetRoute.read(pending)
            announcementRoute = savedInstanceState.getString(ANNOUNCEMENT_ROUTE)
        }
        enableEdgeToEdge()
        setContent { PhoneApp() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.data?.scheme == "uitmobile-chatgpt") return
        // A warm navigation event must not replace the intent that launched this activity.
        receiveRoute(intent)
    }

    private fun receiveRoute(intent: Intent) {
        widgetRoute = PreviewScheduleAppLink.read(intent, BuildConfig.PREVIEW_APP_LINK_HOST) ?: WidgetRoute.read(intent)
        announcementRoute = if (widgetRoute == null) intent.getStringExtra(AnnouncementSyncWorker.EXTRA_ANNOUNCEMENT) else null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        widgetRoute?.let { outState.putParcelable(WIDGET_ROUTE, it.intent(this)) }
        outState.putString(ANNOUNCEMENT_ROUTE, announcementRoute)
        super.onSaveInstanceState(outState)
    }

    @Composable
    private fun PhoneApp() {
        val preferences = remember { getSharedPreferences("appearance", MODE_PRIVATE) }
        var dark by rememberSaveable { mutableStateOf(preferences.getBoolean("dark", true)) }
        var dynamic by rememberSaveable { mutableStateOf(preferences.getBoolean("dynamic", true)) }
        var showWidgets by rememberSaveable { mutableStateOf(false) }
        val language = remember { LanguagePreference.read(this) }
        val requestNotifications = notificationRequest()
        SideEffect {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
        }
        CompositionLocalProvider(LocalChatGptConnector provides models.studyRepository.chatGpt) {
            UitTheme(dark, dynamic) {
                models.WorkspaceScreen(
                    onUmaLogin = {
                        UmaSsoLoginController(this).launch(onResult = models.uma::connect, onError = ::notifyLoginError)
                    },
                    announcementRoute = announcementRoute,
                    onAnnouncementConsumed = {
                        showWidgets = false
                        announcementRoute = null
                        intent.removeExtra(AnnouncementSyncWorker.EXTRA_ANNOUNCEMENT)
                    },
                    onAnnouncementPermission = requestNotifications,
                    widgetRoute = widgetRoute,
                    onWidgetRouteConsumed = {
                        showWidgets = false
                        widgetRoute = null
                        if (intent.action == Intent.ACTION_VIEW) setIntent(Intent.makeMainActivity(componentName))
                    }
                ) { openProfile ->
                    AccountsScreen(
                        viewModel = models.auth,
                        onLogin = ::login,
                        onReconnect = ::reconnect,
                        onProfile = openProfile,
                        onWidgets = { showWidgets = true },
                        dark = dark,
                        dynamic = dynamic,
                        onDark = {
                            dark = it
                            preferences.edit { putBoolean("dark", it) }
                            WidgetRuntime.requestRender(this)
                        },
                        onDynamic = {
                            dynamic = it
                            preferences.edit { putBoolean("dynamic", it) }
                            WidgetRuntime.requestRender(this)
                        },
                        language = language,
                        onLanguage = {
                            LanguagePreference.write(this, it)
                            WidgetRuntime.requestRender(this)
                            if (Build.VERSION.SDK_INT < 33) recreate()
                        }
                    )
                }
                if (showWidgets) HomeWidgetsDialog { showWidgets = false }
            }
        }
    }

    @Composable
    private fun notificationRequest(): () -> Unit {
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) showMessage(R.string.notifications_denied)
        }
        val request = {
            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        LaunchedEffect(models.auth) {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                models.auth.uiEffect.collect { effect ->
                    when (effect) {
                        AccountEffect.REQUEST_NOTIFICATIONS -> request()
                        AccountEffect.LOAD_FAILED -> showMessage(R.string.account_load_failed)
                        AccountEffect.SAVE_FAILED -> showMessage(R.string.account_save_failed)
                        AccountEffect.REMOVE_FAILED -> showMessage(R.string.account_remove_failed)
                        AccountEffect.REFRESH_FAILED -> showMessage(R.string.account_refresh_failed)
                    }
                }
            }
        }
        return request
    }

    private fun login(base: String) {
        UnifiedSsoLoginController(this).launch(
            base,
            onResult = { models.auth.onIntent(AccountsIntent.Save(it, requestNotifications = true)) },
            onError = ::notifyLoginError
        )
    }

    private fun reconnect(account: Account) {
        if (account.portal == PortalType.MOODLE && account.baseUrl == COURSES_URL) {
            UnifiedSsoLoginController(this).reconnectCourses(
                account,
                onResult = { models.auth.onIntent(AccountsIntent.Save(listOf(it), requestNotifications = false)) },
                onError = ::notifyLoginError
            )
        } else {
            login(if (account.portal == PortalType.MOODLE) account.baseUrl else COURSES_URL)
        }
    }

    private fun notifyLoginError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun showMessage(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val COURSES_URL = "https://courses.uit.edu.vn"
        const val WIDGET_ROUTE = "pending_widget_route"
        const val ANNOUNCEMENT_ROUTE = "announcement_route"
    }
}
