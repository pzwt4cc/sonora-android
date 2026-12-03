package io.github.pzwt4cc.sonora_android

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.AuthStartChallenge
import uniffi.sonora_ffi.exchangeSpotifyOauthCode
import uniffi.sonora_ffi.pollPlexPinAuth
import uniffi.sonora_ffi.pollTidalDeviceAuth
import uniffi.sonora_ffi.saveCookieProviderSession
import uniffi.sonora_ffi.signInJellyfin
import uniffi.sonora_ffi.signInSubsonic
import uniffi.sonora_ffi.startPlexPinAuth
import uniffi.sonora_ffi.startTidalDeviceAuth
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

private data class WebCookieSpec(
    val loginUrl: String,
    val landingUrl: String,
    val landingHost: String,
    val userAgent: String? = null,
)

// Exact WebSignIn specs from crates/{youtube,apple,deezer}/src/lib.rs.
private fun webCookieSpecFor(provider: MusicProviderOption): WebCookieSpec? = when (provider) {
    MusicProviderOption.YouTubeMusic -> WebCookieSpec(
        loginUrl = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F",
        landingUrl = "https://music.youtube.com/",
        landingHost = "music.youtube.com",
        userAgent = null,
    )
    MusicProviderOption.AppleMusic -> WebCookieSpec(
        loginUrl = "https://music.apple.com/login",
        landingUrl = "https://music.apple.com/",
        landingHost = "music.apple.com",
        userAgent = null,
    )
    MusicProviderOption.Deezer -> WebCookieSpec(
        loginUrl = "https://www.deezer.com/login",
        landingUrl = "https://www.deezer.com/",
        landingHost = "www.deezer.com",
        userAgent = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15",
    )
    else -> null
}

private const val SPOTIFY_CLIENT_ID = "65b708073fc0480ea92a077233ca87bd"
private const val SPOTIFY_REDIRECT_URI = "http://127.0.0.1:8989/login"
private const val SPOTIFY_SCOPES =
    "app-remote-control playlist-read-collaborative playlist-read-private streaming " +
        "user-follow-read user-library-read user-read-email user-read-playback-state " +
        "user-read-private user-read-recently-played user-top-read"

internal fun clearSonoraWebViewData(webView: WebView? = null) {
    runCatching {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }
    runCatching { WebStorage.getInstance().deleteAllData() }
    runCatching {
        webView?.clearCache(true)
        webView?.clearHistory()
        webView?.clearFormData()
    }
}

private fun hasProofCookie(provider: MusicProviderOption, cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    val pairs = cookieHeader
        .split(';')
        .mapNotNull { raw ->
            val idx = raw.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            raw.substring(0, idx).trim() to raw.substring(idx + 1).trim()
        }
    return when (provider) {
        MusicProviderOption.YouTubeMusic -> pairs.any { (name, value) ->
            value.isNotEmpty() && (name == "SAPISID" || name == "__Secure-3PAPISID")
        }
        MusicProviderOption.AppleMusic -> pairs.any { (name, value) ->
            name == "media-user-token" && value.isNotEmpty()
        }
        MusicProviderOption.Deezer -> pairs.any { (name, value) ->
            name == "arl" && value.length >= 32 &&
                value.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' }
        }
        else -> false
    }
}

private data class SpotifyPkce(
    val authUrl: String,
    val state: String,
    val verifier: String,
)

