package app.applier

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.applier.data.Store
import app.applier.model.Profile
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class StoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dir get() = ctx.filesDir

    private fun clean() = dir.listFiles()?.forEach { it.delete() }

    @Test fun roundTrip() {
        clean()
        Store(ctx).save(Store(ctx).load().copy(profile = Profile(fullName = "Maya Chen")))
        assertEquals("Maya Chen", Store(ctx).load().profile.fullName)
    }

    @Test fun oldFileWithMissingAndUnknownFieldsStillLoads() {
        clean()
        File(dir, "applier.json").writeText("""{"profile":{"fullName":"Old User","someFutureField":1}}""")
        val s = Store(ctx).load()
        assertEquals("Old User", s.profile.fullName)
        assertTrue(s.applications.isEmpty())
    }

    @Test fun corruptFileFallsBackToBackupAndIsKept() {
        clean()
        val st = Store(ctx)
        st.save(st.load().copy(profile = Profile(fullName = "First")))
        st.save(st.load().copy(profile = Profile(fullName = "Second")))
        File(dir, "applier.json").writeText("{ not json")
        assertEquals("First", Store(ctx).load().profile.fullName)
        assertTrue(File(dir, "applier.json.corrupt").exists())
    }
}
