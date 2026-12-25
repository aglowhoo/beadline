package com.aglowhoo.beadline

import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import com.aglowhoo.beadline.ui.MainViewModel
import com.aglowhoo.beadline.ui.BeadlineUi
import com.aglowhoo.beadline.ui.theme.BeadlineTheme

/** 起動の動きの長さ。これより早く画面ができても、動きが終わるまで起動画面を出しておく */
private const val SPLASH_ANIMATION_MS = 980L

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            BeadlineTheme(dark) { BeadlineUi(vm) }
        }
        if (savedInstanceState == null) holdSplashUntilAnimationEnds()

        // 起動画面はふわっと消す
        splashScreen.setOnExitAnimationListener { splashView ->
            splashView.animate()
                .alpha(0f)
                .setDuration(220)
                .withEndAction { splashView.remove() }
                .start()
        }
    }

    /** 画面を開いたときに、過ぎた区切りを進める */
    override fun onResume() {
        super.onResume()
        vm.focusAct { sync() }
    }

    /** 最初の描画を待たせることで、起動画面の動きを最後まで見せる（コールドスタートのときだけ効く） */
    private fun holdSplashUntilAnimationEnds() {
        val readyAt = Process.getStartUptimeMillis() + SPLASH_ANIMATION_MS
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (SystemClock.uptimeMillis() < readyAt) {
                    content.postInvalidateDelayed(16)
                    return false
                }
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }
}
