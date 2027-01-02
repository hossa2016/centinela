package com.hossa.centinela.nucleo

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

enum class Tipo(val texto: String) {
    APK("instalador de Android"), PAQUETE("paquete con instaladores de Android"), DEX("código de Android"),
    ELF("programa de Linux o Android"), EXE("programa de Windows"), ZIP("archivo comprimido"), PDF("PDF"),
    HTML("página web"), IMAGEN("imagen"), VIDEO("video"), OTRO("otro tipo"),
}

data class AnalisisArchivo(val tipo: Tipo, val hallazgos: List<Hallazgo>)

object ReglasArchivo {
    private const val LIMITE = 8 * 1024 * 1024
    // Archivo de prueba estándar e inofensivo que usan todos los antivirus. Va partido a propósito.
    val EICAR = "X5O!P%@AP[4\\PZX54(P^)7CC)7}" + "\$EICAR-STANDARD-ANTIVIRUS" + "-TEST-FILE!\$H+H*"

    private const val PLAZO = 20_000L
    private const val TOPE_ABIERTO = 300_000_000L
    private val INCOMPLETO = Hallazgo(
        "No lo revisé completo", "Es demasiado grande o tarda demasiado en abrirse. Lo que alcancé a mirar no mostró nada raro.", 10, ciego = true,
    )

    private val MEDIOS = setOf(
        "jpg", "jpeg", "jfif", "png", "gif", "webp", "avif", "heic", "heif", "bmp", "svg", "mp4", "m4v", "3gp", "mkv", "mov",
        "avi", "webm", "mpg", "mpeg", "mp3", "ogg", "opus", "m4a", "aac", "flac", "wav", "pdf", "txt", "csv", "vcf", "rtf",
    )
    private val OFICINA = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx")
    private val DOCUMENTOS = OFICINA + setOf("pdf", "txt")
    private val INOFENSIVAS = MEDIOS + setOf("doc", "docx", "docm", "xls", "xlsx", "xlsm", "ppt", "pptx", "odt", "ods", "epub", "html", "htm")
    private val PAQUETES = setOf("apks", "xapk", "apkm")
    private val INSTALADORES = PAQUETES + "apk"
    private val EJECUTABLES = INSTALADORES + setOf("exe", "scr", "js", "vbs", "bat", "cmd", "lnk", "jar", "msi", "hta")

