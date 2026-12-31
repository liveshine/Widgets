# LinkWidget AI

Create Android home-screen widgets and custom shortcuts from webpages.

Paste a link, describe the look and content you want, optionally choose an image from your phone, and let AI generate a safe widget design. The Android app renders that design using native Android widget views.

## MVP features

- Turn a public URL into a home-screen widget.
- Use the webpage's title, description and Open Graph preview image.
- Choose a local image from your phone.
- Ask AI for a visual style, title, subtitle, colors and button text.
- Choose Compact, Square or Wide layout presets.
- Pin a native Android widget that opens the source URL.
- Pin a home-screen shortcut with a custom icon.
- Build a debug APK using GitHub Actions.

Android launchers decide the final widget grid footprint. Presets control the information density; use the launcher's resize handles to adjust actual size.

## Build an APK on your phone

1. Open the Actions tab and select Android build.
2. Run the workflow using Run workflow, or push a change to main.
3. Open the completed run and download the linkwidget-debug-apk artifact.
4. Extract the ZIP and install the APK on your Android phone.

The artifact is a debug APK, not a Play Store release.

## Configure Gemini

1. Create a Gemini API key in Google AI Studio: https://aistudio.google.com/api-keys
2. Paste it in LinkWidget AI. The key is entered at runtime and is not stored in the source code.
3. Select a model ID supported by the Gemini API key.

A Gemini consumer subscription and Gemini Developer API usage are separate; API availability, limits and billing depend on the API project.

## Create your first widget

1. Paste a public webpage URL.
2. Describe the widget, such as: "Make a clean black card with a large title, a photo and a violet open button."
3. Optionally choose a local photo.
4. Choose a size preset and tap Generate with AI.
5. Tap Add Android widget and confirm the launcher prompt.
6. Resize the widget on your home screen as needed.

For a shortcut, tap Create home-screen shortcut and approve the launcher's pin request.

## Safety and limitations

AI returns a validated JSON design, not executable Android code. The MVP renders a native link card with one tap action; it does not yet generate arbitrary interactive mini-apps. Some websites block metadata/image requests; use a local image when that happens. Keep your Gemini API key private.

## Project layout

- MainActivity.kt — URL, prompt, API key, image and layout controls.
- GeminiClient.kt — AI request and JSON parsing.
- LinkReader.kt — webpage metadata extraction.
- LinkWidgetProvider.kt — native widget display and link action.
- WidgetConfigureActivity.kt — widget setup.
- .github/workflows/android.yml — APK build and artifact upload.
