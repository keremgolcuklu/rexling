package dev.shulhi.rex

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class FileDownloadTarget(val server: ServerProfile,val session: String,val block: String,val path: String) {
    val name=path.substringAfterLast('/').takeUnless {it.isBlank() || it=="." || it==".."} ?: "Download"
}

internal enum class PreviewAction { OPEN, SHARE }

internal object DownloadFiles {
    private const val CACHE_SUBDIR="rex-downloads"
    private const val MAX_NAME_LENGTH=128
    private const val MAX_CACHE_AGE_MS=24L*60L*60L*1000L
    private const val MAX_CACHE_ENTRIES=20

    private val FALLBACK_MIME=mapOf(
        "c" to "text/plain",
        "cc" to "text/plain",
        "cfg" to "text/plain",
        "conf" to "text/plain",
        "cpp" to "text/plain",
        "csv" to "text/csv",
        "diff" to "text/plain",
        "env" to "text/plain",
        "go" to "text/plain",
        "gradle" to "text/plain",
        "h" to "text/plain",
        "hpp" to "text/plain",
        "ini" to "text/plain",
        "java" to "text/plain",
        "js" to "text/javascript",
        "json" to "application/json",
        "jsx" to "text/plain",
        "kt" to "text/plain",
        "kts" to "text/plain",
        "log" to "text/plain",
        "lua" to "text/plain",
        "md" to "text/markdown",
        "mjs" to "text/javascript",
        "patch" to "text/plain",
        "pdf" to "application/pdf",
        "py" to "text/plain",
        "rb" to "text/plain",
        "rs" to "text/plain",
        "sh" to "text/plain",
        "sql" to "text/plain",
        "svg" to "image/svg+xml",
        "toml" to "text/plain",
        "ts" to "text/plain",
        "tsx" to "text/plain",
        "txt" to "text/plain",
        "webp" to "image/webp",
        "xml" to "application/xml",
        "yaml" to "text/plain",
        "yml" to "text/plain",
        "zsh" to "text/plain",
    )

    internal fun sanitizeFileName(raw: String): String {
        val base=raw.substringAfterLast('/').substringAfterLast('\\')
            .filter {it.code>=0x20 && it.code!=0x7f && it!='/' && it!='\\' && it!=':'}
            .trim()
            .trimStart('.')
        if(base.isBlank() || base=="." || base=="..") return "Download"
        if(base.length<=MAX_NAME_LENGTH) return base
        val dot=base.lastIndexOf('.')
        if(dot in 1 until base.length-1 && base.length-dot<=16) {
            val ext=base.substring(dot)
            val stem=base.substring(0,(MAX_NAME_LENGTH-ext.length).coerceAtLeast(1))
            return stem+ext
        }
        return base.take(MAX_NAME_LENGTH)
    }

