# Auction Search Watch — v1.4.2.1

A v1.4.2-based refresh for Android and Chrome. See [README.txt](README.txt) for installation, safeguards, settings transfer, and build instructions.

- Android: `app/` (Gradle).
- Chrome: `chrome/` (Manifest V3).
- GitHub Actions: builds both editions, including the offline postal data. The Android APK is unsigned; privately sign it with the retained signing key.
- Sync is a manual JSON settings transfer between editions, not a cloud service.
