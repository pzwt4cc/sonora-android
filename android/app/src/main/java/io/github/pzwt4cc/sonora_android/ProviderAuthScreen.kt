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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import uniffi.sonora_ffi.AuthStartChallenge
import uniffi.sonora_ffi.SonoraException
import uniffi.sonora_ffi.YoutubeAccountOption
import uniffi.sonora_ffi.exchangeSpotifyOauthCode
import uniffi.sonora_ffi.listYoutubeAccounts
import uniffi.sonora_ffi.pollPlexPinAuth
import uniffi.sonora_ffi.pollTidalDeviceAuth
import uniffi.sonora_ffi.saveCookieProviderSession
import uniffi.sonora_ffi.saveYoutubeSession
import uniffi.sonora_ffi.signInJellyfin
import uniffi.sonora_ffi.signInSubsonic
import uniffi.sonora_ffi.startPlexPinAuth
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
                MusicProviderOption.YouTubeMusic,
                MusicProviderOption.AppleMusic,
                MusicProviderOption.Deezer -> CookieWebSignInContent(
                    provider = provider,
                    spec = webCookieSpecFor(provider)!!,
                    dataDir = dataDir,
                    onSuccess = onSuccess,
                    onDoneStateChanged = { enabled, onClick ->
                        youtubeDoneEnabled = enabled
                        youtubeDoneAction = onClick
                    },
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
    onDoneStateChanged: (Boolean, (() -> Unit)?) -> Unit = { _, _ -> },
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val isYouTube = provider == MusicProviderOption.YouTubeMusic
    val captured = remember(provider) { AtomicBoolean(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retriedLanding by remember(provider) { mutableStateOf(false) }
    var hasSignedInCookies by remember(provider) { mutableStateOf(false) }
    var youtubeChannelChoices by remember(provider) { mutableStateOf<List<YoutubeAccountOption>?>(null) }
    var pendingYoutubeCookies by remember(provider) { mutableStateOf<String?>(null) }

    fun findProofCookies(currentUrl: String? = null, flush: Boolean = false): String? {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        if (flush) runCatching { cm.flush() }
        val landingCookies = cm.getCookie(spec.landingUrl)
        val urlCookies = currentUrl?.takeIf { it.startsWith("https://") }?.let { cm.getCookie(it) }
        val youtubeRootCookies = if (isYouTube) cm.getCookie("https://www.youtube.com/") else null
        return when {
            hasProofCookie(provider, landingCookies) -> landingCookies
            hasProofCookie(provider, urlCookies) -> urlCookies
            hasProofCookie(provider, youtubeRootCookies) -> youtubeRootCookies
            else -> null
        }
    }

    fun tryCaptureCookies(currentUrl: String? = null) {
        if (isYouTube || captured.get()) return
        val candidate = findProofCookies(currentUrl) ?: return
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

    fun saveYoutubeChoice(
        cookies: String,
        authuser: UInt,
        pageId: String?,
        accountName: String?,
    ) {
        if (!captured.compareAndSet(false, true)) return
        isSaving = true
        errorMessage = null
        youtubeChannelChoices = null
        pendingYoutubeCookies = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                saveYoutubeSession(dataDir, cookies, authuser, pageId, accountName)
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
                    saveYoutubeChoice(candidate, single.authuser, single.pageId, single.name)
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

    LaunchedEffect(isYouTube, hasSignedInCookies, isSaving) {
        if (isYouTube) {
            onDoneStateChanged(hasSignedInCookies && !isSaving) { finishYouTubeSignIn() }
        }
    }

    LaunchedEffect(provider) {
        while (isActive && !captured.get()) {
            delay(500L)
            if (isYouTube) {
                hasSignedInCookies = findProofCookies(webViewRef?.url) != null
            } else {
                tryCaptureCookies(webViewRef?.url)
            }
        }
    }

    DisposableEffect(provider) {
        onDispose {
            onDoneStateChanged(false, null)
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

        if (isYouTube && hasSignedInCookies && !isSaving) {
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
                            if (isYouTube) {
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
                            } else {
                                tryCaptureCookies(url)
                            }
                        }
                    }
                    webViewRef = this
                    loadUrl(spec.loginUrl)
                }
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
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelAction, color = SonoraTextSecondary)
            }
        },
    )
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
