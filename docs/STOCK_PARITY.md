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
| 2 | Full `want_config` handshake | Handshake runs and stores device, LoRa, telemetry, channels, metadata, NodeDB. Other config sections are received on the wire but not all retained for editing. | Must-have | Local radio still lacks a full settings editor for every section. Follow-up. |
| 3 | Messaging | Channel chats, DMs, unread counts, ACK/routing receipts, notifications with quick reply | Must-have | Quick reply from the notification shade is present. Emoji tapbacks are still missing. |
| 4 | Node list and details | Directory, inspector, favorites, telemetry history | Must-have | Already a daily-driver surface. |
| 5 | Position sharing and map | Live map, GPS tracks, incoming radio positions, remote position request | Must-have | Map styles, clustering, and attribution were tightened in this round. Sending the phone's location to a GPS-less radio, and fixed-position admin, are still follow-ups. |
| 6 | Waypoints | Not implemented | Nice-to-have | `WAYPOINT_APP` send/receive can wait until messaging and admin are solid. |
| 7 | Channel management | Channel QR/URL import and export, profile clone to the connected radio | Must-have | Primary/secondary slot editing UI is still thinner than stock. Follow-up. |
| 8 | Device configs | Remote admin can get/set role, hop limit, TX power. Local clone writes device + LoRa. | Must-have | Position, power, display, Bluetooth, and network editors for the connected radio are still follow-ups. |
| 9 | Module configs | Telemetry intervals on remote admin; MQTT is fetched. Other modules are not edited. | Must-have | MQTT, neighbor info, canned messages, range test, store-and-forward, serial, external notification, detection sensor, and paxcounter editors remain follow-ups. |
| 10 | PKI, security config, admin keys | Node public keys are stored. Remote admin uses PKI when a destination key is known. | Must-have | Viewing/editing the security config and admin-key list is still a follow-up. |
| 11 | Remote admin | Session-passkey + PKI/admin-channel flow, get/set, owner, reboot, traceroute, position request, routing-error explanations | Must-have | Implemented in this round. |
| 12 | Traceroute | Request, HUD, history replay, forward/return map plot, per-hop SNR, unplaced-hop badges, hop count and RTT | Must-have | Implemented as a map experience in this round. |
| 13 | Reboot / shutdown / factory reset / NodeDB reset | Remote reboot works. Shutdown and resets are not on the connected-radio settings screen yet. | Must-have | Reboot is done. Shutdown, factory reset, and NodeDB reset remain follow-ups. |
| 14 | Owner long and short name | Remote admin can set owner | Must-have | Connected-radio owner editing should use the same admin path. Follow-up for a dedicated local settings sheet. |
| 15 | Config import/export | Radio profiles, channel URL/QR | Must-have | Already present. |
| 16 | Firmware version and update guidance | Firmware version is shown from metadata | Must-have | Version display exists. In-app firmware OTA is a follow-up, not this round. |
| 17 | USB / serial | BLE only | Nice-to-have | USB host serial can come later. |
| 18 | NodeDB hygiene | Room upsert/dedupe by node number. Stale unfavorited nodes older than 30 days are pruned on startup. Favorites, self, edited, and virtual nodes stay. | Must-have | Implemented in this round for a clean-start NodeDB. |
| 19 | Other daily conveniences | Widgets, foldable layouts, drive test, range test, telemetry | Nice-to-have | Planner tools stay. Stock-only extras such as canned-message UI can follow. |

## What this round implemented

- Remote admin that actually talks to the mesh: PKI DM, legacy `admin` channel, session passkey, get/set config and module config, set owner, reboot, traceroute, position request, timeouts, and errors such as an unauthorized admin key.
- Traceroute as a map experience: forward and return paths, GPS hop placement, bidirectional SNR, hop count, timing, unplaced hops, history replay.
- Map styles for night, clean light, satellite, hybrid, topo, and high-contrast outdoor, with keyless fallbacks and attribution.
- Node clustering at lower zooms, label collision handling, labels hidden when zoomed out, and layer toggles in a bottom sheet.
- Stale NodeDB pruning for a clean start.

## Still missing for a full stock replacement

- Emoji tapbacks.
- Sending the phone location to the radio, and fixed-position admin.
- Waypoint create/edit/share.
- Full connected-radio editors for every device and module config section.
- Security config and admin-key management UI.
- Shutdown, factory reset, and NodeDB reset on the local radio.
- Firmware OTA / DFU. Show the version now; flashing stays a follow-up.
- USB serial transport.
- Richer channel-slot editor (PSK, uplink/downlink) beyond QR/URL import.

## Follow-ups deliberately deferred

- Firmware OTA flasher.
- USB/serial PhoneAPI.
- Waypoints.
- Tapbacks.
