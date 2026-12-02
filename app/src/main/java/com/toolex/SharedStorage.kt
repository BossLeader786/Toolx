package com.toolex

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as Docs
import java.io.File

class SharedStorage(private val context: Context) {
    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("storage", Context.MODE_PRIVATE)
    val tree: Uri?
        get() =
            prefs.getString("tree", null)?.let(Uri::parse)?.takeIf { uri ->
                resolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission && it.isReadPermission
                }
            }

    fun connect(uri: Uri) {
        require(
            uri.authority == "com.android.externalstorage.documents" &&
                (Docs.getTreeDocumentId(uri) == "primary:Toolx" ||
                    (android.os.Build.VERSION.SDK_INT < 30 &&
                        Docs.getTreeDocumentId(uri) == "primary:"))
        ) {
            "Choose Internal storage → Toolx. Create the Toolx folder in the picker if needed."
        }
        resolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().putString("tree", uri.toString()).apply()
    }

    @Synchronized
    fun saveAutomatic(file: File, filename: String, mime: String): String {
        val safe = filename.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
        val ext = safe.substringAfterLast('.', "bin")
        val stem = safe.substringBeforeLast('.')
        if (tree != null) {
            val uri = save(file, stem, ext, mime)
            return "Toolx/" + Docs.getDocumentId(uri).substringAfterLast('/')
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val store = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safe)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/Toolx/")
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = requireNotNull(resolver.insert(store, values)) { "Could not create output file." }
            try {
                requireNotNull(resolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
                resolver.update(uri, android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                }, null, null)
                val actual = resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else safe
                } ?: safe
                return "Download/Toolx/" + actual
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
        val folder = File(context.getExternalFilesDir(null) ?: context.filesDir, "Toolx")
        check(folder.isDirectory || folder.mkdirs()) { "Could not create Toolx folder." }
        var target = File(folder, safe)
        var index = 1
        while (target.exists()) target = File(folder, "$stem (${index++}).$ext")
        file.copyTo(target)
        return target.absolutePath
    }

    @Synchronized
    fun save(file: File, title: String, ext: String, mime: String): Uri {
        val folder = requireNotNull(tree) { "Connect the Toolx folder in Settings." }
        val id = Docs.getTreeDocumentId(folder)
        val parent =
            if (id == "primary:") {
                val child = Docs.buildDocumentUriUsingTree(folder, "primary:Toolx")
                val children = Docs.buildChildDocumentsUriUsingTree(folder, id)
                val exists =
                    requireNotNull(
                            resolver.query(
                                children,
                                arrayOf(
                                    Docs.Document.COLUMN_DOCUMENT_ID,
                                    Docs.Document.COLUMN_MIME_TYPE,
                                ),
                                null,
                                null,
                                null,
                            )
                        )
                        .use { cursor ->
                            var found = false
                            while (cursor.moveToNext()) {
                                if (cursor.getString(0) == "primary:Toolx") {
                                    require(cursor.getString(1) == Docs.Document.MIME_TYPE_DIR) {
                                        "A file already uses the Toolx folder name."
                                    }
                                    found = true
                                    break
                                }
                            }
                            found
                        }
                if (exists) child
                else {
                    val root = Docs.buildDocumentUriUsingTree(folder, id)
                    requireNotNull(
                            Docs.createDocument(
                                resolver,
                                root,
                                Docs.Document.MIME_TYPE_DIR,
                                "Toolx",
                            )
                        )
                        .also {
                            require(Docs.getDocumentId(it) == "primary:Toolx") {
                                "The Toolx folder could not be created."
                            }
                        }
                }
            } else Docs.buildDocumentUriUsingTree(folder, id)
        val stem =
            title.trim().replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").take(80).ifBlank {
                "Toolx"
            }
        // ExternalStorageProvider creates a unique file when the name is taken.
        val uri =
            requireNotNull(Docs.createDocument(resolver, parent, mime, "$stem.$ext")) {
                "Could not create the file. Check folder access."
            }
        try {
            requireNotNull(resolver.openOutputStream(uri, "w")).use { sink ->
                file.inputStream().use { it.copyTo(sink) }
            }
        } catch (e: Exception) {
            runCatching { Docs.deleteDocument(resolver, uri) }
            throw e
        }
        return uri
    }
}
