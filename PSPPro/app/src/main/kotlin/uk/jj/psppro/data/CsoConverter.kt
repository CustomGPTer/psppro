package uk.jj.psppro.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.coroutines.coroutineContext

/**
 * Shrinks an ISO into a CSO (compressed ISO, format version 1) next to the original.
 * The new file is read back in full and checked against the original before it is kept.
 */
object CsoConverter {
    private const val BLOCK = 2048

    class Result(val uri: Uri, val oldSize: Long, val newSize: Long)

    /** [progress] gets 0..1: 0..0.8 while shrinking, 0.8..1 while checking. */
    suspend fun convert(context: Context, game: Game, treeUri: Uri, progress: (Float) -> Unit): Result = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val src = Uri.parse(game.uri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, game.parentDoc)
        val name = game.fileName.substringBeforeLast('.') + ".cso"
        val dest = DocumentsContract.createDocument(cr, parent, "application/octet-stream", name)
            ?: throw IllegalStateException("Couldn't make a new file in that folder")
        var ok = false
        try {
            val srcCrc = CRC32()
            val total: Long
            val written: Long
            cr.openFileDescriptor(src, "r")!!.use { inPfd ->
                cr.openFileDescriptor(dest, "rw")!!.use { outPfd ->
                    val outStream = FileOutputStream(outPfd.fileDescriptor)
                    val r = compress(FileInputStream(inPfd.fileDescriptor).channel, outStream.channel, srcCrc) { progress(0.8f * it) }
                    outStream.fd.sync()
                    total = r.first; written = r.second
                }
            }
            val check = cr.openFileDescriptor(dest, "r")!!.use { pfd ->
                verify(FileInputStream(pfd.fileDescriptor).channel) { progress(0.8f + 0.2f * it) }
            }
            if (check != srcCrc.value) throw IllegalStateException("The shrunk copy didn't match the original")
            progress(1f)
            ok = true
            Result(dest, total, written)
        } finally {
            if (!ok) try { DocumentsContract.deleteDocument(cr, dest) } catch (_: Exception) { }
        }
    }


    /** Writes [input] as a CSO to [out]. Returns (original size, new size). */
    suspend fun compress(input: FileChannel, out: FileChannel, srcCrc: CRC32, progress: (Float) -> Unit): Pair<Long, Long> {
        val total = input.size()
        val blocks = ((total + BLOCK - 1) / BLOCK).toInt()
        val index = IntArray(blocks + 1)
        val headerSize = 0x18
        val header = ByteBuffer.allocate(headerSize).order(ByteOrder.LITTLE_ENDIAN)
        header.put("CISO".toByteArray()).putInt(headerSize).putLong(total).putInt(BLOCK).put(1.toByte()).put(0.toByte()).putShort(0.toShort())
        header.flip(); out.write(header, 0)
        var pos = (headerSize + (blocks + 1) * 4).toLong()
        out.position(pos)
        val inBuf = ByteBuffer.allocate(BLOCK)
        val deflater = Deflater(9, true)
        val packed = ByteArray(BLOCK * 2)
        try {
            for (b in 0 until blocks) {
                if (b % 256 == 0) { coroutineContext.ensureActive(); progress(b.toFloat() / blocks) }
                inBuf.clear()
                while (inBuf.hasRemaining()) { if (input.read(inBuf) < 0) break }
                val n = inBuf.position()
                val raw = inBuf.array()
                if (n < BLOCK) java.util.Arrays.fill(raw, n, BLOCK, 0)
                srcCrc.update(raw, 0, n)
                deflater.reset()
                deflater.setInput(raw, 0, BLOCK)
                deflater.finish()
                val clen = deflater.deflate(packed)
                index[b] = pos.toInt()
                if (clen in 1 until BLOCK && deflater.finished()) {
                    out.write(ByteBuffer.wrap(packed, 0, clen)); pos += clen
                } else {
                    index[b] = index[b] or Int.MIN_VALUE  // stored as-is
                    out.write(ByteBuffer.wrap(raw, 0, BLOCK)); pos += BLOCK
                }
                if (pos > Int.MAX_VALUE.toLong()) throw IllegalStateException("Game too big for CSO")
            }
        } finally { deflater.end() }
        index[blocks] = pos.toInt()
        val idx = ByteBuffer.allocate((blocks + 1) * 4).order(ByteOrder.LITTLE_ENDIAN)
        index.forEach { idx.putInt(it) }
        idx.flip(); out.write(idx, headerSize.toLong())
        out.truncate(pos)
        progress(1f)
        return total to pos
    }

    /** Reads a CSO back in full; returns the CRC-32 of the original data it holds. */
    suspend fun verify(ch: FileChannel, progress: (Float) -> Unit): Long {
        val hdr = ByteBuffer.allocate(0x18).order(ByteOrder.LITTLE_ENDIAN)
        ch.read(hdr, 0); hdr.flip()
        val magic = ByteArray(4); hdr.get(magic)
        if (String(magic) != "CISO") throw IllegalStateException("Check failed")
        hdr.getInt(); val size = hdr.getLong(); val bs = hdr.getInt()
        val blocks = ((size + bs - 1) / bs).toInt()
        val idx = ByteBuffer.allocate((blocks + 1) * 4).order(ByteOrder.LITTLE_ENDIAN)
        ch.read(idx, 0x18L); idx.flip()
        val offs = IntArray(blocks + 1) { idx.getInt() }
        val inflater = Inflater(true)
        val outBuf = ByteArray(bs)
        val check = CRC32()
        var remaining = size
        try {
            for (b in 0 until blocks) {
                if (b % 256 == 0) { coroutineContext.ensureActive(); progress(b.toFloat() / blocks) }
                val plain = offs[b] < 0
                val start = (offs[b] and Int.MAX_VALUE).toLong()
                val end = (offs[b + 1] and Int.MAX_VALUE).toLong()
                val len = (end - start).toInt()
                val buf = ByteBuffer.allocate(len)
                while (buf.hasRemaining()) { if (ch.read(buf, start + buf.position()) < 0) break }
                val n = minOf(bs.toLong(), remaining).toInt()
                if (plain) {
                    check.update(buf.array(), 0, n)
                } else {
                    inflater.reset(); inflater.setInput(buf.array(), 0, len)
                    val got = inflater.inflate(outBuf)
                    if (got != bs) throw IllegalStateException("Check failed")
                    check.update(outBuf, 0, n)
                }
                remaining -= n
            }
        } finally { inflater.end() }
        return check.value
    }

    fun deleteOriginal(context: Context, game: Game): Boolean = try {
        DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(game.uri))
    } catch (_: Exception) { false }
}
