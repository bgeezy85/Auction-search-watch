AUCTION SEARCH WATCH 1.4.1 (ANDROID)
Personal installation; app ID com.baprecision.auctionwatch.personal.
This package ID is intentionally different from the v1.3.1 debug APK so both
can coexist without requiring removal of the older app or its saved searches.
Data is separate; saved searches must be re-entered in 1.4.1.
For future updates use this same personal app ID and its retained signing key.

All checks run in an internal WebView, not in visible browser tabs. Manual
checks start immediately while the app process is running; automatic jobs use
Android JobScheduler. Each site follows its ordinary Next control until the
last readable results page. The initial baseline is only saved after a whole
scan completes. A failed or interrupted scan retains the previous baseline.
Temporary network/timeout errors are retried once per queue pass; denied or
restricted pages are not bypassed. Android can stop/delay background work; the
unfinished job remains queued and starts that search again when resumed.
Large searches may take a long time. All results from completed scans are
available in paginated groups of 50; no three-page cap.
Use the Github workflow to compile, then sign using the private signing key
outside GitHub. Never put the signing key or password in this repository.

1.4.1: full-screen results with large cards, source and new indicators, auction-house grouping, nearest and title sorting, text and source filters. Enter a five-digit US ZIP and optional mile radius (50 by default). The radius is applied to displayed matches and notifications, not to network pagination. The full scan is retained for optional viewing outside the area or without a known location. Distances are approximate straight-line distances using offline GeoNames US postal/city centroids. No precise user location permission or geocoding calls; see asset attribution for data source and date limitations.

1.4.2: Public main listing images shown in result cards, loaded privately on demand using HTTPS with size and safety checks; no photo is shown if unavailable. Prominent auction-house section headers and tap-to-enlarge photo previews. Results and filters are retained on upgrade.
