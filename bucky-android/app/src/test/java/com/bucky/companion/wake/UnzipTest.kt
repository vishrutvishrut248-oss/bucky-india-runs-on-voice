package com.bucky.companion.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UnzipTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (name, body) -> z.putNextEntry(ZipEntry(name)); if (!name.endsWith("/")) z.write(body.toByteArray()); z.closeEntry() } }
        return out.toByteArray()
    }

    @Test fun `a model archive is unpacked with its folders`() {
        val target = tmp.newFolder("models")
        val n = Unzip.into(ByteArrayInputStream(zip("m/" to "", "m/am/final.mdl" to "weights", "m/conf/model.conf" to "x=1")), target)
        assertEquals(2, n)
        assertEquals("weights", File(target, "m/am/final.mdl").readText())
    }

    @Test fun `a file that would land outside the folder is refused`() {
        val target = tmp.newFolder("models2")
        try { Unzip.into(ByteArrayInputStream(zip("../../evil.txt" to "boo")), target); fail("a path out of the folder must be refused") } catch (e: IOException) { assertTrue(e.message!!.contains("outside")) }
        assertFalse(File(target.parentFile.parentFile, "evil.txt").exists())
    }

    @Test fun `the checksum is the file's own`() {
        val f = tmp.newFile("x.bin"); f.writeText("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.of(f))
        assertEquals(64, WakeModel.SHA256.length)
    }
}
