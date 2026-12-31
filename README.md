# LinkWidget Studio

Create Android home-screen link widgets and shortcuts from webpages.

Paste a link, describe the look and content you want, optionally choose an image from your phone, and let Gemini generate a safe widget design. The Android app renders that design using native Android widget views.

## MVP features

- Turn a public URL into a home-screen widget.
- Use the webpage's title, description and Open Graph preview image.
- Choose a local image from your phone.
- Ask Gemini for a visual style, title, subtitle, colors and button text.
- Choose Compact, Square or Wide layout presets.
- Pin a native Android widget that opens the source URL.
- Pin a home-screen shortcut with a custom icon.
- Save the Gemini API key locally using AES-256-GCM encryption with an Android Keystore key.
- Remove the saved API key from the app.
- Retry temporary Gemini API overloads and network timeouts.
- Build a debug APK using GitHub Actions.

Android launchers decide the final widget grid footprint. Presets control information density; use the launcher's resize handles to adjust actual size.

## Build an APK on your phone

1. Open the Actions tab and select Android build.
2. Run the workflow using Run workflow, or push a change to main.
3. Open the completed run and download the `linkwidget-debug-apk` artifact.
4. Extract the ZIP and install the APK on your Android phone.

The artifact is a debug APK, not a Play Store release.

## Configure Gemini

1. Create a Gemini API key in [Google AI Studio](https://aistudio.google.com/api-keys).
2. Paste it in LinkWidget Studio and tap **Save key securely**.
3. The app encrypts the key with AES-256-GCM. The encryption key is generated and held by Android Keystore; only the encrypted value and IV are stored in private app preferences.
4. Tap **Forget key** to delete the saved encrypted value and its Keystore key.
5. The default model is `gemini-3.5-flash-lite`; you can change the model ID in the app if your API project supports another model.

The API key is sent directly from the phone to Google's Gemini API over HTTPS for generation. It is not included in the Git repository or sent to a LinkWidget server. Local encryption protects the saved value at rest, but does not make a key impossible to extract from a rooted or otherwise compromised phone. Keep API quotas and key restrictions enabled where available.

A Gemini consumer subscription and Gemini Developer API usage are separate; API availability, limits and billing depend on the API project.

## Create your first widget

1. Paste a public webpage URL.
2. Describe the widget, such as: "Make a clean black card with a large title, a photo and a lime open button."
3. Optionally choose a local photo.
4. Choose a size preset and tap **Generate widget with AI**.
5. Tap **Add widget to home screen** and confirm the launcher prompt.
6. Resize the widget on your home screen as needed.

For a shortcut, tap **Create a simple link shortcut** and approve the launcher's pin request.

## Gemini timeouts

The app uses Gemini's `generateContent` REST endpoint with JSON output mode. Temporary HTTP 429, 500, 502, 503 and 504 responses are retried with a bounded backoff. A client-side timeout is retried once. Retries help with temporary service load but cannot guarantee availability when Google's free-tier service is overloaded. If generation continues to time out, try again later or test another model ID.

## Safety and limitations

AI returns a validated JSON design, not executable Android code. The MVP renders a native link card with one tap action; it does not yet generate arbitrary interactive mini-apps. Some websites block metadata/image requests; use a local image when that happens.

## Project layout

- `MainActivity.kt` — URL, prompt, API key, image and layout controls.
- `ApiKeyVault.kt` — AES-GCM encryption using Android Keystore.
- `GeminiClient.kt` — Gemini request, retries and JSON parsing.
- `LinkReader.kt` — webpage metadata extraction.
- `LinkWidgetProvider.kt` — native widget display and link action.
- `WidgetConfigureActivity.kt` — widget setup.
- `.github/workflows/android.yml` — APK build and artifact upload.
