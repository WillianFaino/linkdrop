package com.linkdrop.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkUpdaterUtilsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `formatMegabytes and calculateProgress handle zero and normal bounds`() {
        assertEquals("0.0 MB", ApkUpdaterUtils.formatMegabytes(-50L))
        assertEquals("1.5 MB", ApkUpdaterUtils.formatMegabytes((1.5 * 1024 * 1024).toLong()))
        assertEquals(0f, ApkUpdaterUtils.calculateProgress(100L, 0L), 0.0001f)
        assertEquals(0.5f, ApkUpdaterUtils.calculateProgress(500L, 1000L), 0.0001f)
        assertEquals(1f, ApkUpdaterUtils.calculateProgress(1500L, 1000L), 0.0001f)
    }

    @Test
    fun `cleanupUpdateDirectory deletes all stale apk files safely`() {
        val dir = tempFolder.newFolder("updates")
        val f1 = java.io.File(dir, "linkdrop_v0.6.0.apk").apply { writeText("old1") }
        val f2 = java.io.File(dir, "linkdrop_v0.7.0.apk.part").apply { writeText("old2") }

        val deletedCount = ApkUpdaterUtils.cleanupUpdateDirectory(dir)
        assertEquals(2, deletedCount)
        assertFalse(f1.exists())
        assertFalse(f2.exists())
    }
}