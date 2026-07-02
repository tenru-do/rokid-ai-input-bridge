# Security policy

This is an experimental personal prototype.

## Reporting issues

If this repository is published, use GitHub Issues for non-sensitive bugs. For sensitive security issues, configure GitHub private vulnerability reporting before accepting reports.

## Sensitive configuration

Never commit:

- API keys
- OAuth credentials
- signing keys
- calendar dumps
- mail logs
- notification logs
- personal screenshots

## Local network server

The phone companion app exposes local HTTP endpoints for the glasses app. Use only on trusted local networks. Do not expose the phone app server to the public internet.