    internal fun mimeTypeFor(name: String,systemLookup: (String)->String?={ext->
        runCatching {MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)}.getOrNull()
    }): String {
        val ext=name.substringAfterLast('.',"").lowercase()
        if(ext.isBlank() || ext==name.lowercase()) return "application/octet-stream"
        val resolved=systemLookup(ext)?.takeIf {it.isNotBlank()}
        return resolved ?: FALLBACK_MIME[ext] ?: "application/octet-stream"
    }

    internal fun cacheRoot(cacheDir: File): File=File(cacheDir,CACHE_SUBDIR)

    internal fun createPreviewFile(cacheDir: File,rawName: String,id: String=UUID.randomUUID().toString()): File {
        val folder=File(cacheRoot(cacheDir),id)
        folder.mkdirs()
        return File(folder,sanitizeFileName(rawName)).apply {
            check(createNewFile()) {"Could not create preview file."}
        }
    }

    internal fun pruneCache(cacheDir: File,nowMs: Long=System.currentTimeMillis(),
        maxAgeMs: Long=MAX_CACHE_AGE_MS,maxEntries: Int=MAX_CACHE_ENTRIES) {
        val root=cacheRoot(cacheDir)
        val entries=root.listFiles()?.toList().orEmpty()
        if(entries.isEmpty()) return
        val kept=mutableListOf<File>()
        for(entry in entries) {
            val age=nowMs-entry.lastModified()
            if(age>maxAgeMs) entry.deleteRecursively()
            else kept.add(entry)
        }
        if(kept.size>maxEntries) {
            kept.sortedBy {it.lastModified()}.take(kept.size-maxEntries).forEach {it.deleteRecursively()}
        }
    }

    internal fun buildOpenIntent(uri: Uri,mimeType: String,newTask: Boolean): Intent=
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri,mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if(newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    internal fun buildShareIntent(uri: Uri,fileName: String,mimeType: String,newTask: Boolean): Intent {
        val send=Intent(Intent.ACTION_SEND).apply {
            type=mimeType
            putExtra(Intent.EXTRA_STREAM,uri)
            putExtra(Intent.EXTRA_TITLE,fileName)
            clipData=ClipData.newRawUri(fileName,uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send,fileName).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if(newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

internal class FileDownloads(private val context: Context,private val scope: CoroutineScope) {
    var prompt by mutableStateOf<FileDownloadTarget?>(null)
    var pendingSave: FileDownloadTarget?=null
    var notice by mutableStateOf("")
    var active by mutableStateOf<FileDownloadTarget?>(null)
        private set
    var fraction by mutableStateOf<Float?>(null)
        private set
    private var job: Job?=null

    fun offer(target: FileDownloadTarget) {
        if(active==null && pendingSave==null && prompt==null) prompt=target
    }

    fun cancel() {job?.cancel()}

    fun start(target: FileDownloadTarget,destination: Uri) {
        if(active!=null) return
        active=target
        fraction=null
        job=scope.launch {
            var saved=false
            try {
                withContext(Dispatchers.IO) {saveFile(target,destination)}
                saved=true
                Toast.makeText(context,"Saved ${target.name}",Toast.LENGTH_SHORT).show()
            } catch(canceled: CancellationException) {
                throw canceled
            } catch(error: Exception) {
                notice=error.localizedMessage?.takeIf {it.isNotBlank()} ?: "Could not save the file."
            } finally {
                // ACTION_CREATE_DOCUMENT created this entry for this download. Remove it on failure.
                if(!saved) withContext(NonCancellable+Dispatchers.IO) {
                    runCatching {DocumentsContract.deleteDocument(context.contentResolver,destination)}
                }
                active=null
                fraction=null
                job=null
            }
        }
    }

    fun startPreview(target: FileDownloadTarget,action: PreviewAction,launchContext: Context=context) {
        if(active!=null) return
        active=target
        fraction=null
        job=scope.launch {
            var cached: File?=null
            var launched=false
            try {
                val file=withContext(Dispatchers.IO) {
                    DownloadFiles.pruneCache(context.cacheDir)
                    val dest=DownloadFiles.createPreviewFile(context.cacheDir,target.name)
                    cached=dest
                    downloadToFile(target,dest)
                    dest
                }
                val uri=FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
                val mime=DownloadFiles.mimeTypeFor(file.name)
                val newTask=launchContext !is Activity
                val intent=when(action) {
                    PreviewAction.OPEN -> DownloadFiles.buildOpenIntent(uri,mime,newTask)
                    PreviewAction.SHARE -> DownloadFiles.buildShareIntent(uri,file.name,mime,newTask)
                }
                try {
                    launchContext.startActivity(intent)
                    launched=true
                } catch(_: ActivityNotFoundException) {
                    notice=if(action==PreviewAction.OPEN) "No app on this device can open ${target.name}."
                        else "No app on this device can share ${target.name}."
                }
            } catch(canceled: CancellationException) {
                throw canceled
            } catch(error: Exception) {
                notice=error.localizedMessage?.takeIf {it.isNotBlank()} ?: "Could not download the file."
            } finally {
                if(!launched) cached?.parentFile?.let {folder->
                    withContext(NonCancellable+Dispatchers.IO) {runCatching {folder.deleteRecursively()}}
                }
                active=null
                fraction=null
                job=null
            }
        }
    }

    fun startInAppView(
        target: FileDownloadTarget,
        launchContext: Context = context,
        onTextLoaded: (TextViewerContent) -> Unit,
    ) {
        if (active != null) return
        active = target
        fraction = null
        job = scope.launch {
            var cached: File? = null
            var launchedExternal = false
            try {
                val file = withContext(Dispatchers.IO) {
                    DownloadFiles.pruneCache(context.cacheDir)
                    val dest = DownloadFiles.createPreviewFile(context.cacheDir, target.name)
                    cached = dest
                    downloadToFile(target, dest)
                    dest
                }
                val textResult = withContext(Dispatchers.IO) {
                    val sample = ByteArray(4096)
                    val read = file.inputStream().use { it.read(sample) }.coerceAtLeast(0)
                    if (!TextViewerUtils.isLikelyTextBytes(sample, read)) return@withContext null
                    val maxBytes = TextViewerUtils.MAX_INLINE_TEXT_BYTES
                    val totalSize = file.length()
                    val truncated = totalSize > maxBytes
                    val bytes = file.inputStream().use { input ->
                        val buf = ByteArray(minOf(totalSize, maxBytes.toLong()).toInt().coerceAtLeast(0))
                        var offset = 0
                        while (offset < buf.size) {
                            val n = input.read(buf, offset, buf.size - offset)
                            if (n <= 0) break
                            offset += n
                        }
                        if (offset == buf.size) buf else buf.copyOf(offset)
                    }
                    TextViewerContent(
                        title = target.name,
                        subtitle = target.path,
                        text = String(bytes, Charsets.UTF_8),
                        truncated = truncated,
                        showLineNumbersByDefault = true,
                    )
                }
                if (textResult != null) {
                    onTextLoaded(textResult)
                } else {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val mime = DownloadFiles.mimeTypeFor(file.name)
                    val newTask = launchContext !is Activity
                    val intent = DownloadFiles.buildOpenIntent(uri, mime, newTask)
                    try {
                        launchContext.startActivity(intent)
                        launchedExternal = true
                    } catch (_: ActivityNotFoundException) {
                        notice = "No app on this device can open ${target.name}."
                    }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: Exception) {
                notice = error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not open the file."
            } finally {
                if (!launchedExternal) cached?.parentFile?.let { folder ->
                    withContext(NonCancellable + Dispatchers.IO) { runCatching { folder.deleteRecursively() } }
                }
                active = null
                fraction = null
                job = null
            }
        }
    }

    private suspend fun saveFile(target: FileDownloadTarget,destination: Uri) {
        val staged=File.createTempFile("rex-download-",".part",context.cacheDir)
        try {
            downloadToFile(target,staged)
            val output=context.contentResolver.openOutputStream(destination)
                ?: error("Android couldn’t open the selected destination.")
            output.use {file->
                staged.inputStream().use {input->
                    val buffer=ByteArray(DEFAULT_BUFFER_SIZE)
                    while(true) {
                        currentCoroutineContext().ensureActive()
                        val count=input.read(buffer)
                        if(count<0) break
                        file.write(buffer,0,count)
                    }
                }
            }
        } finally {staged.delete()}
    }

    private suspend fun downloadToFile(target: FileDownloadTarget,destination: File) {
        val request=JSONObject().put("endpoint",target.server.endpoint)
            .put("session",target.session).put("block",target.block)
            .put("source",target.path).put("path",destination.absolutePath).put("ref","download:${UUID.randomUUID()}")
        val handle=NativeBridge.downloadCreate(request.toString())
        check(handle!=0L) {"Could not start the Rex download."}
        try {
            while(true) {
                val status=JSONObject(NativeBridge.downloadPoll(handle))
                when(status.getString("phase")) {
                    "done" -> break
                    "unsupported" -> error("Update this Rex server to download files.")
                    "failed","uncertain","canceled" -> error(status.optString("error").ifBlank {"Rex could not download this file."})
                    "receiving" -> {
                        val total=status.optLong("total")
                        val received=status.optLong("sent")
                        if(total>0) fraction=(received.toDouble()/total).toFloat().coerceIn(0f,1f)
                    }
                }
                delay(100)
            }
        } finally {NativeBridge.downloadDestroy(handle)}
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FileDownloadDialogs(downloads: FileDownloads,beforePicker: (()->Unit)->Unit) {
    val context=LocalContext.current
    val save=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {result->
        val target=downloads.pendingSave
        downloads.pendingSave=null
        val destination=result.data?.data
        if(target!=null && destination!=null) downloads.start(target,destination)
    }
    downloads.prompt?.let {target->
        AlertDialog(onDismissRequest={downloads.prompt=null},title={Text("Download file?")},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Save ${target.name} from ${target.server.label}?")
                    Text(target.path,style=SettingsType.detail)
                }
            },
            confirmButton={
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick={
                        downloads.prompt=null
                        beforePicker {downloads.startPreview(target,PreviewAction.OPEN,context)}
                    }) {Text("Open")}
                    TextButton(onClick={
                        downloads.prompt=null
                        beforePicker {downloads.startPreview(target,PreviewAction.SHARE,context)}
                    }) {Text("Share")}
                    TextButton(onClick={
                        downloads.prompt=null
                        beforePicker {
                            downloads.pendingSave=target
                            val mime=DownloadFiles.mimeTypeFor(target.name)
                            val destination=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType(mime).putExtra(Intent.EXTRA_TITLE,target.name)
                            runCatching {save.launch(destination)}.onFailure {
                                downloads.pendingSave=null
                                downloads.notice="Android couldn’t open the file picker."
                            }
                        }
                    }) {Text("Save as…")}
                }
            },
            dismissButton={TextButton(onClick={downloads.prompt=null}) {Text("Cancel")}})
    }
    downloads.active?.let {target->
        AlertDialog(onDismissRequest={},title={Text("Downloading file")},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(target.name)
                    val progress=downloads.fraction
                    if(progress==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth())
                }
            },
            confirmButton={TextButton(onClick=downloads::cancel) {Text("Cancel")}})
    }
    if(downloads.notice.isNotBlank()) AlertDialog(onDismissRequest={downloads.notice=""},title={Text("File download")},
        text={Text(downloads.notice)},confirmButton={TextButton(onClick={downloads.notice=""}) {Text("OK")}})
}
