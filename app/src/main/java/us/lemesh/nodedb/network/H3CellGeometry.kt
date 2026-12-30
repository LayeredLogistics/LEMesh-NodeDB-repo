package us.lemesh.nodedb.network

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * H3 cell geometry for community coverage hex bins.
 * Decoder ported from Uber H3 v3 (Apache 2.0) for cell center and a regular hex boundary.
 */
object H3CellGeometry {
    data class LatLon(val lat: Double, val lon: Double)

    fun resolution(h3: String): Int? = parse(h3)?.let { ((it ushr 52) and 0xF).toInt() }

    fun cellCenter(h3: String): LatLon? {
        val index = parse(h3) ?: return null
        val res = ((index ushr 52) and 0xF).toInt()
        val fijk = h3ToFaceIjk(index) ?: return null
        val geo = faceIjkToGeo(fijk, res)
        return LatLon(Math.toDegrees(geo.first), Math.toDegrees(geo.second))
    }

    fun cellBoundary(h3: String): List<LatLon> {
        val center = cellCenter(h3) ?: return emptyList()
        val res = resolution(h3) ?: 8
        val edgeKm = EDGE_KM.getOrElse(res) { 0.461 }
        val dLat = edgeKm / 111.32
        val dLon = edgeKm / (111.32 * cos(Math.toRadians(center.lat)).coerceAtLeast(0.2))
        return (0 until 6).map { i ->
            val angle = Math.toRadians(60.0 * i - 30.0)
            LatLon(center.lat + dLat * sin(angle), center.lon + dLon * cos(angle))
        }
    }

    private fun parse(h3: String): Long? {
        val clean = h3.trim().removePrefix("0x")
        return clean.toULongOrNull(16)?.toLong()
    }

    private data class Ijk(var i: Int, var j: Int, var k: Int)
    private data class FaceIjk(var face: Int, val coord: Ijk)

    private fun h3ToFaceIjk(hIn: Long): FaceIjk? {
        var h = hIn
        val baseCell = ((h ushr 45) and 0x7F).toInt()
        if (baseCell !in 0 until 122) return null
        if (isPentagon(baseCell) && leadingNonZeroDigit(h) == 5) h = rotate60cw(h)
        val home = BASE[baseCell]
        val fijk = FaceIjk(home.face, Ijk(home.i, home.j, home.k))
        val possibleOverage = h3ToFaceIjkInitialized(h, fijk)
        if (!possibleOverage) return fijk
        val orig = Ijk(fijk.coord.i, fijk.coord.j, fijk.coord.k)
        var res = ((h ushr 52) and 0xF).toInt()
        if (res % 2 == 1) {
            downAp7r(fijk.coord)
            res++
        }
        val pentLeading4 = isPentagon(baseCell) && leadingNonZeroDigit(h) == 4
        if (adjustOverageClassII(fijk, res, pentLeading4)) {
            if (isPentagon(baseCell)) {
                while (adjustOverageClassII(fijk, res, false)) { /* secondary overage */ }
            }
            if (res != ((hIn ushr 52) and 0xF).toInt()) upAp7r(fijk.coord)
        } else if (res != ((hIn ushr 52) and 0xF).toInt()) {
            fijk.coord.i = orig.i; fijk.coord.j = orig.j; fijk.coord.k = orig.k
        }
        return fijk
    }

    private fun h3ToFaceIjkInitialized(h: Long, fijk: FaceIjk): Boolean {
        val res = ((h ushr 52) and 0xF).toInt()
        val baseCell = ((h ushr 45) and 0x7F).toInt()
        var possibleOverage = true
        if (!isPentagon(baseCell) && (res == 0 || (fijk.coord.i == 0 && fijk.coord.j == 0 && fijk.coord.k == 0))) {
            possibleOverage = false
        }
        for (r in 1..res) {
            if (r % 2 == 1) downAp7(fijk.coord) else downAp7r(fijk.coord)
            neighbor(fijk.coord, digit(h, r))
        }
        return possibleOverage
    }

