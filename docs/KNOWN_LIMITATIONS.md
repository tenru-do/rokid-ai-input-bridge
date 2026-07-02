# Known limitations

This project is still an experimental prototype and needs more tuning before it can be considered stable.

## Gemini API quota and billing

The glasses app uses the Gemini API directly from the app. If the API key has no billing/quota available, or if prompts are sent too quickly, Gemini may return frequent `429` errors.

In practice, users should expect to need:

- a valid Gemini API key
- billing/quota enabled where required by the selected Gemini model
- conservative pacing between requests
- a lower-cost/faster model for daily use
- additional retry and cooldown tuning

The app includes local cooldown handling for `429` and `503`, but this is only a mitigation. It does not remove Gemini-side rate limits.

## Still needs tuning

Areas that still need refinement:

- voice input reliability
- phone-to-glasses network discovery
- outdoor/tethering behavior
- Gemini model selection
- long prompt handling
- proactive AI behavior
- mascot expression selection
- calendar search ranking
- mail notification summarization
- Gradle/reproducible build setup

Use this repository as a research prototype, not as a finished product.
