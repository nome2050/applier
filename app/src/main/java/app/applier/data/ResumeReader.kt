package app.applier.data

import android.content.Context
import android.net.Uri
import java.util.zip.ZipInputStream

/** Extracts plain text from resumes. TXT/MD and DOCX work on-device; PDF is handled by the AI parser later. */
object ResumeReader {
    fun read(ctx: Context, uri: Uri, name: String): String? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return when {
            name.endsWith(".docx", true) -> docxText(bytes)
            name.endsWith(".pdf", true) -> null
            else -> bytes.toString(Charsets.UTF_8)
        }
    }

    fun docxText(bytes: ByteArray): String? {
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e ->
                if (e.name == "word/document.xml") {
                    val xml = zip.readBytes().toString(Charsets.UTF_8)
                    return xml.replace(Regex("</w:p>"), "\n").replace(Regex("<w:tab/>"), "\t")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
                        .lines().joinToString("\n") { it.trim() }
                }
            }
        }
        return null
    }
}
