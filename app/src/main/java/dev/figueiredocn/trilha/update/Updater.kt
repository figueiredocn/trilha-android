package dev.figueiredocn.trilha.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.figueiredocn.trilha.BuildConfig
import dev.figueiredocn.trilha.net.Net
import okhttp3.Request
import java.io.File

/** Atualizações pelas Releases do GitHub (sem a API limitada: usa o redirecionamento público). */
object Updater {
    const val REPO = "figueiredocn/trilha-android"
    const val PAGE = "https://github.com/$REPO/releases"

    data class Info(val version: String, val apkUrl: String, val page: String)

    private fun parse(v: String): List<Int> =
        Regex("\\d+").findAll(v).map { it.value.toInt() }.take(3).toList().let { it + List(3 - it.size) { 0 } }

    fun isNewer(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        val a = parse(remote); val b = parse(local)
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    /** Bloqueante. Retorna a versão nova ou null se já estiver atualizado. */
    fun check(): Info? {
        val req = Request.Builder().url("$PAGE/latest").head().header("User-Agent", Net.USER_AGENT).build()
        Net.client.newCall(req).execute().use { r ->
            if (r.code == 404) return null
            val final = r.request.url.toString()
            val tag = Regex("/releases/tag/([^/?#]+)").find(final)?.groupValues?.get(1) ?: return null
            val version = tag.trimStart('v', 'V')
            if (!isNewer(version)) return null
            return Info(version, "https://github.com/$REPO/releases/download/$tag/Trilha-$version.apk", "$PAGE/tag/$tag")
        }
    }

    /** Bloqueante. Baixa o APK para o cache. */
    fun download(ctx: Context, info: Info, progress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val dest = File(dir, "Trilha-${info.version}.apk")
        val part = File(dir, dest.name + ".part")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", Net.USER_AGENT).build()
        Net.client.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code} ao baixar a atualização" }
            val body = r.body ?: error("Resposta vazia")
            val total = body.contentLength()
            body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) progress((done * 100 / total).toInt())
                    }
                }
            }
        }
        if (dest.exists()) dest.delete()
        part.renameTo(dest)
        return dest
    }

    /** Abre o instalador do Android (na 1ª vez ele pede "permitir desta fonte"). */
    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
