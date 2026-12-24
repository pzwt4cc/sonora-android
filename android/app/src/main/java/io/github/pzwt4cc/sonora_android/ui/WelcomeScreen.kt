package io.github.pzwt4cc.sonora_android.ui

import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor

import android.graphics.RuntimeShader
import android.widget.Toast
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.saveYoutubeGuestSession
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Port of crates/ui/shaders/lattice.wgsl + crates/views/src/screens/login.rs POOLS.
private const val LATTICE_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uDensity;

float2 grad2(float2 p) {
    float n = sin(dot(p, float2(127.1, 311.7))) * 43758.5453123;
    float a = fract(n) * 6.2831853;
    return float2(cos(a), sin(a));
}

float gradientNoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float n00 = dot(grad2(i + float2(0.0, 0.0)), f - float2(0.0, 0.0));
    float n10 = dot(grad2(i + float2(1.0, 0.0)), f - float2(1.0, 0.0));
    float n01 = dot(grad2(i + float2(0.0, 1.0)), f - float2(0.0, 1.0));
    float n11 = dot(grad2(i + float2(1.0, 1.0)), f - float2(1.0, 1.0));
    return mix(mix(n00, n10, u.x), mix(n01, n11, u.x), u.y);
}

float pool(float2 q, float2 seed, float2 drift) {
    return smoothstep(0.0, 0.8, gradientNoise(q + seed + drift));
}

half4 main(float2 fragCoord) {
    float2 size = max(uResolution, float2(1.0));
    float2 uv = fragCoord / size;
    float t = uTime;

    float3 stage = float3(0.0431, 0.0431, 0.0431);
    float3 neutral = float3(1.0, 1.0, 1.0);

    // HSL->RGB of login.rs POOLS: (0.66,0.75,0.62,0.95), (0.78,0.70,0.64,0.85), (0.50,0.65,0.52,0.70)
    float3 colA = float3(0.335, 0.365, 0.905);
    float3 colB = float3(0.733, 0.388, 0.892);
    float3 colC = float3(0.208, 0.832, 0.832);

    float scale = max(sqrt(size.x * size.y), 1.0);
    float2 p = (fragCoord - size * 0.5) / scale * 1.7;
    float2 q = p + 0.3 * float2(
        gradientNoise(p * 0.8 + float2(0.0, t * 0.05)),
        gradientNoise(p * 0.8 + float2(4.1, -t * 0.04))
    );

    float a = pool(q * 1.1, float2(1.7, 0.3), float2(t * 0.045, 0.0)) * 0.95;
    float b = pool(q * 1.25, float2(-5.2, 2.6), float2(0.0, -t * 0.04)) * 0.85;
    float c = pool(q * 0.95, float2(8.3, -4.1), float2(-t * 0.035, t * 0.025)) * 0.70;
    float total = a + b + c;
    float3 tint = (colA * a + colB * b + colC * c) / max(total, 1e-4);
    float cover = clamp(total, 0.0, 1.0);

    float2 toward = (uv - float2(0.5, -0.1)) * float2(1.1, 1.0);
    float beam = 0.9 * exp(-dot(toward, toward) * 3.2);

    float stepPx = 18.0 * uDensity;
    float radiusPx = 1.1 * uDensity;
    float2 cell = (fract(fragCoord / stepPx) - 0.5) * stepPx;
    float speck = 1.0 - smoothstep(-0.75, 0.75, length(cell) - radiusPx);

    float3 ground = mix(stage, tint, 0.16 * cover);
    ground = mix(ground, neutral, beam * 0.05);

    float3 ink = mix(stage, neutral, 0.09 + beam * 0.22);
    ink = mix(ink, tint, 0.85 * cover);

    float3 color = mix(ground, ink, speck);

    float edge = length((uv - float2(0.5)) * 2.0) * 0.7071;
    color = mix(color, stage, 0.55 * smoothstep(0.25, 1.0, edge));

    float dither = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    color = clamp(color + dither / 255.0, 0.0, 1.0);

    return half4(color, 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LatticeShaderHolder {
    val shader = RuntimeShader(LATTICE_AGSL)
    val brush = ShaderBrush(shader)
}

@Composable
private fun Modifier.sonoraLatticeBackdrop(): Modifier {
    val density = LocalDensity.current.density
    var timeSec by remember { mutableFloatStateOf(0f) }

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
        val startNanos = withFrameNanos { it }
        val baseTime = timeSec
        while (isActive) {
            delay(33L)
            withFrameNanos { now ->
                timeSec = baseTime + ((now - startNanos) / 1_000_000_000f)
            }
        }
    }

    val holder = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { LatticeShaderHolder() }.getOrNull()
        } else {
            null
        }
    }

    return drawBehind {
        val t = timeSec
        if (holder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            holder.shader.setFloatUniform("uResolution", size.width, size.height)
            holder.shader.setFloatUniform("uTime", t)
            holder.shader.setFloatUniform("uDensity", density)
            drawRect(brush = holder.brush)
        } else {
            drawRect(color = SonoraBg)
            val radius = max(size.width, size.height) * 0.68f
            val dx = sin(t * 0.15f) * size.width * 0.06f
            val dy = cos(t * 0.12f) * size.height * 0.05f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1E565DE7), Color.Transparent),
                    center = Offset(size.width * 0.25f + dx, size.height * 0.26f + dy),
                    radius = radius,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1ABB63E3), Color.Transparent),
                    center = Offset(size.width * 0.80f - dx, size.height * 0.34f - dy),
                    radius = radius,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1435D4D4), Color.Transparent),
                    center = Offset(size.width * 0.48f + dy, size.height * 0.78f - dx),
                    radius = radius,
                ),
            )
            val stepPx = 18f * density
            val dotRadius = 1.1f * density
            var y = stepPx * 0.5f
            while (y < size.height) {
                var x = stepPx * 0.5f
                while (x < size.width) {
                    drawCircle(
                        color = SonoraTextPrimary.copy(alpha = 0.09f),
                        radius = dotRadius,
                        center = Offset(x, y),
                    )
                    x += stepPx
                }
                y += stepPx
            }
        }
    }
}

