# Release notes

## v0.1-alpha public snapshot

This is an experimental public snapshot of a personal Rokid glasses AI input prototype.

It is shared for research, experimentation, and developer reference only. It is not a polished consumer app, not an official Rokid product, and not affiliated with Rokid, Google, Gemini, Gmail, or Google Workspace.

## What works in the original test environment

- Text input on Rokid glasses through a Bluetooth keyboard.
- Text input from the companion Android phone app to the glasses app.
- Gemini API requests from the glasses app.
- Gemini responses displayed on the Rokid glasses screen.
- Phone-side calendar lookup through Android calendar permissions.
- Recent mail summary through Android notification access.
- Basic conversation logging in the companion phone app.
- A monochrome mascot/assistant face on the glasses display.
- Basic local cooldown handling for Gemini `429` and `503` responses.

## Important disclaimer

This release is provided as-is, with no warranty of functionality, stability, compatibility, data accuracy, availability, or fitness for any particular purpose.

Do not rely on this software for safety-critical, medical, legal, financial, emergency, professional, or production workflows. AI responses may be incomplete, incorrect, delayed, hallucinated, or unavailable.

Users are responsible for their own API keys, billing, device permissions, network configuration, data privacy, and compliance with applicable laws and service terms.

## Environment sensitivity

The apps were tuned against one developer setup. Other environments may fail or behave differently depending on:

- Rokid glasses model, firmware, launcher behavior, and ADB access.
- Android phone model and OS version.
- Google Play services and Android speech recognition availability.
- Wi-Fi, tethering, router isolation, captive portal, firewall, or local network restrictions.
- Whether the phone and glasses can reach each other over the local network.
- Android calendar sync state and calendar permissions.
- Notification listener access for mail summaries.
- Gemini API key quota, billing, selected model, and request pacing.

The companion phone app exposes a small local HTTP server for the glasses app. Some Wi-Fi networks or tethering modes may prevent local devices from reaching that server.

## Gemini API quota, billing, and rate limits

Gemini API usage is subject to Google-side quotas, billing, model availability, safety systems, rate limits, and transient service errors.

Known symptoms include:

- `429` rate limit or quota errors.
- `503` temporary service errors.
- Long waiting periods between prompts.
- Failure after repeated or long requests.
- Different behavior between free quota, trial billing, and paid billing.

This project includes local cooldown logic, but it cannot bypass Gemini API limits. For practical use, expect to tune the model, prompt length, retry timing, and request frequency.

## Voice input limitations

Voice input is especially experimental.

The project avoids automatically sending failed speech input to Gemini audio transcription because that can quickly increase Gemini requests and trigger `429` errors.

Speech recognition can fail because of:

- phone microphone permission issues
- Android speech service availability
- network requirements of the speech recognizer
- injected-audio limitations on some Android devices
- glasses microphone/recording behavior
- noisy environments or short utterances

If voice input fails, text input from the phone app or Bluetooth keyboard is currently the more reliable path.

## Calendar and Google Workspace limitations

Calendar lookup currently depends on the Android Calendar Provider exposed to the companion phone app. It is not a complete Google Workspace API integration.

This means:

- events must be synced to the phone calendar
- the phone app needs calendar permission
- results depend on local Android calendar data
- search/ranking may still need tuning
- broad or vague queries may return irrelevant events

Mail support is currently based on Android notification access, not full Gmail or Workspace mailbox access. It can summarize recent visible notifications, but it cannot guarantee complete mailbox search.

## Privacy and secrets

This public snapshot should not include personal API keys, OAuth secrets, generated signing keys, personal calendar data, mail logs, ADB dumps, or screenshots containing private information.

Before publishing or forking, re-check:

- `README.md`
- `docs/PRIVACY.md`
- `docs/SECURITY.md`
- `docs/PUBLISHING_CHECKLIST.md`

Users should provide their own Gemini API key and grant Android permissions only if they understand what the app does.

## Recommended release label

Use an alpha label such as:

```text
v0.1-alpha
Experimental developer preview. No stability guarantee.
```

Avoid presenting this as a finished app. A safer description is:

```text
An experimental Rokid glasses AI input bridge for developers, using a companion Android phone app and the Gemini API.
```
