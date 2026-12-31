# ORConnect

ORConnect is an Android AI chat client for [OpenRouter](https://openrouter.ai). You bring your own OpenRouter API key, pick a model, and chat with it.

### Features

- **Chat with many models** through OpenRouter, with a searchable model picker and All, Favorite, and Recent tabs.
- **Per-model settings** for streaming, reasoning effort, sampling parameters, provider selection, and zero data retention.
- **Chat history** with search, pinning, renaming, deleting, and date grouping.
- **Attachments** from the camera, gallery, or files, including images, video, audio, PDF, Office documents, text, CSV, JSON, and HTML, within the selected model's supported types.
- **Voice input** that records and transcribes speech with a model you choose.
- **Server tools** that OpenRouter runs for the model: web search, web fetch, date and time, and a shell. The shell runs in an OpenRouter-hosted container, not on your device.
- **Generation** with image, video, and speech models.
- **Message actions** to copy, edit, retry, resend, or delete messages and copy code blocks.

Requires Android 8.0 (API 26) or later. Messages and attachments are sent to OpenRouter and the model provider you select.

## Download

Get the latest signed APK from the [v1.0.0 release](https://github.com/MoralDeveloper/ORConnect/releases/tag/v1.0.0).

Verify the download with the SHA-256 checksum published on the release page:

```
sha256sum -c ORConnectv1.0.0.apk.sha256
```

## Star history

[![Star History Chart](https://api.star-history.com/svg?repos=MoralDeveloper/ORConnect&type=Date)](https://star-history.com/#MoralDeveloper/ORConnect&Date)

## License

GPL-3.0. See [LICENSE](LICENSE).