@Composable
internal fun WelcomeScreen(
    dataDir: String,
    onSelectOffline: () -> Unit,
    onAuthenticated: (MusicProviderOption) -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onlineProviders = remember {
        MusicProviderOption.entries.filter { it != MusicProviderOption.Offline }
    }
    var authTargetProvider by remember { mutableStateOf<MusicProviderOption?>(null) }
    var showYoutubeSignInChoice by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .sonoraLatticeBackdrop(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp),
                shape = RoundedCornerShape(14.dp),
                color = SonoraBg.copy(alpha = 0.64f),
                border = BorderStroke(1.dp, SonoraBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFAFAFA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = "Sonora",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(scaleX = 1.5f, scaleY = 1.5f),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = strings.welcomeTitle,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        color = SonoraTextPrimary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = strings.welcomeDetail,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = SonoraTextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        onlineProviders.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (option == MusicProviderOption.YouTubeMusic) {
                                            showYoutubeSignInChoice = true
                                        } else {
                                            authTargetProvider = option
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(option.iconRes()),
                                    contentDescription = null,
                                    tint = option.brandColor(),
                                    modifier = Modifier.size(22.dp),
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    Text(
                                        text = option.displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = strings.welcomeSignIn(option.displayName),
                                        fontSize = 12.sp,
                                        color = SonoraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Icon(
                                    painter = painterResource(R.drawable.ic_sonora_chevron_right),
                                    contentDescription = null,
                                    tint = SonoraTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = SonoraBorder,
                            thickness = 1.dp,
                        )
                        Text(
                            text = strings.welcomeOr,
                            fontSize = 12.sp,
                            color = SonoraTextMuted,
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = SonoraBorder,
                            thickness = 1.dp,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSelectOffline),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, SonoraBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sonora_music_note),
                                contentDescription = null,
                                tint = SonoraTextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = strings.continueOffline,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = SonoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (showYoutubeSignInChoice) {
            YoutubeSignInChoiceDialog(
                onSignIn = {
                    showYoutubeSignInChoice = false
                    authTargetProvider = MusicProviderOption.YouTubeMusic
                },
                onUseGuest = {
                    showYoutubeSignInChoice = false
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { saveYoutubeGuestSession(dataDir) }
                        if (result.ok) {
                            onAuthenticated(MusicProviderOption.YouTubeMusic)
                        } else {
                            Toast.makeText(
                                context,
                                result.error ?: s5.youtubeGuestOption,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onDismiss = { showYoutubeSignInChoice = false },
            )
        }

        AnimatedVisibility(
            visible = authTargetProvider != null,
            enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(),
        ) {
            authTargetProvider?.let { target ->
                ProviderAuthScreen(
                    provider = target,
                    dataDir = dataDir,
                    onSuccess = {
                        authTargetProvider = null
                        onAuthenticated(target)
                    },
                    onCancel = {
                        authTargetProvider = null
                    },
                )
            }
        }
    }
}

@Composable
internal fun YoutubeSignInChoiceDialog(
    onSignIn: () -> Unit,
    onUseGuest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    AlertDialog(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        onDismissRequest = onDismiss,
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        title = {
            Text(
                text = MusicProviderOption.YouTubeMusic.label(strings),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = s5.youtubeGuestHint,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            TextButton(shape = SonoraButtonShape, onClick = onSignIn) {
                Text(
                    text = s5.youtubeSignInOption,
                    color = SonoraPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(shape = SonoraButtonShape, onClick = onUseGuest) {
                Text(
                    text = s5.youtubeGuestOption,
                    color = SonoraTextSecondary,
                )
            }
        },
    )
}
