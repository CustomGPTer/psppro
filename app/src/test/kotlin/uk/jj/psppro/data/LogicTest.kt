package uk.jj.psppro.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32

class LogicTest {
    @Test fun csoRoundTrip() = runBlocking {
        val dir = File("build/cso-test").apply { mkdirs() }
        val iso = File(dir, "test.iso")
        val rnd = java.util.Random(42)
        // Mixed data: zero runs, text, and random (incompressible) blocks; odd final length.
        iso.outputStream().use { os ->
            repeat(1500) { i ->
                val b = ByteArray(2048)
                when (i % 3) {
                    0 -> {}
                    1 -> for (k in b.indices) b[k] = ("PSPPro block $i ".toByteArray()[k % 15])
                    else -> rnd.nextBytes(b)
                }
                os.write(b)
            }
            os.write(ByteArray(777) { it.toByte() })
        }
        val cso = File(dir, "test.cso").apply { delete() }
        val crc = CRC32()
        val (orig, packed) = RandomAccessFile(iso, "r").channel.use { inp ->
            RandomAccessFile(cso, "rw").channel.use { out -> CsoConverter.compress(inp, out, crc) {} }
        }
        assertEquals(iso.length(), orig)
        assertEquals(cso.length(), packed)
        assertTrue("should shrink", packed < orig)
        val back = RandomAccessFile(cso, "r").channel.use { CsoConverter.verify(it) {} }
        val expect = CRC32().apply { update(iso.readBytes()) }.value
        assertEquals(expect, crc.value)
        assertEquals(expect, back)
    }

    @Test fun cheatImportKeepsOnlyThisGame() {
        val ms = File("build/cheat-test").apply { deleteRecursively(); mkdirs() }
        val db = """
            _S ULUS-10001
            _G Other Game
            _C0 Other cheat
            _L 0x20000000 0x00000001
            _S ULUS-10041
            _G Our Game
            _C0 Infinite health
            _L 0x20001234 0x000003E7
            _C1 Max money
            _L 0x20005678 0x0098967F
        """.trimIndent()
        val f = CheatFile(ms, "ULUS10041")
        assertEquals(2, f.import(db))
        val list = f.list()
        assertEquals(listOf("Infinite health", "Max money"), list.map { it.name })
        assertEquals(listOf(false, true), list.map { it.enabled })
        f.setEnabled(list[0], true)
        assertEquals(listOf(true, true), f.list().map { it.enabled })
        assertTrue(!f.file.readText().contains("Other cheat"))
        assertEquals(0, CheatFile(ms, "ULES99999").import(db))
    }

    @Test fun paramSfo() {
        // Minimal SFO with TITLE (utf8) and an int.
        fun sfo(): ByteArray {
            val keys = "TITLE\u0000BOOTABLE\u0000\u0000\u0000".toByteArray()
            val title = "Hello Save".toByteArray() + ByteArray(6)
            val bb = java.nio.ByteBuffer.allocate(20 + 32 + keys.size + 16 + 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            bb.put(byteArrayOf(0, 'P'.code.toByte(), 'S'.code.toByte(), 'F'.code.toByte())).putInt(0x101).putInt(52).putInt(52 + keys.size).putInt(2)
            bb.putShort(0).putShort(0x0204).putInt(11).putInt(16).putInt(0)
            bb.putShort(6).putShort(0x0404).putInt(4).putInt(4).putInt(16)
            bb.put(keys).put(title).putInt(1)
            return bb.array()
        }
        val m = ParamSfo.parse(sfo())
        assertEquals("Hello Save", m["TITLE"])
        assertEquals("1", m["BOOTABLE"])
    }
}
