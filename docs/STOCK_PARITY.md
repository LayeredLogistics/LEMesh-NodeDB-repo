# MeshHorizon vs stock Meshtastic Android

This is the daily-driver parity audit for LEMesh Horizon (`us.lemesh.nodedb`) against the stock Meshtastic Android client. The goal is one pocket node and one app. Horizon keeps its RF planning tools; this list covers what a person needs to leave the stock client behind.

Classifications:

- **Must-have**: required before Horizon can be the only Meshtastic app on the phone.
- **Nice-to-have**: useful, but a daily user can live without it for a while.
- **Skip**: out of scope for this product, or already covered better by Horizon's planner tools.

## Gap list

| # | Area | Horizon today | Class | Notes |
|---|------|---------------|-------|-------|
| 1 | BLE pairing, reconnect, foreground service | Implemented: scan/bond, 3-phase reconnect, `connectedDevice` foreground service | Must-have | Already present. Keep reconnect and FGS behavior. |
| 2 | Full `want_config` handshake | Handshake retains device, position, power, network, display, LoRa, Bluetooth, security, channels, metadata, and module configs for editing. | Must-have | Connected-radio settings sheet edits the retained sections. |
| 3 | Messaging | Channel chats, DMs, unread counts, ACK/routing receipts, retries, notifications with quick reply, emoji tapbacks | Must-have | Conversations were already threaded with delivery status and retry. Tapbacks are now sent and shown. |
| 4 | Node list and details | Directory, inspector, favorites, telemetry history | Must-have | Already a daily-driver surface. |
| 5 | Position sharing and map | Live map, GPS tracks, phone location share to the radio, fixed-position set/clear | Must-have | Phone GPS can be sent to a GPS-less radio, and fixed position can be set or removed. |
| 6 | Waypoints | Send, receive, list, map markers, expiry | Nice-to-have | Waypoints persist locally and expire. |
| 7 | Channel management | Channel QR/URL import and export, profile clone to the connected radio | Must-have | Primary/secondary slot editing UI is still thinner than stock. Follow-up. |
| 8 | Device configs | Connected-radio sheet shows and edits device, position, power, network, display, LoRa, and Bluetooth sections | Must-have | Every handshake config section is retained and shown. Writable controls cover the daily fields. |
| 9 | Module configs | Connected-radio sheet edits MQTT and toggles neighbor info, range test, store-and-forward, serial, external notification, detection sensor, and paxcounter | Must-have | Canned-message contents stay on the radio; the sheet shows whether that module config was received. |
| 10 | PKI, security config, admin keys | Public key, hidden private key, admin-key list, managed mode | Must-have | Admin keys can be added from the security section. |
| 11 | Remote admin | Session-passkey + PKI/admin-channel flow, get/set, owner, reboot, traceroute, position request, routing-error explanations | Must-have | Implemented in this round. |
| 12 | Traceroute | Request, HUD, history replay, forward/return map plot, per-hop SNR, unplaced-hop badges, hop count and RTT | Must-have | Implemented as a map experience in this round. |
| 13 | Reboot / shutdown / factory reset / NodeDB reset | Connected-radio maintenance actions with confirmation dialogs | Must-have | Shutdown, factory reset config, factory reset device, and NodeDB reset require confirmation. |
| 14 | Owner long and short name | Connected-radio settings can set owner | Must-have | Local owner editing uses the admin path. |
| 15 | Config import/export | Radio profiles, channel URL/QR | Must-have | Already present. |
| 16 | Firmware version and update guidance | Installed version, update guidance, and Meshtastic web flasher link | Must-have | Full OTA remains a follow-up. |
| 17 | USB / serial | USB host serial PhoneAPI framing | Nice-to-have | CDC/bulk USB radios can be opened from radio settings. Hardware confirmation is still needed. |
| 18 | NodeDB hygiene | Room upsert/dedupe by node number. Stale unfavorited nodes older than 30 days are pruned on startup. Favorites, self, edited, and virtual nodes stay. | Must-have | Implemented in this round for a clean-start NodeDB. |
| 19 | Other daily conveniences | Widgets, foldable layouts, drive test, range test, telemetry | Nice-to-have | Planner tools stay. Stock-only extras such as canned-message UI can follow. |

## What this round implemented

- Remote admin that actually talks to the mesh: PKI DM, legacy `admin` channel, session passkey, get/set config and module config, set owner, reboot, traceroute, position request, timeouts, and errors such as an unauthorized admin key.
- Traceroute as a map experience: forward and return paths, GPS hop placement, bidirectional SNR, hop count, timing, unplaced hops, history replay.
- Map styles for night, clean light, satellite, hybrid, topo, and high-contrast outdoor, with keyless fallbacks and attribution.
- Node clustering at lower zooms, label collision handling, labels hidden when zoomed out, and layer toggles in a bottom sheet.
- Stale NodeDB pruning for a clean start.

## Remaining daily-driver round

This round adds the connected-radio settings sheet, security and admin-key display, maintenance confirmations, waypoints, tapbacks, phone location sharing, fixed-position admin, firmware update guidance, and USB serial PhoneAPI framing.

## Still missing for a full stock replacement

- Full in-app firmware OTA / DFU. The app shows the installed version, update guidance, and a link to the Meshtastic web flasher.
- Richer channel-slot editor (PSK, uplink/downlink) beyond QR/URL import.
- USB serial has been implemented for CDC/bulk radios, but it still needs hardware confirmation on a pocket node.

## Follow-ups deliberately deferred

- Firmware OTA flasher.
