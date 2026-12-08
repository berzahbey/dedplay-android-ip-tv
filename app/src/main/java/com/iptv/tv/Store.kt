package com.iptv.tv

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/** Kaynaklar, favoriler, gizli gruplar ve onbellek burada saklanir. */
private const val BACKUP_NAME = "iptv_backup.json"

/** Yedege girmeyen ayarlar: kaynaklar ayrica yazilir; cihaza ozel olanlar (kayit planlari, guncelleme zamani). */
private val BACKUP_EXCLUDE = setOf("sources", "active", "lastUpdateCheck", "recJobs", "recVolume")

class Store(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    fun loadSources(): List<Source> {
        // Bozuk / yarim yazilmis kayit uygulamanin acilista cokmesine yol acmasin:
        // okunamayan kaynak atlanir, hicbiri okunamiyorsa bos liste doner.
        val text = prefs.getString("sources", "[]") ?: "[]"
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                Source(
                    o.getString("id"), o.getString("name"), o.getString("type"),
                    o.optString("url"), o.optString("host"), o.optString("user"), o.optString("pass")
                )
            }.getOrNull()
        }
    }

    fun saveSources(list: List<Source>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("type", it.type)
                .put("url", it.url).put("host", it.host).put("user", it.user).put("pass", it.pass))
        }
        prefs.edit().putString("sources", arr.toString()).apply()
    }

    var activeSourceId: String
        get() = prefs.getString("active", "") ?: ""
        set(v) { prefs.edit().putString("active", v).apply() }

    var streamExt: String
        get() = prefs.getString("ext", "m3u8") ?: "m3u8"
        set(v) { prefs.edit().putString("ext", v).apply() }

    var lastChannelId: String
        get() = prefs.getString("lastChannel", "") ?: ""
        set(v) { prefs.edit().putString("lastChannel", v).apply() }

    /** Her kaynak icin son izlenen kanal (kaynak degisince kendi son kanaliyla acilir). */
    fun lastChannelFor(sourceId: String): String =
        prefs.getString("lastCh_$sourceId", null) ?: lastChannelId

    fun setLastChannel(sourceId: String, channelId: String) {
        prefs.edit().putString("lastCh_$sourceId", channelId).putString("lastChannel", channelId).apply()
    }

    /** Uygulamadan cikilirken coklu ekran acik miydi (tekrar acilinca coklu ekranla baslar). */
    var lastScreenMulti: Boolean
        get() = prefs.getBoolean("lastScreenMulti", false)
        set(v) { prefs.edit().putBoolean("lastScreenMulti", v).apply() }

    /** Coklu ekranda secili karo. */
    var multiFocus: Int
        get() = prefs.getInt("multiFocus", 0)
        set(v) { prefs.edit().putInt("multiFocus", v).apply() }

    /** Coklu ekran karo goruntusu: 0 Sigdir, 1 Doldur (kirp), 2 Uzat. */
    var multiFit: Int
        get() = prefs.getInt("multiFit", 1)
        set(v) { prefs.edit().putInt("multiFit", v).apply() }

    /** 0 = Sigdir, 1 = Doldur (kirp), 2 = Uzat */
    var resizeMode: Int
        get() = prefs.getInt("resize", 0)
        set(v) { prefs.edit().putInt("resize", v).apply() }

    /** 0 = Dusuk, 1 = Normal, 2 = Yuksek tampon */
    var bufferMode: Int
        get() = prefs.getInt("buffer", 1)
        set(v) { prefs.edit().putInt("buffer", v).apply() }

    /** Uygulama acilisi: 0 = favorilerdeki ilk kanal, 1 = son izlenen kanal */
    var startMode: Int
        // Varsayilan: son izlenen kanal (uygulama kapatildigi haliyle acilir)
        get() = prefs.getInt("startMode", 1)
        set(v) { prefs.edit().putInt("startMode", v).apply() }

    /** Tema rengi (THEMES sirasi). */
    var theme: Int
        get() = prefs.getInt("theme", 0)
        set(v) { prefs.edit().putInt("theme", v).apply() }

    /** Son otomatik guncelleme denetimi (ms). */
    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0L)
        set(v) { prefs.edit().putLong("lastUpdateCheck", v).apply() }

    /** Otomatik liste yenileme: REFRESH_LABELS sirasi (varsayilan: haftada bir). */
    var refreshMode: Int
        get() = prefs.getInt("refreshMode", 3)
        set(v) { prefs.edit().putInt("refreshMode", v).apply() }

    /** M3U taramasinda calismayan bulunan kanallar gizlensin mi. */
    var hideDead: Boolean
        get() = prefs.getBoolean("hideDead", false)
        set(v) { prefs.edit().putBoolean("hideDead", v).apply() }

    /** TV liste boyutu: 0 = kucuk, 1 = buyuk */
    var listSize: Int
        get() = prefs.getInt("listSize", 0)
        set(v) { prefs.edit().putInt("listSize", v).apply() }

    /** Satir basina afis: 0 = otomatik */
    var posterCols: Int
        get() = prefs.getInt("posterCols", 0)
        set(v) { prefs.edit().putInt("posterCols", v).apply() }

    /** Goruntu cozucu: 0 = otomatik, 1 = donanim, 2 = yazilim */
    var decoderMode: Int
        get() = prefs.getInt("decoder", 0)
        set(v) { prefs.edit().putInt("decoder", v).apply() }

    /** Bolum gorunumu: 0 = izgara, 1 = liste. Varsayilan: canli TV liste, film / dizi afisli izgara. */
    fun viewMode(kind: String): Int = prefs.getInt("view:$kind", if (kind == "live") 1 else 0)
    fun setViewMode(kind: String, v: Int) { prefs.edit().putInt("view:$kind", v).apply() }

    /** Geri tusu: 0 = iki kez basinca cikar, 1 = cikmaz (sadece Home). */
    var backExit: Int
        get() = prefs.getInt("backExit", 0)
        set(v) { prefs.edit().putInt("backExit", v).apply() }

    /** Kanal grubuna gore yayin akisi saat duzeltmesi (saat). Saglayici saati yanlis girdiginde. */
    fun epgOffset(group: String): Int = prefs.getInt("epgOff:$group", 0)
    fun setEpgOffset(group: String, hours: Int) { prefs.edit().putInt("epgOff:$group", hours).apply() }

    /**
     * Tercih edilen ses dili. Varsayilan Turkce: tercih yoksa oynatici TV'nin
     * sistem dilini (orn. Hollandaca) secerdi. (Yeni anahtar: eski kayit sifirlanir.)
     */
    var audioLang: String
        get() = prefs.getString("audioLang2", "tr") ?: "tr"
        set(v) { prefs.edit().putString("audioLang2", v.ifEmpty { "tr" }).apply() }

    /** Altyazi tercihi: "" = varsayilan, "off" = kapali, diger = dil kodu */
    var subLang: String
        get() = prefs.getString("subLang", "") ?: ""
        set(v) { prefs.edit().putString("subLang", v).apply() }

    fun loadSet(key: String): Set<String> = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
    fun saveSet(key: String, v: Set<String>) { prefs.edit().putStringSet(key, HashSet(v)).apply() }

    // ----- yedekleme / geri yukleme -----
    /** Yedegi olusturur; nereye yazildigini dondurur. */
    fun createBackup(): String {
        val json = JSONObject().apply {
            put("version", 2)
            put("timestamp", System.currentTimeMillis())
            put("activeSourceId", activeSourceId)
            put("streamExt", streamExt)

            val sourcesArr = JSONArray()
            loadSources().forEach {
                sourcesArr.put(JSONObject().apply {
                    put("id", it.id)
                    put("name", it.name)
                    put("type", it.type)
                    put("url", it.url)
                    put("host", it.host)
                    put("user", it.user)
                    put("pass", it.pass)
                    // Cihaza yuklenmis M3U dosyasi: icerigi de yedege girer (yeni cihazda da acilsin)
                    if (it.type == "m3ufile") {
                        runCatching { File(it.url).takeIf { f -> f.exists() }?.readText(Charsets.UTF_8) }
                            .getOrNull()?.let { text -> put("fileContent", text) }
                    }
                })
            }
            put("sources", sourcesArr)

            // Tum ayarlar (tema, goruntu orani, tampon, acilis, geri tusu, liste yenileme, ses/altyazi dili,
            // EPG saat farklari, gizli / calismayan kanallar, coklu ekran duzeni ve karolari, son kanallar ...)
            val all = JSONObject()
            for ((k, v) in prefs.all) {
                if (k in BACKUP_EXCLUDE) continue
                val o = JSONObject()
                when (v) {
                    is Boolean -> o.put("t", "b").put("v", v)
                    is Int -> o.put("t", "i").put("v", v)
                    is Long -> o.put("t", "l").put("v", v)
                    is Float -> o.put("t", "f").put("v", v.toDouble())
                    is String -> o.put("t", "s").put("v", v)
                    is Set<*> -> o.put("t", "set").put("v", JSONArray(v.filterIsInstance<String>()))
                    else -> continue
                }
                all.put(k, o)
            }
            put("prefs", all)

            val favArr = JSONArray()
            loadSet("fav").forEach { favArr.put(it) }
            put("favorites", favArr)

            val hiddenArr = JSONArray()
            loadSet("hidden").forEach { hiddenArr.put(it) }
            put("hidden", hiddenArr)
        }

        val text = json.toString(2)
        // 1) Uygulamanin kendi klasoru (her zaman yazilabilir)
        val own = privateBackupFile()
        own.parentFile?.mkdirs()
        own.writeText(text, Charsets.UTF_8)
        // 2) Herkese acik Download klasoru (Android 10+ icin MediaStore uzerinden)
        val publicOk = runCatching { writePublicDownload(text) }.getOrDefault(false)
        return if (publicOk) "Download/$BACKUP_NAME" else own.absolutePath
    }

    fun restoreBackup(): Boolean {
        val text = readBackupText() ?: return false
        return restoreFromText(text)
    }

    /** Yedek metnini (iptv_backup.json icerigi) geri yukler. Gecersizse false. */
    fun restoreFromText(text: String): Boolean {
        val json = try { JSONObject(text) } catch (_: Exception) { return false }
        if (!json.has("sources")) return false

        if (json.has("sources")) {
            val arr = json.getJSONArray("sources")
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                var url = o.optString("url")
                // Yedekteki M3U dosyasi icerigini bu cihaza yaz
                if (o.optString("type") == "m3ufile" && o.has("fileContent")) {
                    runCatching {
                        val dir = File(ctx.filesDir, "m3u").apply { mkdirs() }
                        val f = File(dir, o.getString("id") + ".m3u")
                        f.writeText(o.getString("fileContent"), Charsets.UTF_8)
                        url = f.absolutePath
                    }
                }
                Source(
                    o.getString("id"), o.getString("name"), o.getString("type"),
                    url, o.optString("host"), o.optString("user"), o.optString("pass")
                )
            }
            saveSources(list)
        }

        if (json.has("activeSourceId")) {
            activeSourceId = json.optString("activeSourceId")
        }

        if (json.has("streamExt")) {
            streamExt = json.optString("streamExt", "m3u8")
        }

        if (json.has("favorites")) {
            val arr = json.getJSONArray("favorites")
            val set = (0 until arr.length()).map { arr.getString(it) }.toSet()
            saveSet("fav", set)
        }

        if (json.has("hidden")) {
            val arr = json.getJSONArray("hidden")
            val set = (0 until arr.length()).map { arr.getString(it) }.toSet()
            saveSet("hidden", set)
        }

        // Surum 2: tum ayarlar
        json.optJSONObject("prefs")?.let { all ->
            val e = prefs.edit()
            val keys = all.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k in BACKUP_EXCLUDE) continue
                val o = all.optJSONObject(k) ?: continue
                runCatching {
                    when (o.optString("t")) {
                        "b" -> e.putBoolean(k, o.getBoolean("v"))
                        "i" -> e.putInt(k, o.getInt("v"))
                        "l" -> e.putLong(k, o.getLong("v"))
                        "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                        "s" -> e.putString(k, o.getString("v"))
                        "set" -> {
                            val a = o.getJSONArray("v")
                            e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toHashSet())
                        }
                        else -> {}
                    }
                }
            }
            e.apply()
        }

        return true
    }

    private fun privateBackupFile(): File {
        val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
        return File(dir, BACKUP_NAME)
    }

    private fun publicBackupFile(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), BACKUP_NAME)

    private fun writePublicDownload(text: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) {
            val f = publicBackupFile()
            f.parentFile?.mkdirs()
            f.writeText(text, Charsets.UTF_8)
            return true
        }
        val resolver = ctx.contentResolver
        findOwnDownload()?.let { resolver.delete(it, null, null) }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, BACKUP_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        val out = resolver.openOutputStream(uri) ?: return false
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return true
    }

    /** Bu uygulamanin Download klasorune daha once yazdigi yedek (Android 10+). */
    private fun findOwnDownload(): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val coll = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        ctx.contentResolver.query(
            coll, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(BACKUP_NAME), null
        )?.use { c ->
            if (c.moveToFirst()) return ContentUris.withAppendedId(coll, c.getLong(0))
        }
        return null
    }

    /** Yedegi sirasiyla: Download (MediaStore), Download (dosya), uygulama klasoru. */
    private fun readBackupText(): String? {
        runCatching {
            findOwnDownload()?.let { uri ->
                ctx.contentResolver.openInputStream(uri)?.use { return it.readBytes().toString(Charsets.UTF_8) }
            }
        }
        runCatching {
            val f = publicBackupFile()
            if (f.canRead()) return f.readText(Charsets.UTF_8)
        }
        runCatching {
            val f = privateBackupFile()
            if (f.exists()) return f.readText(Charsets.UTF_8)
        }
        return null
    }

    // ----- onbellek -----
    /**
     * Liste onbellegi. Ayristirici (M3uParser) degisince surum artirilir: eski surumle okunmus
     * listeler (orn. v1.9.30 oncesi type="video" filmlerin canli kanal sanilmasi) bir kez yeniden okunur.
     */
    private fun cacheFile(sourceId: String) = File(ctx.cacheDir, "lib${LIB_CACHE_VERSION}_$sourceId.bin")

    fun saveLibrary(sourceId: String, lib: Library) {
        runCatching {
            ObjectOutputStream(cacheFile(sourceId).outputStream().buffered()).use {
                it.writeObject(Library(ArrayList(lib.live), ArrayList(lib.movies), ArrayList(lib.series), lib.updated))
            }
        }
    }

    fun loadLibrary(sourceId: String): Library? = runCatching {
        val f = cacheFile(sourceId)
        if (!f.exists()) return null
        ObjectInputStream(f.inputStream().buffered()).use { it.readObject() as Library }
    }.getOrNull()

    fun clearCache(sourceId: String) { cacheFile(sourceId).delete() }

    /** Eski surum onbellek dosyalarini siler (yer kaplamasin). */
    fun cleanupOldCaches() {
        runCatching {
            ctx.cacheDir.listFiles()?.forEach { f ->
                val n = f.name
                if (n.endsWith(".bin") && n.startsWith("lib") && !n.startsWith("lib${LIB_CACHE_VERSION}_")) f.delete()
            }
        }
    }

    // ---------- Coklu ekran karo secimi kaliciligi ----------
    /** Coklu ekrandaki her karo icin secilen kaynak + kanal kalici olarak saklanir. */
    fun saveMultiTiles(tiles: List<MultiChannel?>) {
        val arr = JSONArray()
        tiles.forEach { ch ->
            val o = JSONObject()
            o.put("sourceId", ch?.sourceId ?: "")
            o.put("itemId", ch?.item?.id ?: "")
            o.put("itemName", ch?.item?.name ?: "")
            o.put("itemLogo", ch?.item?.logo ?: "")
            o.put("itemGroup", ch?.item?.group ?: "")
            o.put("itemUrl", ch?.item?.url ?: "")
            o.put("itemKind", ch?.item?.kind ?: "")
            arr.put(o)
        }
        prefs.edit().putString("multiTiles", arr.toString()).apply()
    }

    fun loadMultiTiles(): List<MultiChannel?> {
        val text = prefs.getString("multiTiles", "") ?: ""
        if (text.isEmpty()) return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        // Bos karo (itemId bos) null olarak kalir; karolarin sirasi korunur
        return (0 until arr.length()).map { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                val id = o.optString("itemId")
                val url = o.optString("itemUrl")
                if (id.isEmpty() || url.isEmpty()) null
                else MultiChannel(
                    o.optString("sourceId"),
                    Item(id, o.optString("itemName"), o.optString("itemLogo"), o.optString("itemGroup"), url, o.optString("itemKind").ifEmpty { "live" })
                )
            }.getOrNull()
        }
    }

    fun saveMultiLayout(layout: Int) {
        prefs.edit().putInt("multiLayout", layout).apply()
    }

    fun loadMultiLayout(): Int {
        return prefs.getInt("multiLayout", 2)
    }
}