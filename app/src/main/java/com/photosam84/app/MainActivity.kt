package com.photosam84.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.photosam84.app.editor.EditorSession
import com.photosam84.app.ui.EditorViewModel
import com.photosam84.app.ui.HomeViewModel
import com.photosam84.app.ui.editor.EditorScreen
import com.photosam84.app.ui.home.HomeScreen
import com.photosam84.app.ui.theme.PhotoSamTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private val editorViewModel: EditorViewModel by viewModels()

    @Inject lateinit var session: EditorSession

    private val pendingUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingUri.value = extractUri(intent)
        setContent {
            val homeState by homeViewModel.state.collectAsState()
            PhotoSamTheme(
                themeId = homeState.themeId,
                darkMode = homeState.darkMode,
                dynamicColor = homeState.dynamicColor,
                largeText = homeState.largeText
            ) {
                AppRoot(
                    homeViewModel = homeViewModel,
                    editorViewModel = editorViewModel,
                    pendingUri = pendingUri.value,
                    onUriConsumed = { pendingUri.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingUri.value = extractUri(intent)
    }

    override fun onPause() {
        super.onPause()
        editorViewModel.saveOnPause()
    }

    private fun extractUri(intent: Intent?): Uri? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
    }
}

@Composable
private fun AppRoot(
    homeViewModel: HomeViewModel,
    editorViewModel: EditorViewModel,
    pendingUri: Uri?,
    onUriConsumed: () -> Unit
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    val homeState by homeViewModel.state.collectAsState()

    LaunchedEffect(homeState.onboardingDone) {
        if (!homeState.onboardingDone) screen = "home"
    }

    LaunchedEffect(pendingUri) {
        if (pendingUri != null) {
            editorViewModel.openUri(pendingUri)
            onUriConsumed()
            screen = "editor"
        }
    }

    LaunchedEffect(screen) {
        if (screen == "home") {
            homeViewModel.refreshRecents()
        }
    }

    BackHandler(enabled = screen == "editor") {
        editorViewModel.saveOnPause()
        homeViewModel.refreshRecents()
        screen = "home"
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (screen == "home") {
            HomeScreen(
                viewModel = homeViewModel,
                onOpenDocument = { doc ->
                    homeViewModel.onDocumentReady(doc)
                    editorViewModel.openDocument(doc)
                    screen = "editor"
                },
                onOpenUri = { uri ->
                    val doc = homeViewModel.openUri(uri)
                    if (doc != null) {
                        editorViewModel.openDocument(doc)
                        screen = "editor"
                    }
                }
            )
        } else {
            EditorScreen(
                viewModel = editorViewModel,
                onBack = {
                    editorViewModel.saveOnPause()
                    homeViewModel.refreshRecents()
                    screen = "home"
                },
                onShare = { uri ->
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_title)))
                }
            )
        }
    }
}