    private fun faceIjkToGeo(h: FaceIjk, res: Int): Pair<Double, Double> {
        val i = h.coord.i - h.coord.k
        val j = h.coord.j - h.coord.k
        val x = i - 0.5 * j
        val y = j * M_SQRT3_2
        return hex2dToGeo(x, y, h.face, res)
    }

    private fun hex2dToGeo(x: Double, y: Double, face: Int, res: Int): Pair<Double, Double> {
        var r = sqrt(x * x + y * y)
        val faceLat = FACE_LAT[face]
        val faceLon = FACE_LON[face]
        if (r < 1e-16) return faceLat to faceLon
        var theta = atan2(y, x)
        repeat(res) { r /= M_SQRT7 }
        r *= RES0_U_GNOMONIC
        r = atan(r)
        if (res % 2 == 1) theta = posAngle(theta + M_AP7_ROT_RADS)
        theta = posAngle(FACE_AXES[face] - theta)
        return geoAzDistance(faceLat, faceLon, theta, r)
    }

    private fun geoAzDistance(lat1: Double, lon1: Double, azIn: Double, distance: Double): Pair<Double, Double> {
        if (distance < 1e-16) return lat1 to lon1
        val az = posAngle(azIn)
        if (az < 1e-16 || abs(az - Math.PI) < 1e-16) {
            val lat2 = if (az < 1e-16) lat1 + distance else lat1 - distance
            return lat2 to lon1
        }
        var sinlat = sin(lat1) * cos(distance) + cos(lat1) * sin(distance) * cos(az)
        sinlat = sinlat.coerceIn(-1.0, 1.0)
        val lat2 = asin(sinlat)
        var sinlon = sin(az) * sin(distance) / cos(lat2)
        var coslon = (cos(distance) - sin(lat1) * sin(lat2)) / cos(lat1) / cos(lat2)
        sinlon = sinlon.coerceIn(-1.0, 1.0)
        coslon = coslon.coerceIn(-1.0, 1.0)
        var lon2 = lon1 + atan2(sinlon, coslon)
        while (lon2 > Math.PI) lon2 -= 2 * Math.PI
        while (lon2 < -Math.PI) lon2 += 2 * Math.PI
        return lat2 to lon2
    }

    private fun adjustOverageClassII(fijk: FaceIjk, res: Int, pentLeading4: Boolean): Boolean {
        val ijk = fijk.coord
        val maxDim = MAX_DIM[res]
        if (ijk.i + ijk.j + ijk.k <= maxDim) return false
        val orient = when {
            ijk.k > 0 && ijk.j > 0 -> FACE_NEIGHBORS[fijk.face][3]
            ijk.k > 0 -> {
                if (pentLeading4) {
                    val origin = Ijk(maxDim, 0, 0)
                    val tmp = Ijk(ijk.i - origin.i, ijk.j - origin.j, ijk.k - origin.k)
                    ijkNormalize(tmp)
                    rotate60cw(tmp)
                    ijk.i = tmp.i + origin.i; ijk.j = tmp.j + origin.j; ijk.k = tmp.k + origin.k
                    ijkNormalize(ijk)
                }
                FACE_NEIGHBORS[fijk.face][2]
            }
            else -> FACE_NEIGHBORS[fijk.face][1]
        }
        fijk.face = orient.face
        repeat(orient.ccwRot60) { rotate60ccw(ijk) }
        val trans = Ijk(orient.ti * UNIT_SCALE[res], orient.tj * UNIT_SCALE[res], orient.tk * UNIT_SCALE[res])
        ijk.i += trans.i; ijk.j += trans.j; ijk.k += trans.k
        ijkNormalize(ijk)
        return true
    }

    private fun digit(h: Long, res: Int): Int =
        ((h ushr ((15 - res) * 3)) and 0x7).toInt()

    private fun leadingNonZeroDigit(h: Long): Int {
        val res = ((h ushr 52) and 0xF).toInt()
        for (r in 1..res) {
            val d = digit(h, r)
            if (d != 0) return d
        }
        return 0
    }

