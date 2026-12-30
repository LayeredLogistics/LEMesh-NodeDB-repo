# RF planning audit

This note records what was checked in MeshHorizon’s line-of-sight, viewshed, and bridge-finder tools, what was wrong, and what remains different from the Meshtastic Site Planner (`site.meshtastic.org`).

## What the Site Planner does

The Meshtastic Site Planner runs SPLAT! ITM / Longley-Rice in the browser. Default terrain is SRTM at about 90 m, or 30 m in high-resolution mode. It models climate, time/location fractions, and optional clutter height. Default LongFast sensitivity in the UI is −130 dBm, with 2 dB cable loss and 2.15 dBi antennas.

MeshHorizon uses a terrain diffraction model: first Fresnel clearance, 4/3 Earth radius, ITU-R P.526 knife-edge, and Deygout for more than one edge. That is a reasonable offline model for Erie-scale hops. It is not ITM. Adding a full ITM engine would be the closer match to Site Planner coverage maps, but it needs climate, refractivity, and ground constants, plus a much larger native or Kotlin port. For the current Android app, a verified Fresnel/Deygout model is the feasible accuracy step.

## What was wrong

1. **Lake Erie relays.** Terrarium stores Lake Erie as a flat surface near **173.8–174.0 m**, not sea level. A 0 m water test cannot see the lake. The bridge finder scored open water as excellent RF, so it recommended sites in the lake.
2. **Sparse path samples.** LoS used 100 points no matter the distance, and sightlines used 64. On a 25 km hop that is hundreds of meters between samples, enough to miss a ridge that 30 m Terrarium data can see.
3. **Single knife-edge only.** Two ridges were treated as one obstruction, which understates loss.
4. **Viewshed link budget omitted receive antenna gain.** LoS and bridge hops added TX and RX gain. Viewshed RSSI used TX power + TX gain only, so coverage was about 3 dB pessimistic versus the other tools.
5. **Cable loss was stored on nodes but not applied** in LoS or bridge hop math.
6. **DEM point samples near tile edges** loaded only one tile, so bilinear interpolation could not see the neighboring pixel.
7. **Outputs were incomplete.** Margin and Fresnel numbers existed, but the model assumptions and a plain explanation for each relay pick were missing.

Terrarium RGB decoding itself matches the published Mapzen formula. Haversine distance, 4/3 bulge, and the 32.44 FSPL form were already the right equations. Antenna heights are AGL added to DEM ground elevation, which is the correct MSL conversion.

## What changed

- Shared math lives in `RfPropagation`, with unit tests against hand-calculated 10 km / 906.875 MHz cases and ITU-R P.526 grazing loss.
- LoS and bridge hops sample about every 40–45 m, capped at 512 / 256 points.
- Multiple ridges use Deygout diffraction.
- Viewshed RSSI includes the default receive antenna gain.
- Bridge search defaults to land only, using the Lake Erie shoreline, lake-surface elevation plus flatness, ocean cells, and OSM water/roads when the lookup succeeds.
- Users can set land-only, minimum elevation, maximum road distance, and an exclude circle near TX or RX.
- Candidates are ranked by the weaker two-way hop margin, then elevation and road access, and each pick shows that margin breakdown.
- LoS and bridge results show margin, Fresnel clearance, the obstruction point, and the model assumptions.

## Remaining limits versus Site Planner

- No ITM climate, time, or location statistics, and no troposcatter.
- No automatic tree or building clutter unless the fade-margin presets are used.
- Terrarium is a mixed DEM, not a pure SRTM page set.
- OSM road and water lookup needs a network and can fail offline. Lake Erie is still excluded offline by the shoreline and elevation mask.
- Default sensitivity stays −130 dBm, matching the Site Planner UI default. The Site Planner parameter table also lists more optimistic datasheet sensitivities.
- Directional antennas are not modeled.
