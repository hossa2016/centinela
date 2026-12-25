package com.hossa.centinela.nucleo

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

enum class Tipo(val texto: String) {
    APK("instalador de Android"), DEX("código de Android"), ELF("programa de Linux o Android"),
    EXE("programa de Windows"), ZIP("archivo comprimido"), PDF("PDF"), HTML("página web"),
    IMAGEN("imagen"), VIDEO("video"), OTRO("otro tipo"),
}

data class AnalisisArchivo(val tipo: Tipo, val hallazgos: List<Hallazgo>)

object ReglasArchivo {
    private const val LIMITE = 8 * 1024 * 1024
    // Archivo de prueba estándar e inofensivo que usan todos los antivirus. Va partido a propósito.
    private val EICAR = "X5O!P%@AP[4\\PZX54(P^)7CC)7}" + "\$EICAR-STANDARD-ANTIVIRUS" + "-TEST-FILE!\$H+H*"

    private val INOFENSIVAS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp", "mp4", "3gp", "mkv", "mov", "avi", "webm",
        "mp3", "ogg", "opus", "m4a", "wav", "pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "vcf",
    )
    private val INSTALADORES = setOf("apk", "apks", "xapk", "apkm")

    @Throws(IOException::class)
    fun analizar(archivo: File): AnalisisArchivo {
        val nombre = archivo.name
        val ext = extension(nombre)
        val cabeza = leer(archivo, 512)
        val h = mutableListOf<Hallazgo>()
        var tipo = tipoPorCabeza(cabeza, ext)

        if (tipo == Tipo.ZIP) {
            try {
                ZipFile(archivo).use { z ->
                    if (z.getEntry("AndroidManifest.xml") != null) tipo = Tipo.APK
                    else if (ext !in INSTALADORES &&
                        z.entries().asSequence().take(20_000).any { extension(it.name) == "apk" }
                    ) h += Hallazgo(
                        "Trae un instalador adentro",
                        "Este comprimido contiene un APK. Es una forma común de pasar malware por chat o correo.", 30,
                    )
                }
            } catch (e: Exception) {
                if (ext in INSTALADORES) h += Hallazgo(
                    "Instalador dañado o manipulado",
                    "No se puede abrir de forma normal. Puede ser una descarga incompleta o un intento de evitar que lo revisen.", 35,
                )
            }
        }

        if (tipo in setOf(Tipo.APK, Tipo.DEX, Tipo.ELF, Tipo.EXE) && ext in INOFENSIVAS) h += Hallazgo(
            "Archivo disfrazado",
            "Su nombre termina en «.$ext», pero por dentro es un ${tipo.texto}. No lo abras.", 85,
        )
        val partes = nombre.lowercase().split('.').map { it.trim() }
        if (partes.size >= 3 && partes.last() in INSTALADORES + setOf("exe", "scr", "js", "vbs", "bat") &&
            partes[partes.size - 2] in INOFENSIVAS
        ) h += Hallazgo(
            "Nombre engañoso",
            "Aparenta ser «.${partes[partes.size - 2]}», pero en realidad es «.${partes.last()}».", 60,
        )
        if (nombre.any { it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }) h += Hallazgo(
            "Nombre con letras invisibles",
            "Usa caracteres ocultos que cambian el orden del texto para esconder qué tipo de archivo es.", 60,
        )
        if (tipo == Tipo.APK && ext !in INOFENSIVAS) h += Hallazgo(
            "Es un instalador",
            "Al abrirlo instala una app que no pasó por la tienda. Si no lo buscaste tú, bórralo.", 10,
        )

        if (String(cabeza, Charsets.ISO_8859_1).trimStart().startsWith(EICAR)) h += Hallazgo(
            "Archivo de prueba EICAR",
            "Es el archivo inofensivo que se usa para comprobar que un antivirus funciona. La detección sirve.", 100,
        )
        if (tipo == Tipo.PDF) {
            val t = String(leer(archivo, LIMITE), Charsets.ISO_8859_1)
            if (Regex("/Launch\\b").containsMatchIn(t)) h += Hallazgo(
                "PDF que intenta abrir programas",
                "Contiene una orden para ejecutar algo fuera del documento. Un PDF normal no lo necesita.", 45,
            )
            if (Regex("/(JavaScript|JS)\\b").containsMatchIn(t)) h += Hallazgo(
                "PDF con código",
                "Trae instrucciones que se ejecutan al abrirlo. Algunos formularios legítimos también las usan.", 25,
            )
        }
        if (tipo == Tipo.HTML) {
            val t = String(leer(archivo, LIMITE), Charsets.ISO_8859_1)
            if (Regex("type\\s*=\\s*[\"']?password", RegexOption.IGNORE_CASE).containsMatchIn(t)) h += Hallazgo(
                "Página que pide una clave",
                "Es una página web guardada con un campo de contraseña. Así funcionan muchos engaños que llegan por chat o correo.", 40,
            )
        }
        return AnalisisArchivo(tipo, h)
    }

    private fun tipoPorCabeza(b: ByteArray, ext: String): Tipo {
        fun empieza(vararg v: Int) = b.size >= v.size && v.indices.all { (b[it].toInt() and 0xFF) == v[it] }
        val s = String(b, Charsets.ISO_8859_1)
        return when {
            empieza(0x50, 0x4B, 3, 4) || empieza(0x50, 0x4B, 5, 6) -> Tipo.ZIP
            s.startsWith("dex\n") -> Tipo.DEX
            empieza(0x7F, 0x45, 0x4C, 0x46) -> Tipo.ELF
            esExe(b) -> Tipo.EXE
            s.contains("%PDF-") -> Tipo.PDF
            empieza(0xFF, 0xD8, 0xFF) || empieza(0x89, 0x50, 0x4E, 0x47) || s.startsWith("GIF8") ||
                (s.startsWith("RIFF") && s.drop(8).startsWith("WEBP")) -> Tipo.IMAGEN
            s.drop(4).startsWith("ftyp") -> Tipo.VIDEO
            ext in setOf("html", "htm", "xhtml", "mht", "mhtml") ||
                s.trimStart().lowercase().let { it.startsWith("<!doctype html") || it.startsWith("<html") } -> Tipo.HTML
            else -> Tipo.OTRO
        }
    }

    /** «MZ» también puede empezar un texto cualquiera: se exige la firma PE donde el encabezado dice que está. */
    private fun esExe(b: ByteArray): Boolean {
        if (b.size < 64 || b[0] != 'M'.code.toByte() || b[1] != 'Z'.code.toByte()) return false
        var pe = 0
        for (i in 3 downTo 0) pe = (pe shl 8) or (b[0x3C + i].toInt() and 0xFF)
        return pe >= 64 && pe + 1 < b.size && b[pe] == 'P'.code.toByte() && b[pe + 1] == 'E'.code.toByte()
    }

    private fun extension(nombre: String) = nombre.substringAfterLast('.', "").trim().lowercase()

    // readNBytes solo existe desde Android 13, por eso se lee a mano.
    private fun leer(f: File, max: Int): ByteArray = f.inputStream().use { e ->
        val b = ByteArray(minOf(max.toLong(), maxOf(f.length(), 512L)).toInt())
        var n = 0
        while (n < b.size) {
            val r = e.read(b, n, b.size - n)
            if (r < 0) break
            n += r
        }
        b.copyOf(n)
    }
}
