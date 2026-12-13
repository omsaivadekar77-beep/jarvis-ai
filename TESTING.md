# JARVIS AI: Test and release checklist

## 1. Automatic checks (run on every push)
GitHub Actions runs unit tests first, then builds the APK:
- CommandRouterTest: wake word, app open phrases (English, Hindi, Marathi), Termux scripts, app builder, notes, yes/no, payment-app detection
- SecretFilterTest: passwords and API keys are refused

If a test fails, the build stops. Open the run, download "unit-test-report", and send me the failing test name.

## 2. First launch on the Galaxy F13
- [ ] App opens and shows "JARVIS online. How may I assist you?"
- [ ] Microphone permission prompt appears; allowing it turns the Microphone status to Permitted
- [ ] Core animates in idle state; battery, RAM, network values update every few seconds

## 3. Gemini
- [ ] Settings > paste key > SAVE > TEST shows "Gemini connected"
- [ ] Typed question gets a short answer in the command log
- [ ] Remove the key and ask a question: a clear "No Gemini API key" message appears
- [ ] Turn off Wi-Fi and mobile data, then ask a question: "No internet connection" appears

## 4. Voice
- [ ] TEST VOICE in Settings speaks
- [ ] Tap the mic, say "what is the capital of France": caption appears, reply is spoken
- [ ] STOP interrupts speech
- [ ] CONVO ON: after a reply, listening starts again automatically
- [ ] Deny microphone permission: an error message appears instead of a crash

## 5. App launching
- [ ] "Open Settings" opens Android Settings
- [ ] "Open YouTube" (or any installed app) opens it
- [ ] "Open PhonePe" (or another payment app) asks CONFIRM/CANCEL first
- [ ] APPS screen search finds an app and launches it

## 6. Termux (only if you use it)
- [ ] TERMUX screen shows Termux installed, run permission granted
- [ ] TEST shows the status output in the command log
- [ ] Without the run permission: a clear message appears, nothing crashes

## 7. App builder
- [ ] "Create a calculator app" creates a project and shows it in BUILDER
- [ ] RUN PREVIEW asks for confirmation, then shows the calculator
- [ ] EXPORT ZIP asks for confirmation, then opens the share sheet
- [ ] Paste a fake error into ERROR LOG and tap FIX WITH JARVIS: files update

## 8. Memory and privacy
- [ ] "Remember that my favourite colour is green" is saved; MEMORY screen lists it
- [ ] "Remember my password is 1234" is refused
- [ ] Close JARVIS completely and reopen: the conversation is still there
- [ ] Turn off "Remember conversation": the saved transcript is deleted
- [ ] CLEAR ALL MEMORY needs a second tap

## 9. Stress and recovery
- [ ] Rotate the phone: nothing is lost
- [ ] Switch to another app and back: JARVIS keeps its state
- [ ] Use split screen: layout stays usable
- [ ] Leave the app idle for 10 minutes: battery drain is small

## Release
- The debug APK from GitHub Actions is for personal use. Install it by allowing installs from your browser or file manager.
- A signed release APK (for Play Store or sharing with others) needs a signing key. Ask me when you want it.
