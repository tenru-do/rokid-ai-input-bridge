# Rokid AI Input Bridge

> [!CAUTION]
> **Deprecated / 非推奨:** この旧版のスマホ–グラス間ローカルHTTPブリッジには共有トークン認証がありません。新規利用・再配布は避け、認証を追加した後継版 [電脳秘書ロキ](https://github.com/tenru-do/dennou-hisho-loki) を使用してください。旧版を使う場合も、公衆Wi-Fiではなく信頼できる個人LANだけに限定してください。

Experimental Android apps for using a Rokid glasses device as a keyboard/voice-driven Gemini assistant.

This project is a cleaned public snapshot of a personal prototype. It is not an official Rokid product and is not affiliated with Rokid, Google, or Gemini.

## What this does

- Accepts text input on Rokid glasses from Bluetooth keyboards and a companion phone app.
- Sends prompts to the Gemini API from the glasses app.
- Shows Gemini answers on the glasses display.
- Reads calendar events and recent mail notifications through the companion phone app.
- Keeps a simple phone-side conversation log.
- Displays a monochrome mascot face on the glasses display.
- Provides a small manager launcher app for opening related Rokid settings/apps.

## Repository layout

```text
glass-app/     Android app for Rokid glasses
phone-app/     Android companion app for calendar, mail notifications, phone input, logging, and speech helper endpoints
manager-app/   Small helper/launcher app for Rokid-side management actions
docs/          Notes for setup, privacy, and known limitations
```

## Current status

This is a prototype. It works in the original developer environment, but it is not packaged as a polished Gradle project yet.

It still needs tuning. In particular, Gemini API quota/billing and request pacing matter a lot. Without sufficient Gemini API quota or billing support for the selected model, users may see frequent `429` errors.

Read the release notes before trying the apps:

- `RELEASE_NOTES.md`

Important limitations:

- The source is intentionally minimal and may require manual Android SDK build steps.
- Some behavior depends on Rokid OS and device firmware behavior.
- Gemini API quota, billing, and rate limits still apply.
- Gemini `429` errors can occur frequently if the API key has insufficient quota/billing or if prompts are sent too quickly.
- Calendar access requires Android calendar permissions on the phone.
- Mail support currently uses Android notification access, not full Gmail mailbox access.
- Voice input behavior may depend on the phone/glasses microphone stack and Android speech services.
- Google Workspace integration is not a full server-side Workspace/Gmail API integration. Calendar/mail behavior depends on data exposed locally to the companion phone app.
- Network behavior depends heavily on Wi-Fi/tethering/router settings. Some networks may block the phone-side local HTTP server used by the glasses app.
- This is not suitable for safety-critical, medical, legal, financial, emergency, or production use.

## Secrets and personal data

No Gemini API key is included in this public snapshot.

Users must provide their own:

- Gemini API key
- Android permissions
- Google/Calendar configuration on their own phone
- Notification access for mail summary support

Do not commit:

- API keys
- OAuth client secrets
- generated APK signing keys
- personal calendar/mail logs
- ADB dumps
- screenshots containing personal information

See also:

- `docs/PRIVACY.md`
- `docs/SECURITY.md`
- `docs/PUBLISHING_CHECKLIST.md`
- `docs/ASSETS.md`
- `docs/BUILDING.md`
- `docs/KNOWN_LIMITATIONS.md`
- `RELEASE_NOTES.md`

## Apps

### Glass app

Path: `glass-app/`

Main package:

```text
com.example.rokidkeyboardbridge
```

Responsibilities:

- UI for Rokid glasses
- Bluetooth keyboard text entry
- Gemini API request/response handling
- phone companion polling
- schedule/mail/news delegation
- mascot display
- local cooldown handling for Gemini 429/503 errors

### Phone companion app

Path: `phone-app/`

Main package:

```text
com.example.rokidgeminisecretary
```

Responsibilities:

- phone-side input/control UI
- local HTTP endpoints for the glasses app
- calendar event lookup
- recent mail notification summaries
- conversation log
- custom instruction editing
- optional speech recognition helper

### Manager app

Path: `manager-app/`

Small helper app intended to launch or assist common Rokid-side management actions.

## License

No open-source license has been selected yet. This snapshot currently uses an all-rights-reserved placeholder license.

Before publishing publicly, choose a license such as MIT or Apache-2.0 if you want others to reuse the code.

## Trademark notice

Rokid, Gemini, Google, Android, Gmail, and related names are trademarks of their respective owners. This repository is an independent experiment.
