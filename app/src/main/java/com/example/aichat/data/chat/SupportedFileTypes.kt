package com.example.aichat.data.chat

/**
 * The MIME types of the files OpenRouter reads, as listed in its multimodal docs. The Files item of the plus menu
 * offers these. Pictures, video, audio, PDFs, Office documents, and text files are all included.
 */
internal val SupportedFileMimeTypes: List<String> = listOf(
    // Images, read by vision models.
    "image/png",
    "image/jpeg",
    "image/webp",
    "image/gif",
    // Video, read by video models.
    "video/mp4",
    "video/mpeg",
    "video/quicktime",
    "video/webm",
    // Audio, read by audio models through the Responses API.
    "audio/wav",
    "audio/x-wav",
    "audio/mpeg",
    // Documents.
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    // Plain text.
    "text/plain",
    "text/markdown",
    "text/csv",
    "text/html",
    "application/json",
    "application/x-ndjson",
)