    @Throws(IOException::class)
    fun analizar(archivo: File): AnalisisArchivo {
        // Los puntos y espacios del final no cambian el archivo, pero esconden la extensión.
        val nombre = archivo.name.trimEnd('.', ' ').replace(Regex("[\\s_\\p{Cf}&&[^\\u202A-\\u202E\\u2066-\\u2069]]+(?=\\.)"), "")
        val ext = extension(nombre)
        val cabeza = leer(archivo, 1024)
        val h = mutableListOf<Hallazgo>()
        var tipo = tipoPorCabeza(cabeza, ext)

        val zipAlFinal = tipo != Tipo.ZIP && ext in MEDIOS + INSTALADORES && terminaEnZip(archivo)
        if (tipo == Tipo.ZIP || zipAlFinal) when (val z = Indice.leer(archivo)) {
            is Indice.Leido -> {
                val apkDentro = z.nombres.any { extension(it) == "apk" }
                when {
                    // Por extensión primero: un paquete puede traer un manifiesto de adorno.
                    ext in PAQUETES && apkDentro -> tipo = Tipo.PAQUETE
                    "AndroidManifest.xml" in z.nombres && ext !in setOf("aar", "jar") -> tipo = Tipo.APK
                    tipo == Tipo.ZIP -> {
                        if (z.nombres.any { extension(it) in INSTALADORES }) h += Hallazgo(
                            "Trae un instalador adentro",
                            "Este comprimido contiene una app. Es una forma común de pasar malware por chat o correo.", 30,
                        )
                        if (z.conClave) h += Hallazgo(
                            "Comprimido con clave",
                            "No puedo revisar lo que trae. A veces es por privacidad y a veces para que los antivirus no miren: " +
                                "ábrelo solo si sabes quién lo mandó.", 25, ciego = true,
                        )
                        if (z.nombres.any { it.endsWith("vbaProject.bin") }) h += Hallazgo(
                            "Documento con macros",
                            "Trae un programa adentro. En el celular casi no afecta, pero no lo abras en un computador.", 25,
                        )
                        if (ext in MEDIOS) h += Hallazgo(
                            "Archivo disfrazado",
                            "Su nombre termina en «.$ext», pero por dentro es un archivo comprimido.", 40,
                        )
                        if (!z.conClave && ext !in INOFENSIVAS) dentro(archivo)?.let { h += it }
                    }
                }
                if (tipo in setOf(Tipo.APK, Tipo.PAQUETE) && (z.conClave || zipAlFinal)) h += Hallazgo(
                    "Instalador alterado",
                    "Está modificado de una forma que confunde a los programas que lo revisan. Un instalador normal no viene así.", 40,
                )
            }
            Indice.Ilegible -> if (tipo == Tipo.ZIP) h += when (ext) {
                in INSTALADORES -> Hallazgo(
                    "Instalador dañado o manipulado",
                    "No se puede abrir de forma normal. Puede ser una descarga incompleta o un intento de evitar que lo revisen.", 35, ciego = true,
                )
                in MEDIOS -> Hallazgo(
                    "Archivo disfrazado que no se deja abrir",
                    "Dice ser «.$ext», por dentro es un comprimido y está alterado para que no lo revisen. No lo abras.", 60,
                )
                else -> Hallazgo("No pude revisarlo por dentro", "Puede ser una descarga incompleta. Vuelve a bajarlo si lo necesitas.", 25, ciego = true)
            }
            Indice.Enorme -> h += Hallazgo(
                "Comprimido anormal", "Su índice es gigantesco. Se usa para bloquear a los programas que intentan revisarlo.", 40,
            )
        }

        if (String(cabeza, 0, minOf(4, cabeza.size), Charsets.ISO_8859_1) == "Rar!" ||
            (cabeza.size > 5 && cabeza[0] == '7'.code.toByte() && cabeza[1] == 'z'.code.toByte() && cabeza[2] == 0xBC.toByte())
        ) h += Hallazgo(
            "No pude revisarlo por dentro",
            "Es un comprimido RAR o 7z y no sé abrirlos. Si te llegó sin esperarlo, no lo abras.", 25, ciego = true,
        )
        if (ext in INSTALADORES && tipo == Tipo.OTRO) h += Hallazgo(
            "No parece un instalador de verdad", "Su nombre dice que instala una app, pero por dentro no lo es. No lo abras.", 30,
        )
        if (tipo == Tipo.HTML && ext in OFICINA) h += Hallazgo(
            "Archivo disfrazado", "Su nombre dice que es un documento, pero por dentro es una página web.", 40,
        )

        val programa = tipo in setOf(Tipo.APK, Tipo.DEX, Tipo.ELF, Tipo.EXE)
        when {
            programa && ext in INOFENSIVAS -> h += Hallazgo(
                "Archivo disfrazado", "Su nombre termina en «.$ext», pero por dentro es un ${tipo.texto}. No lo abras.", 85,
            )
            tipo == Tipo.APK && ext in setOf("", "zip", "bin") -> h += Hallazgo(
                "Instalador sin identificar", "Es una app de Android, pero su nombre no lo dice.", 25,
            )
            tipo == Tipo.APK && ext !in INSTALADORES -> h += Hallazgo(
                "Archivo disfrazado", "Por dentro es un instalador de Android, aunque su nombre termina en «.$ext».", 60,
            )
        }
        val partes = nombre.lowercase().split('.').map { it.trim() }
        if (partes.size >= 3 && partes.last() in EJECUTABLES &&
            partes[partes.size - 2] in INOFENSIVAS - setOf("csv", "html", "htm", "txt", "svg")
        ) h += Hallazgo(
            "Nombre engañoso",
            "Aparenta ser «.${partes[partes.size - 2]}», pero en realidad es «.${partes.last()}».", 60,
        )
        if (partes.size >= 3 && partes.last() in setOf("html", "htm", "svg") && partes[partes.size - 2] in DOCUMENTOS) h += Hallazgo(
            "Nombre engañoso", "Aparenta ser un documento, pero es una página web. Suelen pedir tu clave.", 35,
        )
        if (nombre.any { it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }) h += Hallazgo(
            "Nombre con letras invisibles",
            "Usa caracteres ocultos que cambian el orden del texto para esconder qué tipo de archivo es.", 60,
        )
        if (tipo in setOf(Tipo.APK, Tipo.PAQUETE) && ext in INSTALADORES) h += Hallazgo(
            "Es un instalador",
            "Al abrirlo instala una app que no pasó por la tienda. Si no lo buscaste tú, bórralo.", 10,
        )

        // Solo el archivo de prueba exacto: con algo más pegado detrás, no es una prueba.
        if (h.isEmpty() && archivo.length() <= 128 && String(cabeza, Charsets.ISO_8859_1).trimStart().startsWith(EICAR)) h += Hallazgo(
            "Archivo de prueba EICAR",
            "Es el archivo inofensivo que se usa para comprobar que un antivirus funciona. La detección sirve.", 100,
        )
        if (tipo == Tipo.PDF) pdf(String(leer(archivo, LIMITE), Charsets.ISO_8859_1), h)
        if (tipo == Tipo.HTML) html(String(leer(archivo, LIMITE), Charsets.ISO_8859_1), ext, h)
        return AnalisisArchivo(tipo, h)
    }

