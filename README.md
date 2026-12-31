# Mesh Horizon

Mesh Horizon works with Meshtastic radios and is not affiliated with or endorsed by Meshtastic LLC.

Meshtastic® is a registered trademark of Meshtastic LLC. Meshtastic software components are released under various licenses, see GitHub for details. No warranty is provided - use at your own risk.

This project is licensed under the GNU General Public License v3.0 because it depends on `org.meshtastic:protobufs-jvm` (GPL-3.0). See [LICENSE](LICENSE).

**Mesh Horizon**, by Lake Effect Mesh ([lemesh.us](https://lemesh.us)), is the official Android client for the Erie, PA Meshtastic network. It is a Kotlin and Jetpack Compose daily driver meant to replace the stock Meshtastic app for local users paired with one companion carry node, while keeping RF planning tools for viewsheds, Fresnel line-of-sight, and relay bridges.

---

## Core Features

- **NodeDB Map Visualization & Live Telemetry Sync**
  - Opens Meshtastic NodeDB `.json` / `.geojson` exports via file picker or Android **Share / Open With** (`ACTION_VIEW` & `ACTION_SEND`) with an interactive **Merge into Current DB** vs **Replace DB** prompt.
  - Supports optional live MQTT v3.1.1 and local JSON telemetry sync that updates node positions, battery, and neighbor SNR without overwriting manual nodes or custom site notes.
  - Color-codes nodes by RF classification (Self, Favorite, Direct 0-Hop RF, Multi-Hop RF, MQTT) or per-node custom color overrides, plus Observed vs. Predicted RF link diagnostic tiers.
  - Supports **Add Node Mode** (tap map, use map center, or manual coordinate/spec entry), full node spec/notes editing (`CustomNodeStore`), search, RF sightlines, and No-GPS node inspection.
- **AWS Terrarium DEM Viewsheds, Offline Regional Packs & Aggregate RF Heatmaps**
  - Computes terrain-aware radial viewsheds and multi-node aggregate RSSI heatmaps using a shared decoded AWS Mapzen Terrarium DEM tile pool with offline regional DEM packs and crisp high-zoom overlay rendering.
- **915 MHz Fresnel & Knife-Edge Diffraction Line-of-Sight (LoS)**
  - Evaluates 100% and 60% first Fresnel zone (`F1`) clearances, 4/3 effective Earth curvature bulge, ITU-R P.526 / Deygout diffraction loss, seasonal fade margins, predicted RSSI, link margin, obstruction location, and exact mast height remediation. See [`docs/RF_PLANNING_AUDIT.md`](docs/RF_PLANNING_AUDIT.md).
- **Bidirectional Link Budgets, 2-Node Relay Bridge Finder & Antenna Alignment HUD**
  - Models independent TX, RX, and Relay transmit power (default `22 dBm`), antenna gain (default `3.0 dBi`), receiver sensitivity (`-130 dBm`), and mast heights (`AGL`), with land-only relay search that excludes Lake Erie and other water, optional elevation / road / exclude-area constraints, and ranking by two-way hop margin.
- **Field & Outreach Exports**
  - **Host Outreach Spec Card (`.png`)**: Branded `Mesh Horizon • lemesh.us` property-owner coverage cards that omit personal handheld nodes, mask portable sites (~1 km), and never embed property photos.
  - **KML (`.kml`)**: Color-coded `Mesh Horizon • lemesh.us` placemarks, node specs, notes, RF sightlines, Fresnel paths, and viewshed boundaries ready for Google My Maps and Google Earth.
  - **NodeDB JSON Backup (`.json`)**: Full Meshtastic-compatible backup preserving manual nodes, edited specs, notes, and custom color overrides.
  - **GeoJSON (`.geojson`)** & **Annotated 2× PNG** map snapshots with watermarked Lake Effect Mesh emblem branding.

---

## Environment Configuration

Basemap tiles from CARTO use `CARTO_API_KEY` via the Secrets Gradle Plugin (`BuildConfig.CARTO_API_KEY`). Copy `.env.example` to `.env` at the repository root and set your key before building locally:

```bash
cp .env.example .env
```

```ini
# .env
CARTO_API_KEY=your_carto_api_key_here
```

> **Note:** `.env` is excluded by `.gitignore`. Never commit real API keys. Keyless basemaps (`OSM Standard`, `OpenTopoMap`) and CARTO public styles remain available if no key is provided.

---

## Building & Testing Locally

### Prerequisites
- JDK 21 (Temurin or equivalent)
- Android SDK (compileSdk 36, minSdk 26, targetSdk 36)

### Run Unit & Robolectric Tests
```bash
./gradlew testDebugUnitTest
```

### Build Debug APK
```bash
./gradlew assembleDebug
```
The output APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### Build Release APK
```bash
./gradlew assembleRelease
```
Without release-signing environment variables, a local release build falls back to the debug key so day-to-day development still works. CI always signs with the persistent release key.

### Build Release App Bundle
```bash
./gradlew bundleRelease
```

---

## APK signing and phone updates

GitHub Actions signs every published Mesh Horizon APK with one persistent release key. The keystore and passwords live only in repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and are never committed. CI fails if those secrets are missing, instead of shipping a differently signed APK.

`versionCode` is `1000 +` the GitHub Actions run number, so each new CI build is newer than the last and can install over it.

**One-time install note:** the first APK signed with this new key will not install over older builds that used a changing debug key. Export a NodeDB backup from the app first, uninstall the old MeshHorizon / LEMesh Horizon install, then install the new APK. After that, later CI builds install as updates and keep app data. The application id stays `com.lemesh.nodedbmap` so later Mesh Horizon builds install over the previous app.

Local builds without the signing environment variables still work and use debug signing.

---

## Continuous Integration

GitHub Actions (`.github/workflows/android-ci.yml`) runs on every `push` and `pull_request` to `main`:
1. Executes `./gradlew testDebugUnitTest` across all unit, RF propagation, KML/NodeDB merge, and Robolectric Compose UI test suites.
2. Builds the debug APK (`./gradlew assembleDebug`).
3. Uploads `app/build/outputs/apk/debug/app-debug.apk` as a workflow artifact.

`.github/workflows/build-apk.yml` builds the signed release APK and, on `main`, updates the **LEMesh Horizon (Latest Build)** pre-release.
