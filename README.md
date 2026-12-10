# JARVIS AI: Stage 2

Stage 1 (holographic interface) plus:
- Gemini brain via the official REST API (text chat)
- Settings screen: paste your Gemini API key, choose a model, test the connection
- Session memory: the last 20 turns are sent with each request; clear it from Settings
- Errors handled: no key, no internet, timeouts, invalid key, rate limit, empty replies

Still to come: voice input and speech (Stage 3), app launching (Stage 4),
Termux (Stage 5), app builder (Stage 6), persistent memory and settings (Stage 7).

## Gemini setup
1. Open aistudio.google.com/apikey and create a key.
2. In JARVIS, tap SETTINGS, paste the key, tap SAVE, then TEST.
3. If you see "Model not found", change the model name to one listed in Google AI Studio.

The key is saved in app-private storage on the phone only. It is never written into the APK or this project.
