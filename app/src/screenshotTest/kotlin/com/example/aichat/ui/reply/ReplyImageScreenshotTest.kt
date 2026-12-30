package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

/** A small 96 by 64 PNG: a yellow disc on blue. */
internal const val SampleImageUrl =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAGAAAABACAMAAADS6oI8AAAAIGNIUk0AAHomAACAhAAA+gAAAIDoAAB1MAAA6mAAADqYAAAXcJy6UTwAAAAnUExURTNmzDZnylF1tX2LlK6jcNi5UPXHO//MM6agdlV3ss+0VzpqxmJ+qRC2X9kAAAAHdElNRQfqDAYGMyvHysBbAAAAJXRFWHRkYXRlOmNyZWF0ZQAyMDI2LTEyLTA2VDA2OjUxOjQzKzAwOjAwt/1k5wAAACV0RVh0ZGF0ZTptb2RpZnkAMjAyNi0xMi0wNlQwNjo1MTo0MyswMDowMMag3FsAAAAodEVYdGRhdGU6dGltZXN0YW1wADIwMjYtMTItMDZUMDY6NTE6NDMrMDA6MDCRtf2EAAAAxklEQVRYw+2XWw7DMAgE4+cSJ/c/b3+rqqmRYaNWZQ7AyGBs2LYgCIKfIuVSW0dvteTkHz4LnpHsG34feGXsfuEPwTvk8MoOrvDJ04lrTnJ8D0PGZ6xZOjDDWGmZCsR2/zHH1A9DIRjECpvrLCrBehUSdCRuhgw5KkpBWRVUpaCuCppS0FYFXSnoqwJo+doT0GtAv0X0PqB3Mv0tor+m/P+A/qPx/2T6VMGfi+iTHX825U/X/P2Av+Hwd7Qbtswb9uQgCP6ZB1GwJPiMqAhIAAAAAElFTkSuQmCC"

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 240)
@Composable
fun ReplyImagePortrait() {
    AIChatTheme {
        ImagePreview(GeneratedImage(SampleImageUrl))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 640, heightDp = 360)
@Composable
fun ReplyImageLandscape() {
    AIChatTheme {
        ImagePreview(GeneratedImage(SampleImageUrl))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 480)
@Composable
fun ReplyImageMenuOpenPortrait() {
    AIChatTheme {
        ImagePreview(GeneratedImage(SampleImageUrl), menuExpanded = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 640, heightDp = 480)
@Composable
fun ReplyImageMenuOpenLandscape() {
    AIChatTheme {
        ImagePreview(GeneratedImage(SampleImageUrl), menuExpanded = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 480)
@Composable
fun ReplyImageDownloadPermissionRationale() {
    AIChatTheme {
        DownloadPermissionDialogContent(DownloadPermissionDialog.Rationale)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 480)
@Composable
fun ReplyImageDownloadPermissionDenied() {
    AIChatTheme {
        DownloadPermissionDialogContent(DownloadPermissionDialog.Denied)
    }
}

@Composable
private fun ImagePreview(image: GeneratedImage, menuExpanded: Boolean = false) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReplyImageContent(
                bitmap = prewarmGeneratedImage(image),
                ratio = image.aspectRatio,
                menuExpanded = menuExpanded,
            )
        }
    }
}
