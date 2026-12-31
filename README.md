# LinkWidget Studio

Create custom, responsive Android home-screen widgets from a natural-language description.

Paste a webpage link, describe what you want to see, choose a template or let Gemini choose, and optionally add an image. Gemini returns a constrained JSON design; the app renders it with native Jetpack Glance components. AI-generated content is never executed as code.

## Widget templates

- **Text** — headline, supporting text and a primary link.
- **Image** — image-led card with a title and caption.
- **Metric** — large number or value with a label.
- **Progress** — percentage and progress indicator.
- **List** — concise, scannable items.
- **Quick actions** — up to three links, accepted only when their URLs exactly match the source URL or URLs the user typed in the prompt.
- **Clock** — device-local time and date, refreshed by Android's widget update cycle.
- **Calendar** — device-local date and user-supplied agenda items.
- **Media cover** — album/podcast-art style card that opens the supplied source. It is not a playback controller.

## Responsive design

The renderer uses Jetpack Glance with responsive size buckets and checks the available widget dimensions to adjust typography and content density. Users can resize widgets on their launcher. The design follows Android's canonical patterns for text, image, list, and action widgets and supports per-widget colors.

## Create a widget

1. Paste a public webpage URL.
2. Describe the widget in natural language.
3. Choose **AI chooses automatically** or select a template.
4. Optionally select an image from the phone.
5. Choose a density preference and tap **Generate widget with AI**.
6. Tap **Add widget to home screen** and confirm the launcher prompt.
7. Resize the widget on the home screen as needed.

The widget is stored per instance after it's added, so creating another widget later does not overwrite the content of the first one.

## Gemini setup and API key security

1. Create a Gemini API key in [Google AI Studio](https://aistudio.google.com/api-keys).
2. Paste it in the app and tap **Save key securely**.
3. The app encrypts the key with AES-256-GCM. The encryption key is generated and held by Android Keystore; only ciphertext and the IV are stored in private app preferences.
4. Tap **Forget key** to delete the encrypted value and the Keystore key.

The app sends requests directly from the phone to Google's Gemini API over HTTPS. The API key is not included in this repository and is not sent to a LinkWidget server. Local encryption protects the saved value at rest, but cannot make a key impossible to extract from a rooted or otherwise compromised phone. Keep API quotas and key restrictions enabled where available.

A Gemini consumer subscription and Gemini Developer API usage are separate. API availability, rate limits and billing depend on the API project.

## Gemini reliability

The app uses the Gemini `generateContent` API with JSON output mode. Temporary HTTP 429, 500, 502, 503 and 504 responses receive bounded retries with backoff. A client-side timeout is retried once. This reduces avoidable failures but cannot guarantee Google's free-tier availability during provider overload or poor connectivity.

## Build an APK from a phone

1. Open the repository's **Actions** tab.
2. Select **Android build** and run the workflow, or let a commit trigger it.
3. Download the `linkwidget-debug-apk` artifact for development builds, or install `widget-studio.apk` from the latest Release for the persistent-signature update channel.
4. Extract the debug artifact ZIP before installing. The published Release APK is a signed installable APK.

## In-app updates

The app checks the latest public GitHub Release when it opens and every 15 minutes while it remains in the foreground. When a newer signed APK is published, the Start screen shows an **Update available** card. Tapping **Update now** downloads the APK and opens Android's installer; Android still asks the user to confirm installation.

For every successful push/workflow run on `main`, the workflow builds a release APK signed with the persistent app key and publishes it as the latest GitHub Release. The debug APK artifact remains available for development, but it is not the update channel.

### One-time repository setup

1. Open **Settings → Secrets and variables → Actions** in this repository.
2. Create a repository secret named `WIDGETS_KEYSTORE_PASSWORD`.
3. Use the signing password supplied to the repository owner. The corresponding PKCS#12 keystore is encrypted in `signing/widget-studio-signing.p12.enc.b64`; the password is not stored in the repository.
4. Run **Actions → Android build → Run workflow** once. After the signed release is published, install the `widget-studio.apk` asset from the latest Release.

**Important migration note:** Older debug APKs were signed with runner-generated debug certificates, which can differ between workflow runs. Android only installs an in-place app update when the signing certificate matches. The first installation of the persistent-signature release may therefore require one final uninstall/reinstall of an older debug build. Uninstalling clears that old app's local API key and saved widget designs, so make sure you can re-enter your Gemini key before migrating. After that one-time migration, future successful workflows can be installed from the in-app update card without uninstalling the app.

The in-app installer uses Android's standard package installer. On first use, Android may ask you to allow Widget Studio to install APK updates from this source; the user must approve the install.

## Current limitations

- The AI returns a safe, validated design schema; it does not create arbitrary executable Android code.
- Clock/date templates use the device's local time and date. Agenda items and metrics must be provided by the user; the app does not fabricate live data.
- The media template is an artwork/shortcut card, not a Spotify or system media-session controller.
- Website previews may fail when a site blocks metadata or image requests; selecting a local image is the fallback.
- Exact visible layout can vary by launcher and screen size, so widgets should be previewed on the target device.

## Main implementation files

- `MainActivity.kt` — creator UI, template selector, key controls and pin request.
- `ApiKeyVault.kt` — AES-GCM encryption backed by Android Keystore.
- `GeminiClient.kt` — structured Gemini request, retry handling and output validation.
- `WidgetDesign.kt` — widget schema and per-widget persistence.
- `LinkGlanceWidget.kt` — adaptive Glance template renderer.
- `GlanceWidgetReceiver.kt` — Android widget receiver.
- `LinkReader.kt` — webpage metadata extraction.
- `.github/workflows/android.yml` — debug APK build.
