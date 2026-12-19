# Personal automatic settings sync

Run Node.js 20+ on a trusted server you control. The service uses a single private shared access token; never put it in Git or share it publicly. Use a random token of at least 32 characters from your password manager. Set AUCTION_SYNC_TOKEN through your service manager's private environment and run `node sync-server/server.mjs` from the repository root. Set AUCTION_SYNC_FILE to a private, persistent file if desired.

The service binds to localhost:8787. Put it behind your own HTTPS reverse proxy with a valid certificate and route only /v1/sync to the service. Do not expose the HTTP listener publicly. Enter the HTTPS base URL and the same token in both clients' Sync settings and enable automatic sync.

Only validated ordinary-goods keyword groups, theme and ZIP/radius are sent. A new device receives new searches in paused mode. Existing result history, login/session information, notifications, monitoring status, and custom website filters remain local. Sync is additive: deleting or renaming a search locally does not delete/rename copies on the other device; a deleted search can be imported again when sync is enabled. Disable sync before removing a search locally permanently, or reset the shared profile on the server while both clients are disconnected.

Chrome synchronizes at startup and periodically, plus after changes; Android syncs while open and requests periodic background work subject to OS scheduling. The user can also press Sync now. An unreachable endpoint leaves local data intact. A newly connected client initially receives the existing shared theme/radius. Subsequent settings follow the most recently received local edit; searches merge without duplicating matching keywords.
