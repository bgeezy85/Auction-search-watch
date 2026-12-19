AUCTION SEARCH WATCH v1.4.2.1 — Chrome
=================================
Chrome edition with dark/light/system appearance, improved home tabs, and optional automatic settings sync.

UPGRADE (preserves saved searches)
1. Extract the ZIP.
2. Open chrome://extensions in your Chrome browser and turn Developer mode on.
3. Find the existing Auction Search Watch extension. Use its existing unpacked folder.
4. Copy the CONTENTS of the extracted Auction_Search_Watch folder into the existing
   unpacked folder, replacing matching files. Keep the old folder path; don't remove
   the installed extension or load a second copy.
5. Click Reload on the extension's card, then open/pin the extension.
For a new installation, extract the ZIP and click Load unpacked. Choose
the Auction_Search_Watch folder containing manifest.json.

FEATURES
- Save up to 100 search groups; choose both sites or one website. Each dual-site
  group counts as a single saved search.
- Full results dashboard: click Open full results dashboard or Results on a group.
- Large main listing photos (when available); click to enlarge.
- Distinct auction-house sections, item counts, location, website and New badge.
- Sort by auction house, nearest distance or item title; filter by keyword/site.
- Optional US ZIP and radius (50 mile default), stored locally. New-match notifications
  and badge counts respect the radius. Unknown and outside-radius items can be viewed
  separately. Distances are estimated straight-line distances from postal/city centers.
- Clear New for a search or all searches without removing saved results.
- Independent monitoring and notifications switches.
- Equip-Bid follows its normal readable pagination, with progress and page count.
  A complete scan establishes a baseline; incomplete scans keep previous results.
  A previous three-page partial baseline is expanded silently on the first complete check.
- HiBid one-tab manual review: open the Review HiBid searches dashboard. Click a
  search or Open next unreviewed search; this reuses the designated HiBid tab
  whenever it still exists and is on HiBid. Return to the dashboard and click
  Mark reviewed after checking it yourself. Reset review marks to start a new round.
  No email setup, page extraction, background HiBid checks or access-control bypass.
  Existing saved HiBid search links are retained. HiBid results stay on its website.
- Checks run while Chrome is open using one temporary inactive tab. A tab may remain
  open while scanning. Access restrictions stop automatic checks. Large searches can
  take time, and Chrome or a site change can interrupt a scan. No bypass is attempted.
- Ordinary-goods only. Regulated weapons and ammunition are excluded. No automated
  bids, purchases, credential collection or external tracking.
- Website changes or missing listing information can prevent photos, locations, or scans.
- Tested with local synthetic ordinary-goods records. Live auction-site access and
  continuous monitoring depend on your installed browser and the sites.

Postal data attribution: see geo/geo_attribution.txt.

NEW IN 1.4.2.1
- Search overview with dedicated Searches, Settings and Sync tabs.
- System, light or dark appearance for popup and results.
- Responsive result cards: smaller pages, asynchronous image decoding and cached result
  models; no result-card redraw during unchanged scan progress.
- Cross-device settings transfer: export auction-watch-settings.json from the Sync tab,
  move the file to the other device, and import it. Android v1.4.2.1 supports this format.
  Transfers ordinary-goods saved keyword searches, ZIP radius and theme only.
  Imports merge new keywords paused; results, history and credentials are never copied.
  Filters specific to each auction website are not transferred. Automatic sync is available after configuring your personal HTTPS server, using the same token on both devices. See sync-server/README.md in the source repository.
