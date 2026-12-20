AUCTION SEARCH WATCH 1.4.2.13 (ANDROID AND CHROME)
Personal installation ID com.baprecision.auctionwatch.personal.
Install with the retained personal signing key to preserve saved searches.

This edition supports Equip-Bid only. On upgrade the removed site's saved
shortcuts are discarded, including legacy entries sent by the sync server;
existing Equip-Bid search IDs and results stay on this device.

Equip-Bid: monitor permitted public searches; explicit access denial pauses
monitoring rather than attempting to bypass restrictions. All keyword topics
are supported, including firearms, ammunition and other previously excluded
categories. Manual and background checks use an internal WebView, follow
ordinary available search pages, and retain prior baselines on incomplete
scans. Search area filters apply to app results/alerts using approximate
offline US postal/city centroid distance. Results have main photos when
provided, auction-house grouping, distance/title sorting, site location and
new-match indicators.



V1.4.2.4 REFRESH
Based on the original v1.4.2 commit; the later safeguards are retained.
Keyword filtering, including the broad-thermal household filter, is removed:
every reported result is kept. Android versionCode 20 preserves upgrade
compatibility with previous personal APKs when signed with the same private key.
Dark appearance defaults to dark for new preferences; choose System or
Light from Settings. Search entry is collapsible; existing searches and
results are retained. Result rows and distances are cached and reused;
network scans are not accelerated or given additional privileges.

For manual backup, use Sync > Export settings file on either device, move the JSON to the
other device, then use Sync > Import settings file. Saved
keywords are merged paused, and the theme and ZIP/radius settings are
transferred. Existing search history remains local. Manual files remain available as a backup. Automatic sync is available with a personal HTTPS server; see sync-server/README.md. It merges new keywords and shares theme/radius only.

The Chrome extension source is under chrome/. GitHub Actions generates
the offline postal index and builds the installable Chrome ZIP plus an
unsigned Android APK. The Chrome source folder needs the generated geo/
assets before installation. Android must be signed using the original
private key; never upload it to the repository.
