package dev.shulhi.rex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileDownloadsTest {
    @get:Rule val temp=TemporaryFolder()

    @Test fun sanitizesDownloadFileNamesSafely() {
        assertEquals("report.pdf",DownloadFiles.sanitizeFileName("report.pdf"))
        assertEquals("report.pdf",DownloadFiles.sanitizeFileName("/tmp/dir/report.pdf"))
        assertEquals("report.pdf",DownloadFiles.sanitizeFileName("..\\secret\\report.pdf"))
        assertEquals("hidden",DownloadFiles.sanitizeFileName("...hidden"))
        assertEquals("Download",DownloadFiles.sanitizeFileName(".."))
        assertEquals("Download",DownloadFiles.sanitizeFileName("   "))
        assertEquals("a b.txt",DownloadFiles.sanitizeFileName("a\u0000 b:.txt"))
        val longName="${"a".repeat(200)}.tar.gz"
        val sanitized=DownloadFiles.sanitizeFileName(longName)
        assertTrue(sanitized.length<=128)
        assertTrue(sanitized.endsWith(".gz"))
    }

    @Test fun resolvesMimeTypesWithDeveloperFallbacks() {
        val noSystem: (String)->String?={null}
        assertEquals("text/markdown",DownloadFiles.mimeTypeFor("README.md",noSystem))
        assertEquals("application/json",DownloadFiles.mimeTypeFor("config.JSON",noSystem))
        assertEquals("text/plain",DownloadFiles.mimeTypeFor("build.log",noSystem))
        assertEquals("text/plain",DownloadFiles.mimeTypeFor("Main.kt",noSystem))
        assertEquals("application/pdf",DownloadFiles.mimeTypeFor("invoice.pdf",noSystem))
        assertEquals("image/webp",DownloadFiles.mimeTypeFor("shot.webp",noSystem))
        assertEquals("application/octet-stream",DownloadFiles.mimeTypeFor("Makefile",noSystem))
        assertEquals("application/octet-stream",DownloadFiles.mimeTypeFor("archive.unknownext",noSystem))
        assertEquals("image/png",DownloadFiles.mimeTypeFor("shot.png") {"image/png"})
    }

    @Test fun createsIsolatedPreviewFilesWithOriginalNames() {
        val cache=temp.newFolder("cache")
        val first=DownloadFiles.createPreviewFile(cache,"output.log",id="req-1")
        val second=DownloadFiles.createPreviewFile(cache,"output.log",id="req-2")
        assertEquals("output.log",first.name)
        assertEquals("output.log",second.name)
        assertTrue(first.isFile)
        assertTrue(second.isFile)
        assertFalse(first.absolutePath==second.absolutePath)
    }

    @Test fun prunesExpiredAndExcessPreviewCacheEntries() {
        val cache=temp.newFolder("cache")
        val root=DownloadFiles.cacheRoot(cache).apply {mkdirs()}
        val now=1_000_000_000L

        val stale=File(root,"stale").apply {mkdirs();File(this,"old.txt").writeText("old");setLastModified(now-10_000L)}
        val keepOldest=File(root,"keep-1").apply {mkdirs();File(this,"1.txt").writeText("1");setLastModified(now-3_000L)}
        val keepMid=File(root,"keep-2").apply {mkdirs();File(this,"2.txt").writeText("2");setLastModified(now-2_000L)}
        val keepNewest=File(root,"keep-3").apply {mkdirs();File(this,"3.txt").writeText("3");setLastModified(now-1_000L)}

        DownloadFiles.pruneCache(cache,nowMs=now,maxAgeMs=5_000L,maxEntries=2)

        assertFalse(stale.exists())
        assertFalse(keepOldest.exists())
        assertTrue(keepMid.exists())
        assertTrue(keepNewest.exists())
    }
}