private fun buildSpotifyPkce(): SpotifyPkce {
    val rng = SecureRandom()
    fun randomUrlSafe(len: Int): String {
        val buf = ByteArray(len)
        rng.nextBytes(buf)
        return Base64.encodeToString(buf, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
    val state = randomUrlSafe(24)
    val verifier = randomUrlSafe(32)
    val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    val authUrl = Uri.parse("https://accounts.spotify.com/authorize")
        .buildUpon()
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("client_id", SPOTIFY_CLIENT_ID)
        .appendQueryParameter("redirect_uri", SPOTIFY_REDIRECT_URI)
        .appendQueryParameter("scope", SPOTIFY_SCOPES)
        .appendQueryParameter("state", state)
        .appendQueryParameter("code_challenge_method", "S256")
        .appendQueryParameter("code_challenge", challenge)
        .build()
        .toString()
    return SpotifyPkce(authUrl = authUrl, state = state, verifier = verifier)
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
                .navigationBarsPadding(),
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
                )
            }
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            when (provider) {
                MusicProviderOption.YouTubeMusic,
                MusicProviderOption.AppleMusic,
                MusicProviderOption.Deezer -> CookieWebSignInContent(
                    provider = provider,
                    spec = webCookieSpecFor(provider)!!,
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.Spotify -> SpotifyOAuthWebContent(
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                )
                MusicProviderOption.Tidal,
                MusicProviderOption.Plex -> ChallengeWebSignInContent(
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
private fun CookieWebSignInContent(
    provider: MusicProviderOption,
    spec: WebCookieSpec,
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val captured = remember(provider) { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retriedLanding by remember(provider) { mutableStateOf(false) }

    fun tryCaptureCookies(currentUrl: String? = null) {
        if (captured.get()) return
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        val landingCookies = cm.getCookie(spec.landingUrl)
        val urlCookies = currentUrl?.takeIf { it.startsWith("https://") }?.let { cm.getCookie(it) }
        val candidate = when {
            hasProofCookie(provider, landingCookies) -> landingCookies
            hasProofCookie(provider, urlCookies) -> urlCookies
            else -> null
        } ?: return

        if (!captured.compareAndSet(false, true)) return
        isSaving = true
        errorMessage = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                saveCookieProviderSession(dataDir, provider.slug, candidate)
            }
            if (res.ok) {
                clearSonoraWebViewData(webViewRef)
                onSuccess()
            } else {
                captured.set(false)
                isSaving = false
                errorMessage = res.error
            }
        }
    }

    LaunchedEffect(provider) {
        while (isActive && !captured.get()) {
            delay(500L)
            tryCaptureCookies(webViewRef?.url)
        }
    }

    DisposableEffect(provider) {
        onDispose {
            clearSonoraWebViewData(webViewRef)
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
                clearSonoraWebViewData()
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = spec.userAgent
                        ?: settings.userAgentString.replace("; wv)", ")")
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            pageProgress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            tryCaptureCookies(url)
                            // Recover skipped Google -> YouTube Music hand-off once (crates/webview/src/lib.rs).
                            if (
                                !captured.get() &&
                                !retriedLanding &&
                                provider == MusicProviderOption.YouTubeMusic &&
                                url != null &&
                                runCatching { Uri.parse(url).host }.getOrNull() == spec.landingHost
                            ) {
                                retriedLanding = true
                                view?.postDelayed({
                                    tryCaptureCookies(url)
                                    if (!captured.get()) {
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
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifyOAuthWebContent(
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val pkce = remember { buildSpotifyPkce() }
    val handled = remember { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { clearSonoraWebViewData(webViewRef) }
    }

    fun handleRedirect(uri: Uri): Boolean {
        if (!uri.toString().startsWith(SPOTIFY_REDIRECT_URI)) return false
        if (!handled.compareAndSet(false, true)) return true
        val err = uri.getQueryParameter("error")
        if (!err.isNullOrBlank()) {
            handled.set(false)
            errorMessage = err
            return true
        }
        val state = uri.getQueryParameter("state")
        val code = uri.getQueryParameter("code")
        if (state != pkce.state || code.isNullOrBlank()) {
            handled.set(false)
            errorMessage = "Invalid Spotify OAuth callback"
            return true
        }
        isSaving = true
        errorMessage = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                exchangeSpotifyOauthCode(dataDir, code, SPOTIFY_REDIRECT_URI, pkce.verifier)
            }
            if (res.ok) {
                clearSonoraWebViewData(webViewRef)
                onSuccess()
            } else {
                handled.set(false)
                isSaving = false
                errorMessage = res.error
            }
        }
        return true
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
                clearSonoraWebViewData()
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            pageProgress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val url = request?.url ?: return false
                            return handleRedirect(url)
                        }
                    }
                    webViewRef = this
                    loadUrl(pkce.authUrl)
                }
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ChallengeWebSignInContent(
    provider: MusicProviderOption,
    dataDir: String,
    onSuccess: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var challenge by remember(provider) { mutableStateOf<AuthStartChallenge?>(null) }
    var errorMessage by remember(provider) { mutableStateOf<String?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(provider) {
        val started = withContext(Dispatchers.IO) {
            when (provider) {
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

    LaunchedEffect(challenge) {
        val active = challenge ?: return@LaunchedEffect
        val intervalMs = (active.intervalSecs.toLong().coerceAtLeast(1L)) * 1000L
        while (isActive) {
            delay(intervalMs)
            val polled = withContext(Dispatchers.IO) {
                when (provider) {
                    MusicProviderOption.Tidal -> pollTidalDeviceAuth(dataDir, active.pollId)
                    MusicProviderOption.Plex -> pollPlexPinAuth(dataDir, active.pollId, active.code)
                    else -> null
                }
            } ?: break
            if (polled.ok) {
                clearSonoraWebViewData(webViewRef)
                onSuccess()
                break
            } else if (!polled.pending) {
                errorMessage = polled.error
                break
            }
        }
    }

    DisposableEffect(provider) {
        onDispose { clearSonoraWebViewData(webViewRef) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val active = challenge
        if (active == null && errorMessage == null) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
            Text(
                text = strings.providerAuthLoading,
                fontSize = 13.sp,
                color = SonoraTextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }
        if (active != null) {
            Surface(
                color = SonoraSurface,
                border = BorderStroke(1.dp, SonoraBorder),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(7.dp),
            ) {
                Text(
                    text = strings.providerDeviceCodeHint(active.code),
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                color = Color(0xFFF87171),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (pageProgress in 1..99) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = SonoraTextPrimary,
                trackColor = SonoraMuted,
            )
        }
        if (active != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    clearSonoraWebViewData()
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = settings.userAgentString.replace("; wv)", ")")
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }
                        }
                        webViewClient = WebViewClient()
                        webViewRef = this
                        loadUrl(active.authUrl)
                    }
                },
            )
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
