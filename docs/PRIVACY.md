# Privacy notes

This prototype can touch sensitive user data. Treat it as a local personal assistant, not as a finished consumer product.

## Data handled

Depending on enabled features, the apps may process:

- typed prompts
- voice transcripts or recorded audio snippets
- Gemini responses
- calendar event titles, times, and locations
- recent mail notification sender/subject/snippet information
- local conversation logs shown in the phone app

## What is not included in this repository

This public snapshot should not contain:

- Gemini API keys
- OAuth credentials
- access tokens
- refresh tokens
- personal calendar data
- personal mail data
- generated APKs
- debug keystores
- ADB dumps or screenshots from a personal device

## Third-party services

Gemini requests are sent to Google Gemini API endpoints using the user's own API key. Review Google's terms and privacy documentation before using this with personal data.

## Mail support

Mail support is based on Android notification access. It is designed to summarize visible notification information, not to read an entire Gmail mailbox.

## Calendar support

Calendar support uses Android calendar provider permissions on the phone. Users should grant access only if they understand that calendar event metadata may be shown on the glasses and may be included in prompts sent to Gemini.
