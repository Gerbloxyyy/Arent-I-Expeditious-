package com.example.expeditious

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class Postcard(val id: String, val day: String, val photo: String, val text: String, val created: Long = 0L)
data class Exhibit(val id: String, val created: Long, val photo: String, val name: String, val desc: String)
data class Capsule(
    val id: String, val written: Long, val opens: Long,
    val span: String, val text: String, val opened: Boolean
)

val postcardOrder: Comparator<Postcard> =
    compareByDescending<Postcard> { it.day }.thenByDescending { it.created }

/** Plain JSON files plus JPEGs in the app's private storage. No database needed. */
class Store(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "data").apply { mkdirs() }
    private val photos = File(ctx.filesDir, "photos").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    private fun read(name: String): JSONArray =
        try { JSONArray(File(dir, "$name.json").readText()) } catch (e: Exception) { JSONArray() }

    private fun write(name: String, items: List<JSONObject>) {
        File(dir, "$name.json").writeText(JSONArray(items).toString())
    }

    private fun <T> readList(name: String, f: (JSONObject) -> T): List<T> {
        val a = read(name)
        return (0 until a.length()).map { f(a.getJSONObject(it)) }
    }

    fun loadPostcards() = readList("postcards") {
        Postcard(it.getString("id"), it.getString("day"), it.getString("photo"), it.getString("text"), it.optLong("created", 0L))
    }.sortedWith(postcardOrder)

    fun savePostcards(l: List<Postcard>) = write("postcards", l.map {
        JSONObject().put("id", it.id).put("day", it.day).put("photo", it.photo)
            .put("text", it.text).put("created", it.created)
    })

    fun loadExhibits() = readList("exhibits") {
        Exhibit(it.getString("id"), it.getLong("created"), it.getString("photo"), it.getString("name"), it.getString("desc"))
    }.sortedBy { it.created }

    fun saveExhibits(l: List<Exhibit>) = write("exhibits", l.map {
        JSONObject().put("id", it.id).put("created", it.created).put("photo", it.photo)
            .put("name", it.name).put("desc", it.desc)
    })

    fun loadCapsules() = readList("capsules") {
        Capsule(it.getString("id"), it.getLong("written"), it.getLong("opens"),
            it.getString("span"), it.getString("text"), it.getBoolean("opened"))
    }.sortedBy { it.opens }

    fun saveCapsules(l: List<Capsule>) = write("capsules", l.map {
        JSONObject().put("id", it.id).put("written", it.written).put("opens", it.opens)
            .put("span", it.span).put("text", it.text).put("opened", it.opened)
    })

    /** Copies a picked or captured image into private storage, downscaled. Returns the file name. */
    fun importPhoto(uri: Uri): String? = try {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            val m = maxOf(info.size.width, info.size.height)
            if (m > 1200) {
                val s = 1200f / m
                dec.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
            }
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val name = UUID.randomUUID().toString() + ".jpg"
        File(photos, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        name
    } catch (e: Exception) {
        null
    }

    fun loadBitmap(name: String, sample: Int = 1): ImageBitmap? =
        BitmapFactory.decodeFile(File(photos, name).path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()

    fun deletePhoto(name: String) { File(photos, name).delete() }

    /* ---- capsules ---- */

    fun scheduleCapsule(c: Capsule) {
        val delay = maxOf(0L, c.opens - System.currentTimeMillis())
        val req = OneTimeWorkRequestBuilder<CapsuleWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("id" to c.id))
            .addTag(c.id)
            .build()
        WorkManager.getInstance(ctx).enqueue(req)
    }

    fun cancelCapsule(id: String) { WorkManager.getInstance(ctx).cancelAllWorkByTag(id) }

    /* ---- daily postcard reminder (8 PM) ---- */

    fun reminderOn(): Boolean = prefs.getBoolean("reminder", false)

    fun setReminder(on: Boolean) {
        prefs.edit().putBoolean("reminder", on).apply()
        val wm = WorkManager.getInstance(ctx)
        if (on) {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(20, 0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMillis()
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniquePeriodicWork("daily-reminder", ExistingPeriodicWorkPolicy.UPDATE, req)
        } else {
            wm.cancelUniqueWork("daily-reminder")
        }
    }

    /* ---- backup: everything in one zip ---- */

    fun exportTo(uri: Uri): Boolean = try {
        val out = ctx.contentResolver.openOutputStream(uri)
        if (out == null) {
            false
        } else {
            ZipOutputStream(out).use { z ->
                dir.listFiles()?.forEach { f ->
                    z.putNextEntry(ZipEntry("data/${f.name}"))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
                photos.listFiles()?.forEach { f ->
                    z.putNextEntry(ZipEntry("photos/${f.name}"))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
            true
        }
    } catch (e: Exception) {
        false
    }

    /** Replaces everything on this phone with the contents of a backup zip. */
    fun importFrom(uri: Uri): Boolean = try {
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val tmpData = File(tmp, "data").apply { mkdirs() }
        val tmpPhotos = File(tmp, "photos").apply { mkdirs() }
        var n = 0
        val input = ctx.contentResolver.openInputStream(uri)
        if (input == null) {
            false
        } else {
            ZipInputStream(input).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val base = File(e.name).name
                    val target: File? = when {
                        e.isDirectory -> null
                        e.name.startsWith("data/") && base.endsWith(".json") -> File(tmpData, base)
                        e.name.startsWith("photos/") && base.endsWith(".jpg") -> File(tmpPhotos, base)
                        else -> null
                    }
                    if (target != null) {
                        target.outputStream().use { z.copyTo(it) }
                        n++
                    }
                    e = z.nextEntry
                }
            }
            if (n == 0) {
                false
            } else {
                dir.listFiles()?.forEach { it.delete() }
                photos.listFiles()?.forEach { it.delete() }
                tmpData.listFiles()?.forEach { it.copyTo(File(dir, it.name), true) }
                tmpPhotos.listFiles()?.forEach { it.copyTo(File(photos, it.name), true) }
                tmp.deleteRecursively()
                true
            }
        }
    } catch (e: Exception) {
        false
    }
}

class AppState(val store: Store) {
    var postcards by mutableStateOf(store.loadPostcards())
    var exhibits by mutableStateOf(store.loadExhibits())
    var capsules by mutableStateOf(store.loadCapsules())
    var reminder by mutableStateOf(store.reminderOn())

    fun add(p: Postcard) { postcards = (postcards + p).sortedWith(postcardOrder); store.savePostcards(postcards) }
    fun remove(p: Postcard) { store.deletePhoto(p.photo); postcards = postcards - p; store.savePostcards(postcards) }

    fun add(e: Exhibit) { exhibits = (exhibits + e).sortedBy { it.created }; store.saveExhibits(exhibits) }
    fun remove(e: Exhibit) { store.deletePhoto(e.photo); exhibits = exhibits - e; store.saveExhibits(exhibits) }

    fun add(c: Capsule) {
        capsules = (capsules + c).sortedBy { it.opens }
        store.saveCapsules(capsules)
        store.scheduleCapsule(c)
    }
    fun open(c: Capsule) {
        capsules = capsules.map { if (it.id == c.id) it.copy(opened = true) else it }
        store.saveCapsules(capsules)
    }
    fun remove(c: Capsule) {
        store.cancelCapsule(c.id)
        capsules = capsules - c
        store.saveCapsules(capsules)
    }

    fun changeReminder(on: Boolean) { store.setReminder(on); reminder = on }

    fun restore(uri: Uri): Boolean {
        if (!store.importFrom(uri)) return false
        capsules.forEach { store.cancelCapsule(it.id) }
        postcards = store.loadPostcards()
        exhibits = store.loadExhibits()
        capsules = store.loadCapsules()
        val now = System.currentTimeMillis()
        capsules.filter { it.opens > now }.forEach { store.scheduleCapsule(it) }
        return true
    }
}
