package us.lemesh.nodedb

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import us.lemesh.nodedb.data.RfSiteProfile
import us.lemesh.nodedb.data.RfSiteProfileStore

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RfSiteProfileStoreTest {
    @Test
    fun saveRenameAndDeleteRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(RfSiteProfileStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        val store = RfSiteProfileStore(context)
        store.save(RfSiteProfile("rooftop", "Rooftop 5dBi 30ft", 30f, 22f, 5f))
        assertEquals("Rooftop 5dBi 30ft", store.load().single().name)
        store.rename("rooftop", "Barn 3dBi 20ft")
        assertEquals("Barn 3dBi 20ft", store.load().single().name)
        store.delete("rooftop")
        assertTrue(store.load().isEmpty())
    }
}
