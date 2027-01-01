# MIND for Android

A dark, local-first Android knowledge workspace. This is the first standalone MIND build; it does not modify or depend on the user's existing productivity app.

## Included in this first build

- Black interface and a white `MIND` launcher wordmark.
- Starter knowledge map populated with the subjects and three personal projects described by the user.
- Six knowledge clusters: Technology, Business, Human sciences, Philosophy, Practical skills and Cooking.
- Universe Map with draggable cluster nodes and an Auto arrange action. Node positions are saved locally.
- Node detail drawer/overlay and deletion.
- Quick capture for ideas, notes, books, YouTube links and projects.
- Library view for books and YouTube items.
- Five AI modes: Explain, Connect, Challenge, Create and Apply. AI requests include a bounded context of saved MIND entries.
- Resizable Android home-screen widget showing a miniature knowledge map and item counts. The widget opens the full Map tab and refreshes after MIND data is saved.
- Android Share target for text and YouTube links.

## AI setup

The app works offline for local capture, browsing and mapping. Online AI requires an API key from an OpenAI-compatible provider. Open Settings in MIND and enter the provider's chat-completions endpoint, model name and API key. The app stores the key in app-private SharedPreferences. Do not share the key or hard-code it into source control. No API key is included in this project.

## Build an APK with GitHub Actions

1. Upload the contents of this project folder to a GitHub repository (the `.github/workflows/android.yml` file must be included).
2. Open the repository's **Actions** tab and run **Build Android APK**, or push to the `main` branch.
3. Open the completed workflow run and download the `mind-apk` artifact.
4. Extract the artifact ZIP to obtain `app-debug.apk`.
5. Transfer the APK to the Android phone, allow installation from that source if prompted, and install it.
6. Launch MIND once. Long-press the home screen, open Widgets, find MIND and add the Knowledge Map widget. Resize it to a wide layout for the clearest map.

## Build locally

Requires JDK 17, Android SDK (API 35) and Gradle 8.9 or compatible. From this folder run:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Current limitations

- The starter map is seeded from information supplied by the user. It does not automatically import YouTube watch history or books from other apps.
- The widget is a compact, read-only map snapshot with a quick-capture action. Full node editing, dragging and detail inspection happen inside the app.
- AI is optional and requires the user's own provider key and internet access.
- This source package has not been compiled or device-tested in this environment because an Android SDK/Gradle installation is unavailable here. Use the included GitHub Actions workflow to compile it and produce the APK before installing.
