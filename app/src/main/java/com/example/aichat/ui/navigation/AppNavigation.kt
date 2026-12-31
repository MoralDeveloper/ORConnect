package com.example.aichat.ui.navigation

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.example.aichat.data.audio.AudioGenerationService
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.audio.OpenRouterAudioGenerationService
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.MediaRead
import com.example.aichat.data.chat.readMedia
import com.example.aichat.data.image.ImageGenerationService
import com.example.aichat.data.image.OpenRouterImageGenerationService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.video.OpenRouterVideoGenerationService
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.ui.main.MainScreen
import com.example.aichat.ui.settings.SettingsScreen
import com.example.aichat.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.drop
import okhttp3.OkHttpClient
import java.io.File
import kotlin.time.Duration.Companion.seconds

@Composable
fun AppNavigation(
    settingsRepository: SettingsRepository,
    modelsRepository: ModelsRepository,
    chatService: ChatService,
    chatHistoryRepository: ChatHistoryRepository,
    chatAttachments: ChatAttachments,
    videoService: VideoGenerationService = OpenRouterVideoGenerationService(
        OkHttpClient.Builder().readTimeout(120.seconds).build(),
    ),
    imageService: ImageGenerationService = OpenRouterImageGenerationService(
        OkHttpClient.Builder().readTimeout(180.seconds).build(),
    ),
    audioService: AudioGenerationService = OpenRouterAudioGenerationService(
        OkHttpClient.Builder().readTimeout(180.seconds).build(),
    ),
    transcriptionService: AudioTranscriptionService? = null,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val readMedia: (Uri) -> MediaRead = remember(context) { { uri -> context.contentResolver.readMedia(uri) } }
    val backStack = rememberNavBackStack(MainRoute)
    val slideTransition = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()

    val onBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        } else {
            (context as? Activity)?.finish()
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(backStack, focusManager, keyboardController) {
        snapshotFlow { backStack.lastOrNull() }.drop(1).collect {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        NavDisplay(
            backStack = backStack,
            onBack = onBack,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { slideForward(slideTransition) },
            popTransitionSpec = { slideBackward(slideTransition) },
            predictivePopTransitionSpec = { _: Int -> slideBackward(slideTransition) },
            entryProvider = entryProvider {
                entry<MainRoute> {
                    MainScreen(
                        modelsRepository = modelsRepository,
                        settingsRepository = settingsRepository,
                        chatService = chatService,
                        chatHistoryRepository = chatHistoryRepository,
                        chatAttachments = chatAttachments,
                        readMedia = readMedia,
                        onOpenSettings = { backStack.add(SettingsRoute) },
                        videoService = videoService,
                        imageService = imageService,
                        audioService = audioService,
                        transcriptionService = transcriptionService,
                        recordingDirectory = File(context.cacheDir, "recordings"),
                        microphonePermissionGranted = {
                            ContextCompat.checkSelfPermission(
                                appContext,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                        },
                    )
                }
                entry<SettingsRoute> {
                    SettingsScreen(
                        viewModel = viewModel { SettingsViewModel(settingsRepository) },
                        modelsRepository = modelsRepository,
                        settingsRepository = settingsRepository,
                        onNavigateUp = onBack,
                    )
                }
            },
        )
    }
}

/** New screen slides in from the right while the current one slides out to the left. */
private fun slideForward(spec: FiniteAnimationSpec<IntOffset>): ContentTransform =
    slideInHorizontally(animationSpec = spec, initialOffsetX = { it }) togetherWith
        slideOutHorizontally(animationSpec = spec, targetOffsetX = { -it })

/** Previous screen slides in from the left while the current one slides out to the right. */
private fun slideBackward(spec: FiniteAnimationSpec<IntOffset>): ContentTransform =
    slideInHorizontally(animationSpec = spec, initialOffsetX = { -it }) togetherWith
        slideOutHorizontally(animationSpec = spec, targetOffsetX = { it })
