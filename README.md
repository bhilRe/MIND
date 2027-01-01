# MIND 1.0.0

A black-and-white Android knowledge workspace for ideas, notes, books, YouTube learning links, projects, mind mapping and AI-assisted thinking.

## Included

- Home dashboard and knowledge overview
- Draggable category-based knowledge map; node positions are saved locally
- Quick capture for ideas, notes, books, projects and YouTube links
- Android Share target for capturing text/URLs from YouTube and other apps
- Library filters for YouTube, books, notes, ideas and projects
- Gemini streaming chat through an OpenAI-compatible endpoint
- Persistent AI conversation history, reopened with previous messages
- Saved knowledge context is included in AI prompts
- Black-and-white Android home-screen quick-capture widget
- Room database for local knowledge and chat history
- Weekly Google Drive app-data backup, manual backup/restore, and retention of the latest four backups
- GitHub Actions workflow that builds and uploads a debug APK

## Build the APK with GitHub

1. Create or open your public GitHub repository.
2. Upload the contents of this folder to the repository root. The `app`, `.github`, `build.gradle.kts`, and `settings.gradle.kts` paths must remain at the root.
3. Commit the files to `main` or `mind-1.0-integration`.
4. Open the repository's **Actions** tab.
5. Open **Build MIND APK**. When the run finishes, open it and download the `MIND-1.0-debug-apk` artifact.
6. Extract the downloaded ZIP and install `app-debug.apk` on the phone. Android may ask you to allow installation from the browser or file manager.

The workflow builds a debug APK. For a public release, create and protect your own signing key and configure a signed release build before distributing it broadly.

## Configure Gemini

1. Install MIND and open **Settings**.
2. Keep the endpoint:
   `https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`
3. Keep the model:
   `gemini-helium`
4. Paste your Gemini API key and tap **Save AI settings**.

The app sends prompts and the selected saved-knowledge context to the configured AI endpoint. The API key is saved in the app's private preferences, not in this source repository. For production, replace this with a backend proxy or Android Keystore-backed secret storage.

## Configure Google Drive backup

Drive backup requires a Google Cloud project and OAuth configuration. It is not plug-and-play until you configure your own OAuth client.

1. Create a project in Google Cloud Console.
2. Enable the **Google Drive API**.
3. Configure the OAuth consent screen and add your Google account as a test user while testing.
4. Create an **Android OAuth client** with package name `com.mindspace.app` and the SHA-1 signing-certificate fingerprint used to sign the installed APK.
5. Install an APK signed with that matching certificate, then use **Settings → Connect / Back up now**.
6. Once connected, the app schedules a weekly backup. It stores backups in the Drive app-data area and retains the newest four.

Important: a GitHub Actions debug build uses the runner's debug signing key. For Drive OAuth to work reliably on an APK built by CI, configure a persistent signing key in your own release workflow and register that key's SHA-1 fingerprint with Google. Do not commit a keystore or its passwords to the repository.

The app uses the restricted `drive.appdata` scope. Google may require OAuth verification for broader distribution; test-user mode is suitable for private development/testing within Google's limits.

## YouTube capture behavior

The app accepts shared text and URLs through Android's Share menu. Open a YouTube video, choose **Share**, and select MIND. Android does not provide ordinary apps with silent unrestricted access to a user's full YouTube watch history, so the Share action is the supported capture method.

## Data and privacy

- Notes, captured links, mind-map positions and chat history are stored locally in the app.
- AI prompts and relevant saved context are sent to the configured online AI endpoint.
- Google Drive backup sends the local database contents to the user's private Drive app-data area.
- Uninstalling the app can remove its local database. Back up first if the data matters.

## Technical target

- Package: `com.mindspace.app`
- Version: `1.0.0`
- Minimum Android: 8.0 (API 26)
- Target SDK: 35
- Java: 17
- Kotlin: 2.0.21
- Compose UI, Room, WorkManager and Android AppWidgetProvider
