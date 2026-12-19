AUCTION SEARCH WATCH — 1.3.1
Startup crash repair for Android 14/15 and newer.
- Added required ACCESS_NETWORK_STATE permission.
- Background scheduling failures are handled and displayed instead of crashing.
- Do not schedule on startup when there are no searches.
- All existing search and notification features preserved.

This source includes a GitHub Actions cloud build workflow.
A private repository with Actions enabled can build the APK using GitHub's hosted runner.
The workflow builds a debug APK signed for personal testing.
It verifies the debug signature and uploads the installable APK as a downloadable artifact.
A release APK must be signed with the same private key for future upgrades.
A freshly signed APK with a different certificate cannot update the installed version; do not uninstall if you need to preserve local data.

This project has been inspected but not compiled or run in this environment.
