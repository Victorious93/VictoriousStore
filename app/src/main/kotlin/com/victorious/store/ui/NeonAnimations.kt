package com.victorious.store.ui

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.victorious.store.R

/** The bundled neon Lottie animations. They ship inside the APK, so they work offline. */
enum class NeonAnimation(
    val rawRes: Int,
    val description: String,
    val loops: Boolean,
    /** Frame shown when animations are turned off. */
    val staticProgress: Float,
) {
    Loading(R.raw.lottie_loading, "Loading", loops = true, staticProgress = 0f),
    Empty(R.raw.lottie_empty, "Nothing to show", loops = true, staticProgress = 0.5f),
    DownloadComplete(R.raw.lottie_download_complete, "Download complete and verified", loops = false, staticProgress = 1f),
}

/**
 * True when the system allows animations. Android turns animations off when the animator
 * duration scale is 0, which is what "Remove animations" in Accessibility settings does.
 */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    enabled = ValueAnimator.areAnimatorsEnabled()
                }
            }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

/**
 * Shows one bundled neon animation. When system animations are off, it shows a still frame.
 * [description] overrides the default accessibility text.
 */
@Composable
fun NeonLottie(
    animation: NeonAnimation,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    description: String = animation.description,
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(animation.rawRes))
    val animationsOn = rememberAnimationsEnabled()
    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = animationsOn,
        iterations = if (animation.loops) LottieConstants.IterateForever else 1,
    )
    LottieAnimation(
        composition = composition,
        progress = { if (animationsOn) progress else animation.staticProgress },
        modifier = modifier.size(size).semantics { contentDescription = description },
    )
}