    private fun rotate60cw(h: Long): Long {
        var out = h
        val res = ((h ushr 52) and 0xF).toInt()
        for (r in 1..res) {
            val d = digit(out, r)
            val nd = ROT_CW[d]
            val shift = (15 - r) * 3
            out = (out and (0x7L shl shift).inv()) or (nd.toLong() shl shift)
        }
        return out
    }

    private fun neighbor(ijk: Ijk, digit: Int) {
        if (digit in 1..6) {
            ijk.i += UNIT_I[digit]; ijk.j += UNIT_J[digit]; ijk.k += UNIT_K[digit]
            ijkNormalize(ijk)
        }
    }

    private fun ijkNormalize(c: Ijk) {
        if (c.i < 0) { c.j -= c.i; c.k -= c.i; c.i = 0 }
        if (c.j < 0) { c.i -= c.j; c.k -= c.j; c.j = 0 }
        if (c.k < 0) { c.i -= c.k; c.j -= c.k; c.k = 0 }
        val min = minOf(c.i, c.j, c.k)
        if (min > 0) { c.i -= min; c.j -= min; c.k -= min }
    }

    private fun downAp7(ijk: Ijk) {
        val iVec = Ijk(3 * ijk.i, 0, 1 * ijk.i)
        val jVec = Ijk(1 * ijk.j, 3 * ijk.j, 0)
        val kVec = Ijk(0, 1 * ijk.k, 3 * ijk.k)
        ijk.i = iVec.i + jVec.i + kVec.i
        ijk.j = iVec.j + jVec.j + kVec.j
        ijk.k = iVec.k + jVec.k + kVec.k
        ijkNormalize(ijk)
    }

    private fun downAp7r(ijk: Ijk) {
        val iVec = Ijk(3 * ijk.i, 1 * ijk.i, 0)
        val jVec = Ijk(0, 3 * ijk.j, 1 * ijk.j)
        val kVec = Ijk(1 * ijk.k, 0, 3 * ijk.k)
        ijk.i = iVec.i + jVec.i + kVec.i
        ijk.j = iVec.j + jVec.j + kVec.j
        ijk.k = iVec.k + jVec.k + kVec.k
        ijkNormalize(ijk)
    }

    private fun upAp7r(ijk: Ijk) {
        val i = ijk.i - ijk.k
        val j = ijk.j - ijk.k
        ijk.i = Math.round((2 * i + j) / 7.0).toInt()
        ijk.j = Math.round((3 * j - i) / 7.0).toInt()
        ijk.k = 0
        ijkNormalize(ijk)
    }

    private fun rotate60ccw(ijk: Ijk) {
        val iVec = Ijk(1 * ijk.i, 1 * ijk.i, 0)
        val jVec = Ijk(0, 1 * ijk.j, 1 * ijk.j)
        val kVec = Ijk(1 * ijk.k, 0, 1 * ijk.k)
        ijk.i = iVec.i + jVec.i + kVec.i
        ijk.j = iVec.j + jVec.j + kVec.j
        ijk.k = iVec.k + jVec.k + kVec.k
        ijkNormalize(ijk)
    }

    private fun rotate60cw(ijk: Ijk) {
        val iVec = Ijk(1 * ijk.i, 0, 1 * ijk.i)
        val jVec = Ijk(1 * ijk.j, 1 * ijk.j, 0)
        val kVec = Ijk(0, 1 * ijk.k, 1 * ijk.k)
        ijk.i = iVec.i + jVec.i + kVec.i
        ijk.j = iVec.j + jVec.j + kVec.j
        ijk.k = iVec.k + jVec.k + kVec.k
        ijkNormalize(ijk)
    }

    private fun posAngle(rads: Double): Double {
        var tmp = if (rads < 0.0) rads + M_2PI else rads
        if (rads >= M_2PI) tmp -= M_2PI
        return tmp
    }

    private fun isPentagon(base: Int) = base in PENTAGONS

    private data class Home(val face: Int, val i: Int, val j: Int, val k: Int)
    private data class Orient(val face: Int, val ti: Int, val tj: Int, val tk: Int, val ccwRot60: Int)

