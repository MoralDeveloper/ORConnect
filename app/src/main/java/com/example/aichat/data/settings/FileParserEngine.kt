package com.example.aichat.data.settings

/**
 * The engine OpenRouter uses to read PDFs, sent as the `pdf.engine` of its file-parser plugin. It applies to every PDF in
 * a request. [Automatic] sends no plugin, so OpenRouter uses the model's own file handling when it has it, and Mistral
 * OCR otherwise. [MistralOcr] suits scanned documents and PDFs with images, and is billed per page. [CloudflareAi]
 * converts a PDF to Markdown at no cost. [Native] passes the PDF to the model directly, and is billed as input tokens.
 * It is offered only for models that accept files.
 */
enum class FileParserEngine(val apiValue: String?) {
    Automatic(null),
    MistralOcr("mistral-ocr"),
    CloudflareAi("cloudflare-ai"),
    Native("native"),
}

/** The engine used when none is saved. It leaves the plugin out, so OpenRouter chooses. */
val DefaultFileParserEngine = FileParserEngine.Automatic
