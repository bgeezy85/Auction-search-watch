# Auction Search Watch — v1.4.2.4

An Equip-Bid-only v1.4.2-based refresh for Android and Chrome. See [README.txt](README.txt) for installation, safeguards, settings transfer, and build instructions.

- Android: `app/` (Gradle).
- Chrome: `chrome/` (Manifest V3).
- GitHub Actions: builds both editions, including the offline postal data. The Android APK is unsigned; privately sign it with the retained signing key.
- Automatic sync is opt-in through your own HTTPS server; see [sync-server setup](sync-server/README.md). Manual JSON transfer remains available.
