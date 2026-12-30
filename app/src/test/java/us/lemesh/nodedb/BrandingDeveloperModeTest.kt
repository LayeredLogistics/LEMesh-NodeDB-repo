package us.lemesh.nodedb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import us.lemesh.nodedb.data.BrandingConfig
import us.lemesh.nodedb.data.BrandingRuntime
import us.lemesh.nodedb.data.MapExportEngine

class BrandingDeveloperModeTest {
    @Test
    fun defaultBranding_isLakeEffectMesh() {
        BrandingRuntime.update(BrandingConfig())
        assertTrue(BrandingRuntime.snapshot.brandingEnabled)
        assertEquals("Lake Effect Mesh • lemesh.us", BrandingRuntime.snapshot.attributionLine())
        assertEquals("Lake Effect Mesh • lemesh.us", MapExportEngine.EXPORT_BRAND_ATTRIBUTION)
        assertEquals(BrandingConfig.DEVELOPER_MAP_LAT, BrandingRuntime.defaultMapCenter().first, 0.0)
        assertEquals("msh/US/PA/Erie/#", BrandingRuntime.defaultMqttTopic())
    }

    @Test
    fun developerDefaults_restoreLakeEffectBranding() {
        BrandingRuntime.update(BrandingConfig.developerDefaults())
        assertTrue(BrandingRuntime.snapshot.developerModeEnabled)
        assertTrue(BrandingRuntime.snapshot.brandingEnabled)
        assertEquals("Lake Effect Mesh • lemesh.us", BrandingRuntime.snapshot.attributionLine())
        assertEquals(BrandingConfig.DEVELOPER_MAP_LAT, BrandingRuntime.defaultMapCenter().first, 0.0)
        assertEquals("msh/US/PA/Erie/#", BrandingRuntime.defaultMqttTopic())
        BrandingRuntime.update(BrandingConfig())
    }
}