    private fun pdf(crudo: String, h: MutableList<Hallazgo>) {
        // Dentro de stream…endstream hay fotos y fuentes: ahí cualquier texto aparece por azar.
        val t = StringBuilder()
        var inflado = 0
        var i = 0
        while (i < crudo.length) {
            val a = crudo.indexOf("stream", i)
            if (a < 0) { t.append(crudo, i, crudo.length); break }
            t.append(crudo, i, a)
            val b = crudo.indexOf("endstream", a + 6)
            // Sin cierre no es un bloque de datos: puede ser un truco para que se deje de leer.
            if (b < 0) { t.append(crudo, a, crudo.length); break }
            // Algunos PDF guardan sus instrucciones comprimidas en bloques ObjStm.
            // Se busca solo un poco hacia atrás: hacerlo hasta el principio permitía atascar la revisión con un PDF preparado.
            val inicio = maxOf(i, a - 300)
            if (inflado < 16_000_000 && crudo.substring(inicio, a).contains("/ObjStm")) inflar(crudo.substring(a + 6, b)).let { inflado += it.length; t.append(it) }
            i = b + 9
        }
        // PDF permite escribir /JavaScript como /J#61vaScript.
        val texto = Regex("#([0-9A-Fa-f]{2})").replace(t) { it.groupValues[1].toInt(16).toChar().toString() }
        if (Regex("/Launch\\b").containsMatchIn(texto)) h += Hallazgo(
            "PDF que intenta abrir programas",
            "Contiene una orden para ejecutar algo fuera del documento. Un PDF normal no lo necesita.", 45,
        )
        if (Regex("/(JavaScript|JS)\\b").containsMatchIn(texto)) {
            val formulario = Regex("AF(Number|Date|Simple|Special|Time|Percent|Range)").containsMatchIn(texto)
            h += Hallazgo(
                "PDF con código",
                if (formulario) "Trae instrucciones para calcular o revisar un formulario. Es normal en formularios."
                else "Trae instrucciones que se ejecutan al abrirlo. Un documento corriente no las necesita.", if (formulario) 10 else 25,
            )
        }
        val enlaces = Regex("/URI\\s*\\(([^)]{4,500})\\)").findAll(texto).map { it.groupValues[1] }.distinct().take(50)
            .map { ReglasEnlace.analizar(it) }.filter { it.informe.nivel != Nivel.BAJO && !it.acortado }.toList()
        enlaces.maxByOrNull { it.informe.puntaje }?.let {
            h += Hallazgo(
                "PDF con un enlace sospechoso",
                "Lleva a «${Textos.visible(it.sitio, 60)}». ${it.informe.hallazgos.first().titulo}.", if (it.informe.nivel == Nivel.PELIGRO) 60 else 30,
            )
        }
    }

