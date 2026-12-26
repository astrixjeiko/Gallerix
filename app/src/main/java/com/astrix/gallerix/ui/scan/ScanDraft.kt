package com.astrix.gallerix.ui.scan

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

/**
 * Keeps an unfinished scan on the phone, so it is still there if Android closes Gallerix.
 * Only the list of photos and the edits are stored, never a copy of a picture.
 */

internal data class DraftPage(
    val uri: Uri, val fromCamera: Boolean, val hint: List<Pt>?, val found: List<Pt>?,
    val looking: Boolean, val setup: PageSetup
)

internal data class Draft(val pages: List<DraftPage>, val current: Int)

private val lock = Any()

private fun draftFile(context: Context) = AtomicFile(File(context.filesDir, "scan_draft.json"))

private fun corners(q: List<Pt>) = JSONArray().apply { q.forEach { put(it.x.toDouble()); put(it.y.toDouble()) } }

private fun corners(a: JSONArray?): List<Pt>? =
    if (a == null || a.length() != 8) null
    else List(4) { Pt(a.getDouble(it * 2).toFloat(), a.getDouble(it * 2 + 1).toFloat()) }

/** An empty draft removes the file. */
internal fun writeDraft(context: Context, draft: Draft) = synchronized(lock) {
    val file = draftFile(context)
    if (draft.pages.isEmpty()) {
        file.delete()
        return@synchronized
    }
    val pages = JSONArray()
    for (p in draft.pages) pages.put(JSONObject().apply {
        put("uri", p.uri.toString())
        put("camera", p.fromCamera)
        put("looking", p.looking)
        p.hint?.let { put("hint", corners(it)) }
        p.found?.let { put("found", corners(it)) }
        put("quad", corners(p.setup.quad))
        put("rotation", p.setup.rotation)
        put("shape", p.setup.shape.name)
        put("look", p.setup.look.name)
        put("strength", p.setup.strength.toDouble())
        put("brightness", p.setup.brightness.toDouble())
        put("contrast", p.setup.contrast.toDouble())
        put("sharpen", p.setup.sharpen)
    })
    val text = JSONObject().put("current", draft.current).put("pages", pages).toString()
    runCatching {
        val out = file.startWrite()
        try {
            out.write(text.toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
        }
    }
    Unit
}

/** The saved scan, without pages whose photo has since been deleted. Null when there is nothing to restore. */
internal fun readDraft(context: Context): Draft? = synchronized(lock) {
    runCatching {
        val root = JSONObject(String(draftFile(context).readFully()))
        val list = root.getJSONArray("pages")
        val pages = (0 until list.length()).mapNotNull { i ->
            val o = list.getJSONObject(i)
            val uri = Uri.parse(o.getString("uri"))
            val gone = try {
                context.contentResolver.openFileDescriptor(uri, "r")?.close()
                false
            } catch (e: FileNotFoundException) {
                true
            } catch (e: Exception) {
                false   // for example no permission yet: keep the page
            }
            if (gone) null else DraftPage(
                uri, o.getBoolean("camera"), corners(o.optJSONArray("hint")), corners(o.optJSONArray("found")),
                o.getBoolean("looking"),
                PageSetup(
                    quad = corners(o.optJSONArray("quad")) ?: FullPage,
                    rotation = o.getInt("rotation"),
                    shape = ScanShape.valueOf(o.getString("shape")),
                    look = ScanLook.valueOf(o.getString("look")),
                    strength = o.getDouble("strength").toFloat(),
                    brightness = o.getDouble("brightness").toFloat(),
                    contrast = o.getDouble("contrast").toFloat(),
                    sharpen = o.getBoolean("sharpen")
                )
            )
        }
        if (pages.isEmpty()) null else Draft(pages, root.optInt("current"))
    }.getOrNull()
}