package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import uniffi.sonora_ffi.AuthStartChallenge
import uniffi.sonora_ffi.SonoraException
import uniffi.sonora_ffi.YoutubeAccountOption
import uniffi.sonora_ffi.listYoutubeAccounts
import uniffi.sonora_ffi.pollPlexPinAuth
import uniffi.sonora_ffi.pollTidalDeviceAuth
import uniffi.sonora_ffi.saveCookieProviderSession
import uniffi.sonora_ffi.saveYoutubeSession
import uniffi.sonora_ffi.signInJellyfin
import uniffi.sonora_ffi.signInSubsonic
import uniffi.sonora_ffi.startPlexPinAuth
import uniffi.sonora_ffi.cancelSpotifyOauth
import uniffi.sonora_ffi.pollSpotifyOauth
import uniffi.sonora_ffi.startSpotifyOauth
import uniffi.sonora_ffi.startTidalDeviceAuth
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private data class WebCookieSpec(
    val loginUrl: String,
    val landingUrl: String,
    val landingHost: String,
    val userAgent: String? = null,
)

private const val YOUTUBE_CHANNEL_SWITCHER_URL = "https://music.youtube.com/channel_switcher"

private val YOUTUBE_COOKIE_SPEC = WebCookieSpec(
    loginUrl = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F",
    landingUrl = "https://music.youtube.com/",
    landingHost = "music.youtube.com",
    userAgent = null,
)

internal fun clearSonoraWebViewData(webView: WebView? = null, providerSlug: String? = null) {
    runCatching {
        val cm = CookieManager.getInstance()
        if (providerSlug == null) {
            cm.removeAllCookies(null)
        } else {
            val urls = when (providerSlug) {
                "deezer" -> listOf(
                    "https://www.deezer.com/",
                    "https://deezer.com/",
                    "https://connect.deezer.com/",
                    "https://login.deezer.com/",
                )
                "soundcloud" -> listOf(
                    "https://soundcloud.com/",
                    "https://m.soundcloud.com/",
                    "https://secure.soundcloud.com/",
                    "https://api-v2.soundcloud.com/",
                )
                "youtube" -> listOf(
                    "https://music.youtube.com/",
                    "https://www.youtube.com/",
                    "https://youtube.com/",
                    "https://accounts.google.com/",
                    "https://accounts.youtube.com/",
                    "https://myaccount.google.com/",
                    "https://consent.google.com/",
                    "https://google.com/",
                )
                else -> emptyList()
            }
            for (url in urls) {
                val raw = cm.getCookie(url) ?: continue
                val host = Uri.parse(url).host.orEmpty()
                val rootDomain = host.split('.').takeLast(2).joinToString(".")
                for (pair in raw.split(';')) {
                    val name = pair.substringBefore('=').trim()
                    if (name.isEmpty()) continue
                    cm.setCookie(url, "$name=; Max-Age=0; path=/; Secure")
                    if (rootDomain.isNotBlank() && !name.startsWith("__Host-")) {
                        cm.setCookie(url, "$name=; Max-Age=0; path=/; domain=.$rootDomain; Secure")
                    }
                }
            }
        }
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { runCatching { cm.flush() } }
    }
    if (providerSlug == null) {
        runCatching { WebStorage.getInstance().deleteAllData() }
    }
    runCatching {
        webView?.evaluateJavascript("try{localStorage.clear();sessionStorage.clear();}catch(e){}", null)
        webView?.clearCache(true)
        webView?.clearHistory()
        webView?.clearFormData()
    }
}

private fun hasYoutubeProofCookie(cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    return cookieHeader
        .split(';')
        .any { raw ->
            val idx = raw.indexOf('=')
            if (idx <= 0) return@any false
            val name = raw.substring(0, idx).trim()
            val value = raw.substring(idx + 1).trim()
            value.isNotEmpty() && (name == "SAPISID" || name == "__Secure-3PAPISID")
        }
}