    private fun inflar(bloque: String): String {
        val inflador = Inflater()
        return try {
            inflador.setInput(bloque.trimStart('\r', '\n').toByteArray(Charsets.ISO_8859_1))
            val salida = ByteArray(1024 * 1024)
            String(salida, 0, inflador.inflate(salida), Charsets.ISO_8859_1)
        } catch (e: DataFormatException) {
            ""
        } finally {
            inflador.end()
        }
    }

    /** Mira la cabecera de lo que hay dentro de un comprimido, un nivel, con tope de datos leídos. */
    private fun dentro(f: File): Hallazgo? {
        var leido = 0L
        val b = ByteArray(32 * 1024)
        val hasta = System.currentTimeMillis() + PLAZO
        // Todo lo que se descomprime cuenta, aunque no interese: un archivo de pocos KB puede abrirse en gigas.
        fun agotado(): Hallazgo? = when {
            leido > 50_000_000L && leido > f.length() * 200 -> Hallazgo(
                "Comprimido anormal", "Pesa poco, pero al abrirse se vuelve gigantesco. Se usa para bloquear a los programas que lo revisan. No lo abras.", 40,
            )
            leido > TOPE_ABIERTO || System.currentTimeMillis() > hasta -> INCOMPLETO
            else -> null
        }
        try {
            ZipInputStream(f.inputStream().buffered()).use { z ->
                repeat(3000) {
                    val e = z.nextEntry ?: return null
                    if (e.isDirectory) return@repeat
                    val nombre = Textos.visible(e.name.substringAfterLast('/'), 60)
                    val ext = extension(e.name)
                    val partes = nombre.lowercase().split('.').map { it.trim() }
                    if (partes.size >= 3 && partes.last() in EJECUTABLES && partes[partes.size - 2] in INOFENSIVAS - setOf("csv", "html", "htm", "txt", "svg"))
                        return Hallazgo("Trae un archivo con nombre engañoso", "Adentro viene «$nombre», que aparenta ser otra cosa. No lo abras.", 60)
                    val cabeza = ByteArray(4)
                    var n = 0
                    while (n < 4) { val r = z.read(cabeza, n, 4 - n); if (r < 0) break; n += r }
                    if (n == 4 && cabeza[0] == 0x50.toByte() && cabeza[1] == 0x4B.toByte() && cabeza[2] == 3.toByte() && ext !in INSTALADORES) {
                        // Un ZIP dentro de otro: se buscan sus nombres tal como aparecen escritos en las cabeceras.
                        val junto = StringBuilder(String(cabeza, Charsets.ISO_8859_1))
                        while (true) {
                            val r = z.read(b)
                            if (r < 0) break
                            leido += r
                            agotado()?.let { return it }
                            junto.append(String(b, 0, r, Charsets.ISO_8859_1))
                            if ("AndroidManifest.xml" in junto && ext != "aar") return Hallazgo(
                                "Trae una app escondida", "Adentro viene «$nombre», que en realidad es un instalador de Android. No lo abras.", if (ext == "zip") 40 else 60,
                            )
                            if (Regex("\\.apk(PK|[\\u0000-\\u001f])").containsMatchIn(junto)) return Hallazgo(
                                "Trae un instalador adentro", "Viene dentro de otro comprimido, un truco para que no lo revisen.", 40,
                            )
                            if (junto.length > 64_000) junto.delete(0, junto.length - 200)
                        }
                    }
                    while (true) {
                        val r = z.read(b)
                        if (r < 0) break
                        leido += r
                        agotado()?.let { return it }
                    }
                }
                if (z.nextEntry != null) return INCOMPLETO
            }
        } catch (e: ZipException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return null
    }

    /** ¿Un instalador de Android trae otro guardado entre sus archivos? Mira las cabeceras y abre solo lo que parece un comprimido. */
    fun instaladorDentro(apk: File): Boolean = try {
        ZipFile(apk).use { z ->
            val hasta = System.currentTimeMillis() + PLAZO
            val b = ByteArray(32 * 1024)
            var leido = 0L
            fun trae(e: java.util.zip.ZipEntry): Boolean = z.getInputStream(e).use { s ->
                var n = s.read(b)
                if (n < 4 || b[0] != 0x50.toByte() || b[1] != 0x4B.toByte() || b[2] != 3.toByte()) return false
                val junto = StringBuilder()
                while (n >= 0) {
                    junto.append(String(b, 0, n, Charsets.ISO_8859_1))
                    if ("AndroidManifest.xml" in junto) return true
                    if (junto.length > 64_000) junto.delete(0, junto.length - 200)
                    leido += n
                    if (leido > TOPE_ABIERTO || System.currentTimeMillis() > hasta) return false
                    n = s.read(b)
                }
                false
            }
            z.entries().asSequence().take(20_000).any { !it.isDirectory && it.size > 2000 && System.currentTimeMillis() < hasta &&
                (it.name.startsWith("assets/") || it.name.startsWith("res/raw/") || '/' !in it.name) && trae(it) }
        }
    } catch (e: IOException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    private fun html(t: String, ext: String, h: MutableList<Hallazgo>) {
        fun tiene(r: String) = Regex(r, RegexOption.IGNORE_CASE).containsMatchIn(t)
        if (tiene("type\\s*=\\s*[\"']?password")) h += Hallazgo(
            "Página que pide una clave",
            "Es una página web guardada con un campo de contraseña. Así funcionan muchos engaños que llegan por chat o correo.", 40,
        )
        else if (tiene("<input[^>]{0,300}(clave|contrase|password|cvv|token|otp)")) h += Hallazgo(
            "Página que pide una clave", "Es una página guardada que pide claves o códigos. Los bancos no mandan páginas por chat ni correo.", 40,
        )
        if (tiene("eval\\s*\\(\\s*(String\\.fromCharCode|atob|unescape)")) h += Hallazgo(
            "Página que esconde su contenido", "Trae instrucciones cifradas para que no se pueda revisar.", 40,
        )
        if (tiene("href\\s*=\\s*[\"']?data:[^>]{0,200}download|download[^>]{0,200}href\\s*=\\s*[\"']?data:")) h += Hallazgo(
            "Página que fabrica un archivo", "Trae un archivo escondido y lo descarga sin que pase por ningún filtro.", 45,
        )
        if (t.length < 5000 && tiene("location(\\.href)?\\s*(=|\\.replace\\s*\\()\\s*[\"']https?:")) h += Hallazgo(
            "Página que te lleva a otra", "Al abrirla salta sola a un sitio de internet.", 30,
        )
        if (tiene("createObjectURL|msSaveBlob") && tiene("atob\\(|fromCharCode|Uint8Array") && tiene("download"))
            h += Hallazgo("Página que fabrica un archivo", "Al abrirla arma un archivo y lo descarga sin que pase por ningún filtro.", 50)
        else if (tiene("document\\.write\\s*\\(\\s*(atob|unescape|decodeURIComponent)")) h += Hallazgo(
            "Página que esconde su contenido", "Lo que muestra viene cifrado para que no se pueda revisar.", 40,
        )
        if (tiene("http-equiv\\s*=\\s*[\"']?refresh[^>]{0,80}url\\s*=\\s*[\"']?https?:")) h += Hallazgo(
            "Página que te lleva a otra", "Al abrirla salta sola a un sitio de internet.", 30,
        )
        if (ext == "svg" && tiene("<script|\\son(load|click|begin|mouseover)\\s*=")) h += Hallazgo(
            "Imagen con código", "Es un dibujo que ejecuta instrucciones al abrirse en el navegador. Una imagen normal no las trae.", 45,
        )
    }

    private fun tipoPorCabeza(b: ByteArray, ext: String): Tipo {
        fun empieza(vararg v: Int) = b.size >= v.size && v.indices.all { (b[it].toInt() and 0xFF) == v[it] }
        val s = String(b, Charsets.ISO_8859_1)
        return when {
            empieza(0x50, 0x4B, 3, 4) || empieza(0x50, 0x4B, 5, 6) -> Tipo.ZIP
            s.startsWith("dex\n") -> Tipo.DEX
            empieza(0x7F, 0x45, 0x4C, 0x46) -> Tipo.ELF
            esExe(b) -> Tipo.EXE
            s.trimStart().startsWith("%PDF-") || (ext == "pdf" && s.contains("%PDF-")) -> Tipo.PDF
            empieza(0xFF, 0xD8, 0xFF) || empieza(0x89, 0x50, 0x4E, 0x47) || s.startsWith("GIF8") ||
                (s.startsWith("RIFF") && s.drop(8).startsWith("WEBP")) -> Tipo.IMAGEN
            s.drop(4).startsWith("ftyp") -> Tipo.VIDEO
            ext in setOf("html", "htm", "xhtml", "mht", "mhtml", "svg") ||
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

    /** Un archivo puede ser a la vez una foto y un comprimido pegado detrás. */
    private fun terminaEnZip(f: File): Boolean = f.length() > 22 && RandomAccessFile(f, "r").use { r ->
        r.seek(r.length() - 22)
        r.readInt() == 0x504B0506
    }

    fun extension(nombre: String) = nombre.substringAfterLast('/').substringAfterLast('.', "").trim().lowercase()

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

/**
 * Lee solo los nombres de un ZIP, a mano y con tope de memoria. ZipFile rechaza los archivos con marcas falsas de
 * cifrado y puede agotar la memoria con un índice gigante: dos trucos para que no los revisen.
 */
sealed interface Indice {
    data class Leido(val nombres: Set<String>, val conClave: Boolean) : Indice
    data object Ilegible : Indice
    data object Enorme : Indice

    companion object {
        private const val TOPE = 16L * 1024 * 1024
        private const val MAX_NOMBRES = 100_000

        fun leer(f: File): Indice = RandomAccessFile(f, "r").use { r ->
            val largo = r.length()
            if (largo < 22) return Ilegible
            val cola = ByteArray(minOf(largo, 22L + 65_535).toInt())
            r.seek(largo - cola.size)
            r.readFully(cola)
            val fin = (cola.size - 22 downTo 0).firstOrNull { cola.entero(it) == 0x06054B50L } ?: return Ilegible
            val tam = cola.entero(fin + 12)
            val pos = cola.entero(fin + 16)
            if (tam == 0xFFFFFFFFL || pos == 0xFFFFFFFFL) return Ilegible
            if (tam > TOPE) return Enorme
            // Puede haber datos pegados antes del ZIP: el índice termina justo donde empieza el cierre.
            val real = largo - cola.size + fin - tam
            val b = listOf(pos, real).distinct().firstNotNullOfOrNull { p ->
                if (p < 0 || p + tam > largo || tam < 46) null else {
                    val x = ByteArray(tam.toInt())
                    r.seek(p)
                    r.readFully(x)
                    x.takeIf { it.entero(0) == 0x02014B50L }
                }
            } ?: return if (tam == 0L) Leido(emptySet(), false) else Ilegible
            val nombres = LinkedHashSet<String>()
            var clave = false
            var i = 0
            // El número de entradas que declara el archivo puede ser falso: se recorre hasta el final.
            while (i + 46 <= b.size && b.entero(i) == 0x02014B50L) {
                val n = b.corto(i + 28)
                if (i + 46 + n > b.size) break
                if (nombres.size < MAX_NOMBRES) nombres += String(b, i + 46, n, Charsets.UTF_8)
                if (b.corto(i + 8) and 1 != 0) clave = true
                i += 46 + n + b.corto(i + 30) + b.corto(i + 32)
            }
            Leido(nombres, clave)
        }

        private fun ByteArray.corto(i: Int) = (this[i].toInt() and 0xFF) or ((this[i + 1].toInt() and 0xFF) shl 8)
        private fun ByteArray.entero(i: Int) = corto(i).toLong() or (corto(i + 2).toLong() shl 16)
    }
}
