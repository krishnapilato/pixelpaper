package com.khovakrishnapilato.pixelpaper.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.state.Delivery
import com.khovakrishnapilato.pixelpaper.state.Handover
import com.khovakrishnapilato.pixelpaper.state.Messages
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the system sheet for whatever is ready to leave. The app itself sends nothing. */
@Composable
fun DeliveryEffect(handover: Handover, messages: Messages) {
    val context = LocalContext.current
    val delivery by handover.pending.collectAsStateWithLifecycle()
    var saving by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(CreateCopy) { target ->
        val file = saving?.let(::File)
        saving = null
        if (target != null && file != null) handover.saveTo(file, target)
    }
    LaunchedEffect(delivery) {
        val current = delivery ?: return@LaunchedEffect
        try {
            when (current) {
                is Delivery.Share -> share(context, current.files)

                is Delivery.Save -> {
                    saving = current.file.path
                    save.launch(current.file)
                }

                is Delivery.Print -> print(context, current)
            }
        } catch (_: ActivityNotFoundException) {
            messages.post(R.string.error_no_app)
        }
        handover.taken(current)
    }
}

private suspend fun share(context: Context, files: List<File>) {
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.outgoing", it) }
    val types = withContext(Dispatchers.IO) { files.mapTo(HashSet(), ::mimeOf) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.type = types.singleOrNull() ?: if (types.all { it.startsWith("image/") }) "image/*" else "*/*"
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}

private fun mimeOf(file: File): String = FileFormat.of(file)?.mimeType ?: "application/octet-stream"

private object CreateCopy : ActivityResultContract<File, Uri?>() {
    override fun createIntent(context: Context, input: File): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(if (input.extension == FileFormat.PDF.extension) FileFormat.PDF.mimeType else "image/*")
        .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}

private fun print(context: Context, delivery: Delivery.Print) {
    val manager = context.getSystemService(PrintManager::class.java) ?: return
    manager.print(delivery.title, PdfPrintAdapter(delivery.file, delivery.title), null)
}

private class PdfPrintAdapter(private val file: File, private val title: String) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: android.os.Bundle?,
    ) {
        val info = PrintDocumentInfo.Builder(title)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        Thread {
            try {
                FileOutputStream(destination.fileDescriptor).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (failure: IOException) {
                callback.onWriteFailed(failure.message)
            }
        }.start()
    }
}
