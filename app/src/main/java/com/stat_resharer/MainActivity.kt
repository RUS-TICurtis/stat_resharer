package com.stat_resharer

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import com.stat_resharer.data.MediaType
import com.stat_resharer.ui.MainScreen
import com.stat_resharer.ui.StatusViewModel
import com.stat_resharer.ui.theme.Stat_resharerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: StatusViewModel by viewModels()
    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .build()
        }

        handleShareIntent(intent)

        enableEdgeToEdge()
        setContent {
            Stat_resharerTheme {
                MainScreen(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState,
                    onEnterPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        { enterVideoPipMode() }
                    } else null
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isViewingVideo()) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun isViewingVideo(): Boolean {
        val state = viewModel.uiState.value
        val activeList = state.inboundItems.ifEmpty { state.visibleItems }
        val idx = if (state.inboundItems.isNotEmpty()) 0 else (state.viewerStartIndex ?: return false)
        return activeList.getOrNull(idx)?.type == MediaType.VIDEO
    }

    private fun enterVideoPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> {
                val single = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                listOfNotNull(single)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            }

            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            viewModel.handleInboundSharedUris(uris)
        }
    }
}