private fun hasDeezerArlCookie(cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    return cookieHeader
        .split(';')
        .any { raw ->
            val idx = raw.indexOf('=')
            if (idx <= 0) return@any false
            val name = raw.substring(0, idx).trim()
            val value = raw.substring(idx + 1).trim()
            name == "arl" && value.length >= 32
        }
}

private fun hasSoundCloudOauthCookie(cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    return cookieHeader
        .split(';')
        .any { raw ->
            val idx = raw.indexOf('=')
            if (idx <= 0) return@any false
            val name = raw.substring(0, idx).trim()
            val value = raw.substring(idx + 1).trim()
            name == "oauth_token" && value.length >= 16
        }
}

private suspend fun readYoutubePageContext(webView: WebView?): Pair<UInt, String?> {
    if (webView == null) return 0u to null
    return withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(
                "(function(){try{var c=window.ytcfg;if(!c||typeof c.get!=='function')return '{}';" +
                    "return JSON.stringify({pageId:c.get('DELEGATED_SESSION_ID')||null," +
                    "authuser:c.get('SESSION_INDEX')!=null?String(c.get('SESSION_INDEX')):null});" +
                    "}catch(e){return '{}';}})()",
            ) { raw ->
                var authuser = 0u
                var pageId: String? = null
                runCatching {
                    val decoded = JSONTokener(raw ?: "{}").nextValue()
                    val obj = when (decoded) {
                        is String -> JSONObject(decoded)
                        is JSONObject -> decoded
                        else -> null
                    }
                    if (obj != null) {
                        val rawIdx = obj.optString("authuser", "").trim()
                        authuser = rawIdx.toUIntOrNull() ?: 0u
                        val rawPid = obj.optString("pageId", "").trim()
                        if (rawPid.isNotEmpty() && rawPid != "null") {
                            pageId = rawPid
                        }
                    }
                }
                if (cont.isActive) cont.resume(authuser to pageId)
            }
        }
    }
}

private fun randomSalt(length: Int = 12): String {
    val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) }
    }
}

