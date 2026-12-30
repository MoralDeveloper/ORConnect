package com.example.aichat.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.ComponentActivity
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
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.MediaRead
import com.example.aichat.data.chat.readMedia
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.video.OpenRouterVideoGenerationService
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.ui.main.MainScreen
import com.example.aichat.ui.settings.SettingsScreen
import com.example.aichat.ui.settings.SettingsViewModel
import com.example.aichat.ui.video.VideoGenerationScreen
import com.example.aichat.ui.video.VideoGenerationViewModel
import kotlinx.coroutines.flow.drop
import okhttp3.OkHttpClient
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
) {
    val context = LocalContext.current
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
                        onOpenVideoGeneration = { backStack.add(VideoRoute) },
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
                entry<VideoRoute> {
                    val owner = context.componentActivity()
                        ?: LocalViewModelStoreOwner.current
                        ?: error("No ViewModelStoreOwner available")
                    VideoGenerationScreen(
                        viewModel = viewModel(viewModelStoreOwner = owner) {
                            VideoGenerationViewModel(
                                modelsRepository,
                                settingsRepository,
                                videoService,
                                chatAttachments,
                                savedStateHandle = createSavedStateHandle(),
                            )
                        },
                        chatAttachments = chatAttachments,
                        onNavigateUp = onBack,
                    )
                }
            },
        )
    }
}

private fun Context.componentActivity(): ComponentActivity? {
    var current = this
    while (true) {
        if (current is ComponentActivity) return current
        if (current !is ContextWrapper) return null
        current = current.baseContext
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
