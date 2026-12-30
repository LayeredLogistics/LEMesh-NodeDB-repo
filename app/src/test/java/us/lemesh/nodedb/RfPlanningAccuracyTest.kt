package us.lemesh.nodedb

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.BridgeParams
import us.lemesh.nodedb.data.BridgeSiteConstraints
import us.lemesh.nodedb.data.LandWaterMask
import us.lemesh.nodedb.data.LosAnalyzer
import us.lemesh.nodedb.data.LosEndpoint
import us.lemesh.nodedb.data.MeshGeoUtils
import us.lemesh.nodedb.data.RelayBridgeEngine
import us.lemesh.nodedb.data.RfPropagation
import us.lemesh.nodedb.data.TerrariumDemRepository
import us.lemesh.nodedb.data.TerrariumTileGrid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RfPlanningAccuracyTest {

    @Test
    fun `hand calculated fresnel curvature and fspl match published formulas`() {
        // 10 km path, midpoint, 906.875 MHz, k = 4/3.
        val bulge = RfPropagation.earthBulgeMeters(5.0, 5.0)
        assertEquals(1.4715, bulge, 0.01)

        val fresnel = RfPropagation.fresnelRadiusMeters(5.0, 5.0, 906.875, 10.0)
        val wavelength = RfPropagation.wavelengthMeters(906.875)
        val exact = kotlin.math.sqrt(wavelength * 5000.0 * 5000.0 / 10000.0)
        assertEquals(exact, fresnel, 1e-9)
        assertEquals(28.75, fresnel, 0.05)

        val fspl = RfPropagation.fsplDb(10.0, 906.875)
        assertEquals(111.591, fspl, 0.02)

        // ITU-R P.526: grazing knife edge is about 6.0 dB; v <= -0.78 is 0 dB.
        assertEquals(6.03, RfPropagation.knifeEdgeLossDbFromV(0.0), 0.05)
        assertEquals(0.0, RfPropagation.knifeEdgeLossDbFromV(-0.78), 1e-9)
        assertTrue(RfPropagation.knifeEdgeLossDbFromV(1.0) > 13.0)
    }

    @Test
    fun `los analyzer reports fresnel clearance curvature and deygout loss on a known ridge`() {
        val pointA = LosEndpoint(42.1000, -80.1000, "TX", "TX")
        val pointB = LosEndpoint(42.1900, -80.1000, "RX", "RX")
        val distanceKm = MeshGeoUtils.haversineKm(42.1000, -80.1000, 42.1900, -80.1000)
        val count = 101
        val coords = LosAnalyzer.sampleGreatCirclePath(pointA, pointB, count)
        val flat = List(count) { 200.0 }
        val clear = LosAnalyzer.analyze(
            pointA, pointB, coords, flat, 30.0, 30.0, 906.875
        )
        assertEquals(1.47, clear.samples[count / 2].earthBulgeMeters, 0.08)
        assertTrue((clear.worstClearancePercentFresnel ?: 0.0) > 60.0)
        assertEquals(0.0, clear.diffractionLossDb, 1e-6)
        assertTrue(clear.modelAssumptions.contains("Deygout"))

        val ridge = MutableList(count) { 200.0 }.apply { this[count / 2] = 245.0 }
        val blocked = LosAnalyzer.analyze(
            pointA, pointB, coords, ridge, 30.0, 30.0, 906.875
        )
        assertTrue(blocked.worstClearanceMeters < 0.0)
        assertTrue(blocked.diffractionLossDb > 6.0)
        assertEquals(count / 2, blocked.worstSample.index)

        // Two ridges should not report less loss than the stronger single ridge.
        val twoRidges = MutableList(count) { 200.0 }.apply {
            this[count / 3] = 238.0
            this[(2 * count) / 3] = 238.0
        }
        val multi = LosAnalyzer.analyze(
            pointA, pointB, coords, twoRidges, 30.0, 30.0, 906.875
        )
        val oneRidge = MutableList(count) { 200.0 }.apply { this[count / 3] = 238.0 }
        val single = LosAnalyzer.analyze(
            pointA, pointB, coords, oneRidge, 30.0, 30.0, 906.875
        )
        assertTrue(multi.diffractionLossDb + 0.05 >= single.diffractionLossDb)
        assertTrue(distanceKm in 9.8..10.2)
    }

    @Test
    fun `deygout stays near zero on a clear 11 km path with 10 m masts`() {
        val totalKm = 11.12
        val samples = (0..120).map { i ->
            val d = totalKm * i / 120.0
            val bulge = RfPropagation.earthBulgeMeters(d, totalKm - d)
            RfPropagation.PathSample(d, 200.0 + bulge)
        }
        val mid = samples[60]
        val f1 = RfPropagation.fresnelRadiusMeters(mid.distanceKm, totalKm - mid.distanceKm, 1000.0, totalKm)
        val clearance = 210.0 - mid.terrainPlusBulgeMeters
        val v = RfPropagation.fresnelKirchhoffV(clearance, f1)
        val loss = RfPropagation.deygoutLossDb(samples, 210.0, 210.0, 906.875)
        assertTrue("f1=$f1 clearance=$clearance v=$v loss=$loss terrain=${mid.terrainPlusBulgeMeters} d=${mid.distanceKm}", loss < 8.0)
    }

    @Test
    fun `terrarium decode and lake erie mask reject open water`() {
        assertEquals(0.0, TerrariumDemRepository.decodeTerrariumPixel(Color.rgb(128, 0, 0)), 1e-4)
        assertEquals(173.8, TerrariumDemRepository.decodeTerrariumPixel(Color.rgb(128, 173, 205)), 0.05)

        val lakeLat = 42.25
        val lakeLon = -80.20
        val shoreLat = 42.1292
        val shoreLon = -80.0851
        assertTrue("Lake Erie open water should be inside the shoreline mask", LandWaterMask.LAKE_ERIE.contains(lakeLat, lakeLon))
        assertFalse("Downtown Erie should remain land", LandWaterMask.LAKE_ERIE.contains(shoreLat, shoreLon))

        val mask = LandWaterMask(grid = null)
        assertTrue(mask.isWater(lakeLat, lakeLon))
        assertFalse(mask.isWater(shoreLat, shoreLon))
        assertEquals("Water / lake surface", mask.rejectionReason(lakeLat, lakeLon, BridgeSiteConstraints(landOnly = true)))
    }

    @Test
    fun `bridge finder keeps recommended relays on land`() {
        val zoom = 12
        val north = 42.28
        val south = 42.08
        val west = -80.28
        val east = -79.98
        val (minTx, minTy) = TerrariumDemRepository.latLonToTile(north, west, zoom)
        val (maxTx, maxTy) = TerrariumDemRepository.latLonToTile(south, east, zoom)
        val tiles = mutableMapOf<Long, IntArray>()
        for (ty in minTy..maxTy) {
            for (tx in minTx..maxTx) {
                val pixels = IntArray(256 * 256)
                // Fill from a coarse lat/lon test: lake-like 174 m north of 42.18, land 220 m otherwise.
                for (py in 0 until 256) {
                    for (px in 0 until 256) {
                        val lat = tilePixelLat(zoom, ty, py)
                        val elev = if (lat > 42.18) 174 else 220
                        pixels[py * 256 + px] = elevationToTerrariumRgb(elev)
                    }
                }
                tiles[TerrariumTileGrid.tileKey(tx, ty)] = pixels
            }
        }
        val grid = TerrariumTileGrid(zoom = zoom, tiles = tiles, tileCount = tiles.size)
        val params = BridgeParams(
            txLat = 42.12, txLon = -80.10, txLabel = "TX",
            rxLat = 42.15, rxLon = -80.05, rxLabel = "RX",
            txAntennaHeightMeters = 20.0,
            rxAntennaHeightMeters = 20.0,
            relayAntennaHeightMeters = 20.0,
            radiusKm = 12,
            siteConstraints = BridgeSiteConstraints(landOnly = true)
        )
        val result = RelayBridgeEngine.computeBridgeAnalysis(params, grid, enableStage1Pruning = false)
        assertTrue(result.topCandidates.isNotEmpty())
        result.topCandidates.forEach { cand ->
            assertFalse(
                "Relay ${cand.rank} landed in Lake Erie at ${cand.latitude}, ${cand.longitude}",
                LandWaterMask.LAKE_ERIE.contains(cand.latitude, cand.longitude)
            )
            assertTrue(cand.onLand)
            assertTrue(cand.selectionReason.contains("bottleneck"))
        }
        assertTrue(result.siteFilterNote.contains("Land-only"))
    }

    private fun elevationToTerrariumRgb(meters: Int): Int {
        val encoded = meters + 32768
        val r = encoded / 256
        val g = encoded % 256
        return Color.rgb(r, g, 0)
    }

    private fun tilePixelLat(zoom: Int, tileY: Int, pixelY: Int): Double {
        val n = (1 shl zoom).toDouble()
        val y = (tileY + (pixelY + 0.5) / 256.0) / n
        val merc = Math.PI * (1.0 - 2.0 * y)
        return Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(merc)))
    }
}