private fun md5Hex(input: String): String {
    val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

@Composable
internal fun ProviderAuthScreen(
    provider: MusicProviderOption,
    dataDir: String,
    onSuccess: () -> Unit,
    onCancel: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var youtubeDoneEnabled by remember(provider) { mutableStateOf(false) }
    var youtubeDoneAction by remember(provider) { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(onBack = onCancel)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraBg)
            .clickable(enabled = false, onClick = {}),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_left),
                        contentDescription = strings.back,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.providerSignInTitle(provider.displayName),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = SonoraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (provider == MusicProviderOption.YouTubeMusic) {
                    val action = youtubeDoneAction
                    val active = youtubeDoneEnabled && action != null
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (active) SonoraTextPrimary else SonoraMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(enabled = active) { action?.invoke() },
                    ) {
                        Text(
                            text = strings.doneAction,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) SonoraBg else SonoraTextMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            when (provider) {
                MusicProviderOption.YouTubeMusic -> YoutubeWebSignInContent(
                    spec = YOUTUBE_COOKIE_SPEC,
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                    onDoneStateChanged = { enabled, onClick ->
                        youtubeDoneEnabled = enabled
                        youtubeDoneAction = onClick
                    },
                )
                MusicProviderOption.Deezer -> DeezerWebSignInContent(
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.SoundCloud -> SoundCloudWebSignInContent(
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.Spotify,
                MusicProviderOption.Tidal,
                MusicProviderOption.Plex -> ChallengeBrowserSignInContent(
                    provider = provider,
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.Subsonic,
                MusicProviderOption.Jellyfin -> ServerCredentialsContent(
                    provider = provider,
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.Offline -> Unit
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SoundCloudWebSignInContent(
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val scope = rememberCoroutineScope()
    val captured = remember { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var manualMode by remember { mutableStateOf(false) }
    var manualToken by remember { mutableStateOf("") }

    fun findOauthCookies(currentUrl: String? = null, flush: Boolean = false): String? {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        if (flush) runCatching { cm.flush() }
        val root = cm.getCookie("https://soundcloud.com/")
        val mobile = cm.getCookie("https://m.soundcloud.com/")
        val current = currentUrl?.takeIf { it.startsWith("https://") }?.let { cm.getCookie(it) }
        return when {
            hasSoundCloudOauthCookie(root) -> root
            hasSoundCloudOauthCookie(mobile) -> mobile
            hasSoundCloudOauthCookie(current) -> current
            else -> null
        }
    }

    fun submitToken(raw: String) {
        if (isSaving || !captured.compareAndSet(false, true)) return
        isSaving = true
        errorMessage = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                saveCookieProviderSession(dataDir, "soundcloud", raw.trim())
            }
            if (res.ok) {
                clearSonoraWebViewData(webViewRef, "soundcloud")
                onSuccess()
            } else {
                captured.set(false)
                isSaving = false
                errorMessage = res.error ?: "Invalid SoundCloud session"
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(manualMode, isLifecycleStarted) {
        if (manualMode || !isLifecycleStarted) return@LaunchedEffect
        while (isActive && !captured.get()) {
            delay(500L)
            findOauthCookies(webViewRef?.url)?.let { submitToken(it) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val view = webViewRef
            webViewRef = null
            clearSonoraWebViewData(view, "soundcloud")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSaving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
            Text(
                text = strings.providerAuthCapturing,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        } else if (!manualMode && pageProgress in 1..99) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SonoraPopover)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "oauth_token",
                fontSize = 12.sp,
                color = SonoraTextSecondary,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { manualMode = !manualMode },
            ) {
                Text(
                    text = s4.loginConnectCookies,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

        errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                color = SonoraDanger,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        if (manualMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = s5.soundCloudSignInHint,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                )
                OutlinedTextField(
                    value = manualToken,
                    onValueChange = { manualToken = it },
                    label = { Text(s5.soundCloudTokenPlaceholder) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SonoraSurface,
                        unfocusedContainerColor = SonoraSurface,
                        focusedBorderColor = SonoraTextPrimary,
                        unfocusedBorderColor = SonoraBorder,
                        focusedTextColor = SonoraTextPrimary,
                        unfocusedTextColor = SonoraTextPrimary,
                        cursorColor = SonoraTextPrimary,
                        focusedLabelColor = SonoraTextSecondary,
                        unfocusedLabelColor = SonoraTextMuted,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (manualToken.trim().length >= 16 && !isSaving) SonoraTextPrimary else SonoraMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = manualToken.trim().length >= 16 && !isSaving) {
                            val trimmed = manualToken.trim()
                            val payload = if ('=' in trimmed) trimmed else "oauth_token=$trimmed"
                            submitToken(payload)
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isSaving) strings.providerConnectingStatus else strings.providerConnectAction,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (manualToken.trim().length >= 16 && !isSaving) SonoraBg else SonoraTextSecondary,
                        )
                    }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    clearSonoraWebViewData(providerSlug = "soundcloud")
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != "https" && scheme != "http"
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                findOauthCookies(url, flush = true)?.let { submitToken(it) }
                            }
                        }
                        webViewRef = this
                        loadUrl("https://soundcloud.com/signin")
                    }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    view.stopLoading()
                    view.destroy()
                },
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DeezerWebSignInContent(
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val scope = rememberCoroutineScope()
    val captured = remember { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var manualMode by remember { mutableStateOf(false) }
    var manualArl by remember { mutableStateOf("") }

    fun findArlCookies(currentUrl: String? = null, flush: Boolean = false): String? {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        if (flush) runCatching { cm.flush() }
        val root = cm.getCookie("https://www.deezer.com/")
        val current = currentUrl?.takeIf { it.startsWith("https://") }?.let { cm.getCookie(it) }
        return when {
            hasDeezerArlCookie(root) -> root
            hasDeezerArlCookie(current) -> current
            else -> null
        }
    }

    fun submitArl(raw: String) {
        if (isSaving || !captured.compareAndSet(false, true)) return
        isSaving = true
        errorMessage = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                saveCookieProviderSession(dataDir, "deezer", raw.trim())
            }
            if (res.ok) {
                clearSonoraWebViewData(webViewRef, "deezer")
                onSuccess()
            } else {
                captured.set(false)
                isSaving = false
                errorMessage = res.error ?: "Invalid Deezer arl"
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(manualMode, isLifecycleStarted) {
        if (manualMode || !isLifecycleStarted) return@LaunchedEffect
        while (isActive && !captured.get()) {
            delay(500L)
            findArlCookies(webViewRef?.url)?.let { submitArl(it) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val view = webViewRef
            webViewRef = null
            clearSonoraWebViewData(view, "deezer")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSaving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
            Text(
                text = strings.providerAuthCapturing,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        } else if (!manualMode && pageProgress in 1..99) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SonoraPopover)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "arl",
                fontSize = 12.sp,
                color = SonoraTextSecondary,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { manualMode = !manualMode },
            ) {
                Text(
                    text = s4.loginConnectCookies,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

        errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                color = SonoraDanger,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        if (manualMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = manualArl,
                    onValueChange = { manualArl = it },
                    label = { Text(s4.loginCookieNamedHint) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SonoraSurface,
                        unfocusedContainerColor = SonoraSurface,
                        focusedBorderColor = SonoraTextPrimary,
                        unfocusedBorderColor = SonoraBorder,
                        focusedTextColor = SonoraTextPrimary,
                        unfocusedTextColor = SonoraTextPrimary,
                        cursorColor = SonoraTextPrimary,
                        focusedLabelColor = SonoraTextSecondary,
                        unfocusedLabelColor = SonoraTextMuted,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (manualArl.trim().length >= 32 && !isSaving) SonoraTextPrimary else SonoraMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = manualArl.trim().length >= 32 && !isSaving) {
                            submitArl("arl=${manualArl.trim()}")
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = s4.loginCookieSubmit,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (manualArl.trim().length >= 32 && !isSaving) SonoraBg else SonoraTextSecondary,
                        )
                    }
                }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    clearSonoraWebViewData(providerSlug = "deezer")
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != "https" && scheme != "http"
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                findArlCookies(url, flush = true)?.let { submitArl(it) }
                            }
                        }
                        webViewRef = this
                        loadUrl("https://www.deezer.com/login")
                    }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    view.stopLoading()
                    view.destroy()
                },
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YoutubeWebSignInContent(
    spec: WebCookieSpec,
    dataDir: String,
    onSuccess: () -> Unit,
    onDoneStateChanged: (Boolean, (() -> Unit)?) -> Unit = { _, _ -> },
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val captured = remember { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retriedLanding by remember { mutableStateOf(false) }
    var hasSignedInCookies by remember { mutableStateOf(false) }
    var youtubeChannelChoices by remember { mutableStateOf<List<YoutubeAccountOption>?>(null) }
    var pendingYoutubeCookies by remember { mutableStateOf<String?>(null) }

    fun findProofCookies(currentUrl: String? = null, flush: Boolean = false): String? {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        if (flush) runCatching { cm.flush() }
        val landingCookies = cm.getCookie(spec.landingUrl)
        val urlCookies = currentUrl?.takeIf { it.startsWith("https://") }?.let { cm.getCookie(it) }
        val youtubeRootCookies = cm.getCookie("https://www.youtube.com/")
        return when {
            hasYoutubeProofCookie(landingCookies) -> landingCookies
            hasYoutubeProofCookie(urlCookies) -> urlCookies
            hasYoutubeProofCookie(youtubeRootCookies) -> youtubeRootCookies
            else -> null
        }
    }

    fun saveYoutubeChoice(
        cookies: String,
        authuser: UInt,
        pageId: String?,
        accountName: String?,
        accountDetail: String? = null,
        avatarUrl: String? = null,
    ) {
        if (!captured.compareAndSet(false, true)) return
        isSaving = true
        errorMessage = null
        youtubeChannelChoices = null
        pendingYoutubeCookies = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                saveYoutubeSession(
                    dataDir,
                    cookies,
                    authuser,
                    pageId,
                    accountName,
                    accountDetail,
                    avatarUrl,
                )
            }
            if (res.ok) {
                clearSonoraWebViewData(webViewRef, "youtube")
                onSuccess()
            } else {
                captured.set(false)
                isSaving = false
                errorMessage = res.error
            }
        }
    }

    fun finishYouTubeSignIn() {
        if (isSaving || captured.get()) return
        val candidate = findProofCookies(webViewRef?.url, flush = true) ?: return
        isSaving = true
        errorMessage = null
        scope.launch {
            val (authuser, pageId) = readYoutubePageContext(webViewRef)
            if (!pageId.isNullOrBlank()) {
                isSaving = false
                saveYoutubeChoice(candidate, authuser, pageId, null)
                return@launch
            }
            val listRes = withContext(Dispatchers.IO) {
                runCatching { listYoutubeAccounts(candidate) }
            }
            listRes.onSuccess { accounts ->
                if (accounts.size > 1) {
                    isSaving = false
                    pendingYoutubeCookies = candidate
                    youtubeChannelChoices = accounts
                } else if (accounts.size == 1) {
                    val single = accounts.first()
                    isSaving = false
                    saveYoutubeChoice(candidate, single.authuser, single.pageId, single.name, single.detail, single.avatarUrl)
                } else {
                    isSaving = false
                    saveYoutubeChoice(candidate, authuser, null, null)
                }
            }.onFailure { err ->
                if (err is SonoraException.AuthExpired) {
                    isSaving = false
                    errorMessage = err.reason
                } else {
                    isSaving = false
                    saveYoutubeChoice(candidate, authuser, null, null)
                }
            }
        }
    }

    LaunchedEffect(hasSignedInCookies, isSaving) {
        onDoneStateChanged(hasSignedInCookies && !isSaving) { finishYouTubeSignIn() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isLifecycleStarted) {
        if (!isLifecycleStarted) return@LaunchedEffect
        while (isActive && !captured.get()) {
            delay(500L)
            hasSignedInCookies = findProofCookies(webViewRef?.url) != null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onDoneStateChanged(false, null)
            val view = webViewRef
            webViewRef = null
            clearSonoraWebViewData(view, "youtube")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSaving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
            Text(
                text = strings.providerAuthCapturing,
                fontSize = 12.sp,
                color = SonoraTextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        } else if (pageProgress in 1..99) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
        }

        if (hasSignedInCookies && !isSaving) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SonoraPopover)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = strings.youtubeChannelHint,
                    fontSize = 12.sp,
                    color = SonoraTextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SonoraSurface,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            errorMessage = null
                            webViewRef?.loadUrl(YOUTUBE_CHANNEL_SWITCHER_URL)
                        },
                ) {
                    Text(
                        text = strings.switchChannelAction,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)
        }

        errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                color = Color(0xFFF87171),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                clearSonoraWebViewData(providerSlug = "youtube")
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = spec.userAgent
                        ?: settings.userAgentString.replace("; wv)", ")")
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            pageProgress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?,
                        ): Boolean {
                            val scheme = request?.url?.scheme?.lowercase()
                            return scheme != "https" && scheme != "http"
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val signedInNow = findProofCookies(url) != null
                            hasSignedInCookies = signedInNow
                            // Recover skipped Google -> YouTube Music hand-off once (crates/webview/src/lib.rs).
                            if (
                                !captured.get() &&
                                !signedInNow &&
                                !retriedLanding &&
                                url != null &&
                                runCatching { Uri.parse(url).host }.getOrNull() == spec.landingHost
                            ) {
                                retriedLanding = true
                                view?.postDelayed({
                                    val ready = findProofCookies(url) != null
                                    hasSignedInCookies = ready
                                    if (!captured.get() && !ready) {
                                        view.loadUrl(spec.loginUrl)
                                    }
                                }, 900L)
                            }
                        }
                    }
                    webViewRef = this
                    loadUrl(spec.loginUrl)
                }
            },
            onRelease = { view ->
                if (webViewRef === view) webViewRef = null
                view.stopLoading()
                view.destroy()
            },
        )
    }

    val choices = youtubeChannelChoices
    val pendingCookies = pendingYoutubeCookies
    if (choices != null && pendingCookies != null) {
        YoutubeChannelPickerDialog(
            choices = choices,
            onDismiss = {
                youtubeChannelChoices = null
                pendingYoutubeCookies = null
            },
            onSelect = { option ->
                saveYoutubeChoice(
                    cookies = pendingCookies,
                    authuser = option.authuser,
                    pageId = option.pageId,
                    accountName = option.name,
                    accountDetail = option.detail,
                    avatarUrl = option.avatarUrl,
                )
            },
        )
    }
}

@Composable
private fun YoutubeChannelPickerDialog(
    choices: List<YoutubeAccountOption>,
    onDismiss: () -> Unit,
    onSelect: (YoutubeAccountOption) -> Unit,
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        title = {
            Text(
                text = strings.chooseChannelTitle,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                choices.forEach { option ->
                    val title = option.name.ifBlank { strings.primaryAccountLabel }
                    val subtitle = option.detail?.takeIf { it.isNotBlank() }
                        ?: if (option.pageId == null) strings.primaryAccountLabel else null
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SonoraSurface,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(option) },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    fontSize = 12.sp,
                                    color = SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                    Text(strings.cancelAction, color = SonoraTextSecondary)
                }
            }
        },
    )
}

