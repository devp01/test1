# Rider Voice (Android MVP scaffold)

Reads allowlisted delivery-app notifications, sends the text to your backend for translate-and-parse,
speaks the result in the rider's language, and offers tap-to-speak phrases for customers.

## Run
1. Open this folder in Android Studio (it creates the Gradle wrapper and syncs).
2. Run on a real phone (emulators have poor TTS voice support).
3. In the app: grant notification access, set battery to unrestricted, pick a language, add the
   delivery app package name(s) (`adb shell pm list packages | grep <name>`).
4. Use "Send a test message" to exercise the pipeline without a real delivery app.

## Backend
Set `BACKEND_URL` in `app/build.gradle.kts`. Contract:
- POST `{"text": "...", "language": "hi|ur|ar|ml"}`
- Returns the JSON schema from the design: message_type, spoken_text, display_text, fields{...},
  critical_fields_present[], needs_confirmation, confidence.
Without a URL the app shows the original text and does not speak (it never guesses a translation).

## Next steps
- Backend (Cloud Run / Functions) with the LLM prompt and JSON validation.
- Replace phrase TTS with cached cloud audio; native-speaker review of all phrase strings.
- Device-token auth on the backend call; Play Store notification-access disclosure.
