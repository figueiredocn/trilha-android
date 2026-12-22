package dev.figueiredocn.trilha.terms

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import dev.figueiredocn.trilha.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Termo de uso com aceite obrigatório.
 * Ao aceitar, grava na pasta interna do app (files/termos/):
 *   TERMOS-v<versão>.md   cópia integral do texto aceito
 *   aceite.json           comprovante do aceite atual
 *   aceites.log           histórico de todos os aceites neste aparelho
 */
object Terms {
    /** Mude esta versão quando o texto do TERMOS.md mudar: o app pede novo aceite. */
    const val VERSION = "1.0"
    private const val ASSET = "termos.md"

    @Serializable
    data class Acceptance(
        val termos_versao: String,
        val aceito_em: String,
        val aceito_em_utc: String,
        val app: String,
        val app_versao: String,
        val app_versao_codigo: Int,
        val aparelho: String,
        val android: String,
        val sha256_termos: String,
        val arquivo_termos: String,
        val declaracao: String,
    )

    private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

    fun dir(ctx: Context) = File(ctx.filesDir, "termos").apply { mkdirs() }
    private fun receipt(ctx: Context) = File(dir(ctx), "aceite.json")

    fun text(ctx: Context): String = ctx.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun license(ctx: Context): String = ctx.assets.open("LICENSE.txt").bufferedReader().use { it.readText() }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun current(ctx: Context): Acceptance? = runCatching {
        json.decodeFromString(Acceptance.serializer(), receipt(ctx).readText())
    }.getOrNull()

    /** Aceite válido = mesma versão e o mesmo texto (hash) do termo embutido no app. */
    fun isAccepted(ctx: Context): Boolean {
        val a = current(ctx) ?: return false
        return a.termos_versao == VERSION && a.sha256_termos == sha256(text(ctx))
    }

    fun accept(ctx: Context): Acceptance {
        val txt = text(ctx)
        val now = OffsetDateTime.now()
        val copyName = "TERMOS-v$VERSION.md"
        File(dir(ctx), copyName).writeText(txt, Charsets.UTF_8)
        val a = Acceptance(
            termos_versao = VERSION,
            aceito_em = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            aceito_em_utc = now.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            app = "Trilha para Android (${ctx.packageName})",
            app_versao = BuildConfig.VERSION_NAME,
            app_versao_codigo = BuildConfig.VERSION_CODE,
            aparelho = "${Build.MANUFACTURER} ${Build.MODEL}",
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sha256_termos = sha256(txt),
            arquivo_termos = "files/termos/$copyName",
            declaracao = "O usuário leu e aceitou os Termos de Uso e Licença do Trilha, " +
                "declarando ser o único responsável pelo uso do aplicativo e do conteúdo acessado.",
        )
        val body = json.encodeToString(Acceptance.serializer(), a)
        val tmp = File(dir(ctx), "aceite.json.tmp")
        tmp.writeText(body, Charsets.UTF_8)
        tmp.renameTo(receipt(ctx))
        File(dir(ctx), "aceites.log").appendText(
            "${a.aceito_em} | termos v${a.termos_versao} | sha256 ${a.sha256_termos} | " +
                "app ${a.app_versao} | ${a.aparelho} | ${a.android}\n", Charsets.UTF_8)
        return a
    }

    /** Compartilha o comprovante (aceite.json, cópia do termo e histórico) para auditoria. */
    fun exportIntent(ctx: Context): Intent {
        val files = dir(ctx).listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }.orEmpty()
        val uris = ArrayList(files.map { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", it) })
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "Trilha — comprovante de aceite dos termos")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Exportar comprovante")
    }
}