@Composable
private fun ChallengeBrowserSignInContent(
    provider: MusicProviderOption,
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var challenge by remember(provider) { mutableStateOf<AuthStartChallenge?>(null) }
    var errorMessage by remember(provider) { mutableStateOf<String?>(null) }
    var autoOpenedUrl by remember(provider) { mutableStateOf<String?>(null) }
    var retryNonce by remember(provider) { mutableIntStateOf(0) }
    val resumeTrigger = remember(provider) { Channel<Unit>(Channel.CONFLATED) }

    fun openExternalBrowser(url: String) {
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        if (parsed == null || !parsed.scheme.equals("https", ignoreCase = true)) {
            errorMessage = "Refusing non-HTTPS sign-in URL"
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, parsed)
            context.startActivity(intent)
        }.onFailure { err ->
            errorMessage = err.localizedMessage ?: "Cannot open browser"
        }
    }

    var completed by remember(provider) { mutableStateOf(false) }
    DisposableEffect(provider) {
        onDispose {
            if (provider == MusicProviderOption.Spotify && !completed) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    runCatching { cancelSpotifyOauth(dataDir) }
                }
            }
        }
    }

    LaunchedEffect(provider, retryNonce) {
        challenge = null
        errorMessage = null
        autoOpenedUrl = null
        val started = withContext(Dispatchers.IO) {
            if (provider == MusicProviderOption.Spotify && retryNonce > 0) {
                runCatching { cancelSpotifyOauth(dataDir) }
            }
            when (provider) {
                MusicProviderOption.Spotify -> startSpotifyOauth(dataDir)
                MusicProviderOption.Tidal -> startTidalDeviceAuth()
                MusicProviderOption.Plex -> startPlexPinAuth(dataDir)
                else -> null
            }
        }
        if (started == null || !started.ok) {
            errorMessage = started?.error ?: "Cannot start sign-in"
        } else {
            challenge = started
        }
    }

    LaunchedEffect(challenge?.authUrl) {
        val authUrl = challenge?.authUrl ?: return@LaunchedEffect
        if (autoOpenedUrl != authUrl) {
            autoOpenedUrl = authUrl
            openExternalBrowser(authUrl)
        }
    }

    DisposableEffect(lifecycleOwner, challenge) {
        if (challenge == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTrigger.trySend(Unit)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(challenge) {
        val active = challenge ?: return@LaunchedEffect
        val intervalMs = (active.intervalSecs.toLong().coerceAtLeast(1L)) * 1000L
        while (isActive) {
            withTimeoutOrNull(intervalMs) {
                resumeTrigger.receive()
            }
            val polled = withContext(Dispatchers.IO) {
                when (provider) {
                    MusicProviderOption.Spotify -> pollSpotifyOauth(dataDir)
                    MusicProviderOption.Tidal -> pollTidalDeviceAuth(dataDir, active.pollId)
                    MusicProviderOption.Plex -> pollPlexPinAuth(dataDir, active.pollId, active.code)
                    else -> null
                }
            } ?: break
            if (polled.ok) {
                completed = true
                onSuccess()
                break
            } else if (!polled.pending) {
                errorMessage = polled.error
                break
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val active = challenge
        if (errorMessage == null) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SonoraPopover,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        painter = painterResource(provider.iconRes()),
                        contentDescription = null,
                        tint = provider.brandColor(),
                        modifier = Modifier.size(36.dp),
                    )

                    Text(
                        text = if (active == null && errorMessage == null) {
                            strings.providerAuthLoading
                        } else {
                            strings.providerAuthWaitingBrowser
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                        textAlign = TextAlign.Center,
                    )

                    if (active != null && active.code.isNotBlank()) {
                        Surface(
                            color = SonoraSurface,
                            border = BorderStroke(1.dp, SonoraBorder),
                            shape = RoundedCornerShape(7.dp),
                        ) {
                            Text(
                                text = strings.providerDeviceCodeHint(active.code),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraTextPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            fontSize = 12.sp,
                            color = Color(0xFFF87171),
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SonoraTextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { retryNonce++ },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.retryAction,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraBg,
                                )
                            }
                        }
                    } else if (active != null) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SonoraTextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { openExternalBrowser(active.authUrl) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.openProviderAction(provider.displayName),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraBg,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerCredentialsContent(
    provider: MusicProviderOption,
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = SonoraSurface,
        unfocusedContainerColor = SonoraSurface,
        focusedBorderColor = SonoraTextPrimary,
        unfocusedBorderColor = SonoraBorder,
        focusedTextColor = SonoraTextPrimary,
        unfocusedTextColor = SonoraTextPrimary,
        cursorColor = SonoraTextPrimary,
        focusedLabelColor = SonoraTextSecondary,
        unfocusedLabelColor = SonoraTextMuted,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SonoraPopover,
            border = BorderStroke(1.dp, SonoraBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text(strings.providerServerUrlLabel) },
                    placeholder = { Text(strings.providerServerUrlHint, color = SonoraTextMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(strings.providerUsernameLabel) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(strings.providerPasswordLabel) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = Color(0xFFF87171),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (isSubmitting) SonoraMuted else SonoraTextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = !isSubmitting) {
                            isSubmitting = true
                            errorMessage = null
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    when (provider) {
                                        MusicProviderOption.Jellyfin -> signInJellyfin(
                                            dataDir = dataDir,
                                            server = server,
                                            username = username,
                                            password = password,
                                        )
                                        MusicProviderOption.Subsonic -> {
                                            val salt = randomSalt()
                                            val token = md5Hex(password + salt)
                                            signInSubsonic(
                                                dataDir = dataDir,
                                                server = server,
                                                username = username,
                                                token = token,
                                                salt = salt,
                                                password = password,
                                            )
                                        }
                                        else -> null
                                    }
                                }
                                isSubmitting = false
                                if (res?.ok == true) {
                                    onSuccess()
                                } else {
                                    errorMessage = res?.error ?: "Authentication failed"
                                }
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isSubmitting) strings.providerConnectingStatus else strings.providerConnectAction,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSubmitting) SonoraTextSecondary else SonoraBg,
                        )
                    }
                }
            }
        }
    }
}