    private const val M_SQRT3_2 = 0.8660254037844386
    private const val M_SQRT7 = 2.6457513110645907
    private const val M_AP7_ROT_RADS = 0.3334731722518321
    private const val RES0_U_GNOMONIC = 0.381966011250105
    private const val M_2PI = 6.283185307179586

    private val UNIT_I = intArrayOf(0, 0, 0, 0, 1, 1, 1)
    private val UNIT_J = intArrayOf(0, 0, 1, 1, 0, 0, 1)
    private val UNIT_K = intArrayOf(0, 1, 0, 1, 0, 1, 0)
    private val ROT_CW = intArrayOf(0, 3, 6, 2, 5, 1, 4)
    private val PENTAGONS = setOf(4, 14, 24, 38, 49, 58, 63, 72, 83, 97, 107, 117)
    private val MAX_DIM = intArrayOf(2, -1, 14, -1, 98, -1, 686, -1, 4802, -1, 33614, -1, 235298, -1, 1647086, -1, 11529602)
    private val UNIT_SCALE = intArrayOf(1, -1, 7, -1, 49, -1, 343, -1, 2401, -1, 16807, -1, 117649, -1, 823543, -1, 5764801)
    private val EDGE_KM = doubleArrayOf(
        1107.712591, 418.6760055, 158.2446558, 59.81085794, 22.6063794, 8.544408276,
        3.229482772, 1.220629759, 0.461354684, 0.174375668, 0.065907807, 0.024910561,
        0.009415526, 0.003559893, 0.001348575, 0.000509713
    )
    private val FACE_LAT = doubleArrayOf(0.803582649718989961, 1.307747883455638194, 1.054751253523952048, 0.600191595538186795, 0.491715428198773841, 0.172745327415618710, 0.605929321571350710, 0.427370518328979654, -0.079066118549212833, -0.230961644455383641, 0.079066118549212833, 0.230961644455383641, -0.172745327415618710, -0.605929321571350710, -0.427370518328979654, -0.600191595538186795, -0.491715428198773841, -0.803582649718989961, -1.307747883455638194, -1.054751253523952048)
    private val FACE_LON = doubleArrayOf(1.248397419617396142, 2.536945009877921375, -1.347517358900396589, -0.450603909469755759, 0.401988202911306935, 1.678146885280433764, 2.953923329812411680, -1.888876200336285338, -0.733429513380867704, 0.506495587332349007, 2.408163140208925412, -2.635097066257443998, -1.463445768309359574, -0.187669323777381630, 1.252716453253507778, 2.690988744120037524, -2.739604450678486458, -1.893195233972397196, -0.604647643711872074, 1.794075294689396527)
    private val FACE_AXES = doubleArrayOf(5.619958268523939537, 5.760339081714187515, 0.780213654393430045, 0.430469363979999908, 6.130269123335111203, 2.692877706530643067, 2.982963003477244079, 3.532912002790141059, 3.494305004259568026, 3.003214169499538233, 5.930472956509811766, 0.138378484090254855, 0.448714947059150382, 0.158629650112549370, 5.891865957979238289, 2.711123289609793208, 3.294508837434268145, 3.804819692245439811, 3.664438879055192277, 2.361378999196363182)
    private val BASE = arrayOf(
        Home(1, 1, 0, 0),
        Home(2, 1, 1, 0),
        Home(1, 0, 0, 0),
        Home(2, 1, 0, 0),
        Home(0, 2, 0, 0),
        Home(1, 1, 1, 0),
        Home(1, 0, 0, 1),
        Home(2, 0, 0, 0),
        Home(0, 1, 0, 0),
        Home(2, 0, 1, 0),
        Home(1, 0, 1, 0),
        Home(1, 0, 1, 1),
        Home(3, 1, 0, 0),
        Home(3, 1, 1, 0),
        Home(11, 2, 0, 0),
        Home(4, 1, 0, 0),
        Home(0, 0, 0, 0),
        Home(6, 0, 1, 0),
        Home(0, 0, 0, 1),
        Home(2, 0, 1, 1),
        Home(7, 0, 0, 1),
        Home(2, 0, 0, 1),
        Home(0, 1, 1, 0),
        Home(6, 0, 0, 1),
        Home(10, 2, 0, 0),
        Home(6, 0, 0, 0),
        Home(3, 0, 0, 0),
        Home(11, 1, 0, 0),
        Home(4, 1, 1, 0),
        Home(3, 0, 1, 0),
        Home(0, 0, 1, 1),
        Home(4, 0, 0, 0),
        Home(5, 0, 1, 0),
        Home(0, 0, 1, 0),
        Home(7, 0, 1, 0),
        Home(11, 1, 1, 0),
        Home(7, 0, 0, 0),
        Home(10, 1, 0, 0),
        Home(12, 2, 0, 0),
        Home(6, 1, 0, 1),
        Home(7, 1, 0, 1),
        Home(4, 0, 0, 1),
        Home(3, 0, 0, 1),
        Home(3, 0, 1, 1),
        Home(4, 0, 1, 0),
        Home(6, 1, 0, 0),
        Home(11, 0, 0, 0),
        Home(8, 0, 0, 1),
        Home(5, 0, 0, 1),
        Home(14, 2, 0, 0),
        Home(5, 0, 0, 0),
        Home(12, 1, 0, 0),
        Home(10, 1, 1, 0),
        Home(4, 0, 1, 1),
        Home(12, 1, 1, 0),
        Home(7, 1, 0, 0),
        Home(11, 0, 1, 0),
        Home(10, 0, 0, 0),
        Home(13, 2, 0, 0),
        Home(10, 0, 0, 1),
        Home(11, 0, 0, 1),
        Home(9, 0, 1, 0),
        Home(8, 0, 1, 0),
        Home(6, 2, 0, 0),
        Home(8, 0, 0, 0),
        Home(9, 0, 0, 1),
        Home(14, 1, 0, 0),
        Home(5, 1, 0, 1),
        Home(16, 0, 1, 1),
        Home(8, 1, 0, 1),
        Home(5, 1, 0, 0),
        Home(12, 0, 0, 0),
        Home(7, 2, 0, 0),
        Home(12, 0, 1, 0),
        Home(10, 0, 1, 0),
        Home(9, 0, 0, 0),
        Home(13, 1, 0, 0),
        Home(16, 0, 0, 1),
        Home(15, 0, 1, 1),
        Home(15, 0, 1, 0),
        Home(16, 0, 1, 0),
        Home(14, 1, 1, 0),
        Home(13, 1, 1, 0),
        Home(5, 2, 0, 0),
        Home(8, 1, 0, 0),
        Home(14, 0, 0, 0),
        Home(9, 1, 0, 1),
        Home(14, 0, 0, 1),
        Home(17, 0, 0, 1),
        Home(12, 0, 0, 1),
        Home(16, 0, 0, 0),
        Home(17, 0, 1, 1),
        Home(15, 0, 0, 1),
        Home(16, 1, 0, 1),
        Home(9, 1, 0, 0),
        Home(15, 0, 0, 0),
        Home(13, 0, 0, 0),
        Home(8, 2, 0, 0),
        Home(13, 0, 1, 0),
        Home(17, 1, 0, 1),
        Home(19, 0, 1, 0),
        Home(14, 0, 1, 0),
        Home(19, 0, 1, 1),
        Home(17, 0, 1, 0),
        Home(13, 0, 0, 1),
        Home(17, 0, 0, 0),
        Home(16, 1, 0, 0),
        Home(9, 2, 0, 0),
        Home(15, 1, 0, 1),
        Home(15, 1, 0, 0),
        Home(18, 0, 1, 1),
        Home(18, 0, 0, 1),
        Home(19, 0, 0, 1),
        Home(17, 1, 0, 0),
        Home(19, 0, 0, 0),
        Home(18, 0, 1, 0),
        Home(18, 1, 0, 1),
        Home(19, 2, 0, 0),
        Home(19, 1, 0, 0),
        Home(18, 0, 0, 0),
        Home(19, 1, 0, 1),
        Home(18, 1, 0, 0)
    )
    private val FACE_NEIGHBORS = arrayOf(
        arrayOf(Orient(0, 0, 0, 0, 0), Orient(4, 2, 0, 2, 1), Orient(1, 2, 2, 0, 5), Orient(5, 0, 2, 2, 3)),
        arrayOf(Orient(1, 0, 0, 0, 0), Orient(0, 2, 0, 2, 1), Orient(2, 2, 2, 0, 5), Orient(6, 0, 2, 2, 3)),
        arrayOf(Orient(2, 0, 0, 0, 0), Orient(1, 2, 0, 2, 1), Orient(3, 2, 2, 0, 5), Orient(7, 0, 2, 2, 3)),
        arrayOf(Orient(3, 0, 0, 0, 0), Orient(2, 2, 0, 2, 1), Orient(4, 2, 2, 0, 5), Orient(8, 0, 2, 2, 3)),
        arrayOf(Orient(4, 0, 0, 0, 0), Orient(3, 2, 0, 2, 1), Orient(0, 2, 2, 0, 5), Orient(9, 0, 2, 2, 3)),
        arrayOf(Orient(5, 0, 0, 0, 0), Orient(10, 2, 2, 0, 3), Orient(14, 2, 0, 2, 3), Orient(0, 0, 2, 2, 3)),
        arrayOf(Orient(6, 0, 0, 0, 0), Orient(11, 2, 2, 0, 3), Orient(10, 2, 0, 2, 3), Orient(1, 0, 2, 2, 3)),
        arrayOf(Orient(7, 0, 0, 0, 0), Orient(12, 2, 2, 0, 3), Orient(11, 2, 0, 2, 3), Orient(2, 0, 2, 2, 3)),
        arrayOf(Orient(8, 0, 0, 0, 0), Orient(13, 2, 2, 0, 3), Orient(12, 2, 0, 2, 3), Orient(3, 0, 2, 2, 3)),
        arrayOf(Orient(9, 0, 0, 0, 0), Orient(14, 2, 2, 0, 3), Orient(13, 2, 0, 2, 3), Orient(4, 0, 2, 2, 3)),
        arrayOf(Orient(10, 0, 0, 0, 0), Orient(5, 2, 2, 0, 3), Orient(6, 2, 0, 2, 3), Orient(15, 0, 2, 2, 3)),
        arrayOf(Orient(11, 0, 0, 0, 0), Orient(6, 2, 2, 0, 3), Orient(7, 2, 0, 2, 3), Orient(16, 0, 2, 2, 3)),
        arrayOf(Orient(12, 0, 0, 0, 0), Orient(7, 2, 2, 0, 3), Orient(8, 2, 0, 2, 3), Orient(17, 0, 2, 2, 3)),
        arrayOf(Orient(13, 0, 0, 0, 0), Orient(8, 2, 2, 0, 3), Orient(9, 2, 0, 2, 3), Orient(18, 0, 2, 2, 3)),
        arrayOf(Orient(14, 0, 0, 0, 0), Orient(9, 2, 2, 0, 3), Orient(5, 2, 0, 2, 3), Orient(19, 0, 2, 2, 3)),
        arrayOf(Orient(15, 0, 0, 0, 0), Orient(16, 2, 0, 2, 1), Orient(19, 2, 2, 0, 5), Orient(10, 0, 2, 2, 3)),
        arrayOf(Orient(16, 0, 0, 0, 0), Orient(17, 2, 0, 2, 1), Orient(15, 2, 2, 0, 5), Orient(11, 0, 2, 2, 3)),
        arrayOf(Orient(17, 0, 0, 0, 0), Orient(18, 2, 0, 2, 1), Orient(16, 2, 2, 0, 5), Orient(12, 0, 2, 2, 3)),
        arrayOf(Orient(18, 0, 0, 0, 0), Orient(19, 2, 0, 2, 1), Orient(17, 2, 2, 0, 5), Orient(13, 0, 2, 2, 3)),
        arrayOf(Orient(19, 0, 0, 0, 0), Orient(15, 2, 0, 2, 1), Orient(18, 2, 2, 0, 5), Orient(14, 0, 2, 2, 3))
    )
}
