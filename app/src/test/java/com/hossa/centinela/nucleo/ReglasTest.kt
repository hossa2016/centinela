package com.hossa.centinela.nucleo

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReglasTest {
    @get:Rule val tmp = TemporaryFolder()
    private val p = "android.permission."

    private fun app(f: FichaApp) = ReglasApp.evaluar(f)
    private fun nivel(a: AnalisisArchivo) = Informe.de(a.hallazgos).nivel
    private fun archivo(nombre: String, datos: ByteArray) = tmp.newFile(nombre).apply { writeBytes(datos) }
    private fun zip(nombre: String, vararg entradas: String): File = tmp.newFile(nombre).also { f ->
        ZipOutputStream(f.outputStream()).use { z -> entradas.forEach { z.putNextEntry(ZipEntry(it)); z.write(1) } }
    }

    @Test fun troyanoBancarioEsPeligro() {
        val per = setOf(p + "READ_SMS", p + "SYSTEM_ALERT_WINDOW")
        val i = app(FichaApp("a.b", "Linterna", pedidos = per, concedidos = per, accesibilidadActiva = true))
        assertEquals(Nivel.PELIGRO, i.nivel)
    }
    @Test fun appPropiaCompiladaEnCasaEsBajo() =
        assertEquals(Nivel.BAJO, app(FichaApp("com.hossa.limpiafotos", "Limpia Fotos", tieneIcono = true, depurable = true)).nivel)
    @Test fun permisoPedidoPeroNegadoNoCuentaComoLectura() {
        val i = app(FichaApp("a.b", "X", pedidos = setOf(p + "READ_SMS"), tieneIcono = true))
        assertFalse(i.hallazgos.any { it.titulo == "Lee tus SMS" })
    }
    @Test fun accesibilidadDeTiendaNoEsPeligroPeroSeMuestra() {
        val i = app(FichaApp("a.b", "Ayuda", deTienda = true, accesibilidadActiva = true))
        assertEquals(Nivel.BAJO, i.nivel); assertEquals(1, i.hallazgos.size)
    }
    @Test fun bancoFueraDeTienda() {
        assertEquals(Nivel.PELIGRO, app(FichaApp("x.y", "Banco de Bogotá")).nivel)
        assertEquals(Nivel.BAJO, app(FichaApp("x.y", "Nequi", deTienda = true)).nivel)
    }
    @Test fun whatsappFalsoYVerdadero() {
        assertEquals(Nivel.PELIGRO, app(FichaApp("com.gbwhatsapp", "WhatsApp")).nivel)
        assertEquals(Nivel.BAJO, app(FichaApp("com.whatsapp", "WhatsApp", tieneIcono = true)).nivel)
    }
    @Test fun apkDisfrazadoDeFoto() {
        val a = ReglasArchivo.analizar(zip("foto.jpg", "AndroidManifest.xml", "classes.dex"))
        assertEquals(Tipo.APK, a.tipo); assertEquals(Nivel.PELIGRO, nivel(a))
    }
    @Test fun apkNormalEsBajo() {
        val a = ReglasArchivo.analizar(zip("app.apk", "AndroidManifest.xml", "classes.dex"))
        assertEquals(Tipo.APK, a.tipo); assertEquals(Nivel.BAJO, nivel(a))
    }
    @Test fun dobleExtension() =
        assertEquals(Nivel.PELIGRO, nivel(ReglasArchivo.analizar(zip("factura.pdf.apk", "AndroidManifest.xml"))))
    @Test fun wordNormalNoAlerta() =
        assertTrue(ReglasArchivo.analizar(zip("tarea.docx", "word/document.xml")).hallazgos.isEmpty())
    @Test fun zipConApk() =
        assertEquals(Nivel.REVISAR, nivel(ReglasArchivo.analizar(zip("fotos.zip", "ver/album.apk"))))
    @Test fun apkRoto() =
        assertEquals(Nivel.REVISAR, nivel(ReglasArchivo.analizar(archivo("app.apk", byteArrayOf(0x50, 0x4B, 3, 4, 9, 9)))))
    @Test fun eicar() {
        val t = "X5O!P%@AP[4\\PZX54(P^)7CC)7}" + "\$EICAR-STANDARD-ANTIVIRUS" + "-TEST-FILE!\$H+H*"
        assertEquals(68, t.length)
        assertEquals(Nivel.PELIGRO, nivel(ReglasArchivo.analizar(archivo("eicar.txt", t.toByteArray()))))
    }
    @Test fun pdfs() {
        assertTrue(ReglasArchivo.analizar(archivo("a.pdf", "%PDF-1.4 /Type /Catalog".toByteArray())).hallazgos.isEmpty())
        assertEquals(Nivel.REVISAR, nivel(ReglasArchivo.analizar(archivo("b.pdf", "%PDF-1.4 /S /Launch /F".toByteArray()))))
    }
    @Test fun paginaQuePideClave() =
        assertEquals(Nivel.REVISAR, nivel(ReglasArchivo.analizar(archivo("banco.html", "<html><input type='password'>".toByteArray()))))
    @Test fun textoQueEmpiezaPorMZNoEsPrograma() =
        assertTrue(ReglasArchivo.analizar(archivo("n.txt", ("MZ" + "a".repeat(300)).toByteArray())).hallazgos.isEmpty())
    @Test fun vacioYNombreInvertido() {
        assertTrue(ReglasArchivo.analizar(archivo("v.txt", ByteArray(0))).hallazgos.isEmpty())
        assertEquals(Nivel.PELIGRO, nivel(ReglasArchivo.analizar(archivo("a\u202Egpj.x", ByteArray(3)))))
    }

    private val lista by lazy { Conocidas(File("src/main/assets/espias.tsv").let { if (it.exists()) it else File("app/" + it.path) }.readLines().asSequence()) }

    @Test fun listaDeEspiasCarga() {
        assertTrue(lista.total > 4000)
        assertEquals("TheTruthSpy", lista.app(FichaApp("com.apspy.app", "Sync")))
        assertEquals("TheTruthSpy", lista.app(FichaApp("x.y", "Sync", certificados = setOf("31A6ECECD97CF39BC4126B8745CD94A7C30BF81C"))))
        assertNull(lista.app(FichaApp("com.whatsapp", "WhatsApp")))
        assertNull(lista.app(FichaApp("x.y", "S", deFabrica = true, certificados = setOf("31A6ECECD97CF39BC4126B8745CD94A7C30BF81C"))))
    }
    @Test fun espiaDeTiendaNoSeRebaja() {
        val i = app(FichaApp("a.b", "X", deTienda = true, espia = "Y"))
        assertEquals(Nivel.PELIGRO, i.nivel); assertTrue(i.confirmado)
    }
    @Test fun appDeFabricaConMuchosPermisosNoAlerta() {
        val per = setOf(p + "READ_SMS", p + "SYSTEM_ALERT_WINDOW", p + "SEND_SMS")
        assertTrue(app(FichaApp("com.android.mms", "Mensajes", deFabrica = true, pedidos = per, concedidos = per)).hallazgos.isEmpty())
    }
    @Test fun cambios() {
        val v1 = FichaApp("a.b", "X", firma = "A", pedidos = setOf(p + "INTERNET"))
        val foto = Cambios.foto(v1)
        assertTrue(Cambios.comparar(foto, v1).isEmpty())
        assertTrue(Cambios.comparar(foto, v1.copy(pedidos = v1.pedidos + (p + "VIBRATE"))).isEmpty())
        assertEquals(listOf("Ahora pide permiso para leer tus SMS."), Cambios.comparar(foto, v1.copy(pedidos = v1.pedidos + (p + "READ_SMS"))))
        assertEquals(2, Cambios.comparar(foto, v1.copy(firma = "B", accesibilidadActiva = true)).size)
    }

    private fun enlace(t: String) = ReglasEnlace.revisar(t).single()
    private fun nivelDe(t: String) = enlace(t).informe.nivel

    @Test fun paginasOficialesNoAlertan() = listOf(
        "https://www.nequi.com.co/ayuda", "https://clientes.nequi.com.co/recargas", "https://www.bancolombia.com/personas",
        "https://bancol.co/abc", "https://www.fcm.org.co/simit", "https://www.dian.gov.co/", "https://bogota.gov.co/x",
        "https://www.google.com/search?q=nequi", "https://es.wikipedia.org/wiki/Meridiano", "https://www.eltiempo.com/nequi-estafa",
        "https://music.youtube.com/watch?v=1", "https://wa.me/573001234567", "https://github.com/hossa2016/centinela",
        "https://obsidian.md/", "https://www.meridiano.net/",
    ).forEach { assertEquals(it, Nivel.BAJO, nivelDe(it)) }

    @Test fun imitaciones() = listOf(
        "https://nequi-verificacion.com/login", "http://bancolombia.com.seguro-cliente.xyz/", "https://banc0lombia.com",
        "https://bancolonbia.com/ingreso", "https://sucursal-bancolombia.web.app", "https://nequicolombia.app",
        "https://dian.pag.mobi/", "https://simit-pagos.com", "https://www.bancolombia.com@evil.com/x",
        "https://b\u0430ncolombia.com", "https://xn--bncolombia-dfg.com", "https://daviplaat.com",
    ).forEach { assertEquals(it, Nivel.PELIGRO, nivelDe(it)) }

    @Test fun mensajesCompletos() {
        val m = enlace("SIMIT: Tiene un comparendo en cobro jurídico, evite sanciones: https://dctosviales.com/2026.")
        assertEquals("https://dctosviales.com/2026", m.url); assertEquals(Nivel.PELIGRO, m.informe.nivel)
        assertEquals(Nivel.REVISAR, nivelDe("Mira esto bit.ly/3abc")); assertTrue(enlace("Mira esto bit.ly/3abc").acortado)
        assertEquals(Nivel.REVISAR, nivelDe("Instala https://ejemplo.com/app.apk"))
        assertTrue(ReglasEnlace.revisar("Hola, nos vemos a las 3.30 p.m. escríbeme a yo@correo.com").isEmpty())
        assertEquals(2, ReglasEnlace.revisar("https://a.com y www.b.co").size)
        assertEquals(Nivel.REVISAR, nivelDe("http://192.168.10.5/x"))
    }
    @Test fun listaDescargadaIgualALaIncluida() {
        val d = File("/home/claude/ext/ind")
        org.junit.Assume.assumeTrue(d.exists())
        val filas = ListaEchap.convertir(File(d, "ioc.yaml").readText(), File(d, "samples.csv").readText())
        assertTrue(ListaEchap.pareceCompleta(filas))
        val f = listOf(File("app/src/main/assets/espias.tsv"), File("src/main/assets/espias.tsv")).first { it.exists() }
        val incluida = f.readLines().drop(1).toSet()
        assertEquals("faltan", emptyList<String>(), (incluida - filas.toSet()).take(5))
        assertEquals("sobran", emptyList<String>(), (filas.toSet() - incluida).take(5))
        assertFalse(ListaEchap.pareceCompleta(filas.take(1000)))
    }

    private fun alterado(nombre: String): File {
        val b = zip("tmp-$nombre", "AndroidManifest.xml", "classes.dex").readBytes()
        for (i in 0 until b.size - 4) if (b[i] == 0x50.toByte() && b[i + 1] == 0x4B.toByte() && b[i + 2] == 1.toByte() && b[i + 3] == 2.toByte())
            b[i + 8] = (b[i + 8].toInt() or 1).toByte()
        return archivo(nombre, b)
    }
    private fun puntos(f: File) = Informe.de(ReglasArchivo.analizar(f).hallazgos)

    @Test fun instaladoresAlteradosNuncaSonRiesgoBajo() {
        assertNotEquals(Nivel.BAJO, puntos(alterado("a.apk")).nivel)
        assertEquals(Nivel.PELIGRO, puntos(alterado("a.jpg")).nivel)
        val apk = zip("limpio.apk", "AndroidManifest.xml", "classes.dex").readBytes()
        assertNotEquals(Nivel.BAJO, puntos(archivo("prefijo.apk", "basura basura".toByteArray() + apk)).nivel)
        assertNotEquals(Nivel.BAJO, puntos(archivo("eicar.apk", ReglasArchivo.EICAR.toByteArray() + apk)).nivel)
        assertTrue(puntos(archivo("eicar2.apk", ReglasArchivo.EICAR.toByteArray() + apk)).hallazgos.none { "EICAR" in it.titulo })
        assertNotEquals(Nivel.BAJO, puntos(archivo("no.apk", "hola".toByteArray())).nivel)
    }
    @Test fun comprimidosPorDentro() {
        val apk = zip("x.apk", "AndroidManifest.xml", "classes.dex").readBytes()
        fun con(nombre: String, interno: String, datos: ByteArray) = tmp.newFile(nombre).also { f ->
            ZipOutputStream(f.outputStream()).use { it.putNextEntry(ZipEntry(interno)); it.write(datos) }
        }
        assertEquals(Nivel.PELIGRO, puntos(con("fotos.zip", "foto.jpg", apk)).nivel)
        val hijo = con("hijo.zip", "a.apk", apk).readBytes()
        assertNotEquals(Nivel.BAJO, puntos(con("padre.zip", "b.zip", hijo)).nivel)
        assertEquals(Nivel.PELIGRO, puntos(con("doc.zip", "Factura.pdf.exe", ByteArray(9))).nivel)
        assertEquals(Nivel.BAJO, puntos(con("tareas.zip", "tarea.docx", zip("t.docx", "word/document.xml").readBytes())).nivel)
        assertTrue(puntos(archivo("v.rar", "Rar!1234".toByteArray())).sinRevisar)
    }
    @Test fun nombresPegados() {
        listOf("GBWhatsApp", "NequiApp", "Bancol0mbia", "Davi Plata", "Banco Bogotá", "Servicio de Play Protect", "Nu Colombia")
            .forEach { assertEquals(it, Nivel.PELIGRO, app(FichaApp("a.b", it, tieneIcono = true)).nivel) }
        listOf("Stickers para WhatsApp", "Monochrome", "Iris", "RockPlay IA", "Cristal", "Calendario")
            .forEach { assertEquals(it, Nivel.BAJO, app(FichaApp("a.b", it, tieneIcono = true)).nivel) }
        assertEquals(Nivel.BAJO, app(FichaApp("org.thunderdog.challegram", "Telegram X", tieneIcono = true)).nivel)
    }
    @Test fun fachadasYRemitentes() {
        listOf(
            "Bancolombia: su cuenta fue bloqueada, verifique su cuenta en https://www.facebook.com/profile.php?id=1",
            "DIAN: embargo de cuentas, descargue el expediente https://drive.google.com/file/d/1abc/view",
            "https://l.facebook.com/l.php?u=https%3A%2F%2Fnequi-robo.com", "https://www.google.com/amp/s/nequi-robo.com",
            "bancolombia-pagos.lat/ingreso", "https://claropagos.shop", "https://instagrarn.com",
        ).forEach { assertNotEquals(it, Nivel.BAJO, nivelDe(it)) }
        listOf("https://www.bbva.com.ar/", "https://claro.com.pe/", "https://d3k472xyz.cloudfront.net/foto.jpg", "https://www.bbvaresearch.com/")
            .forEach { assertEquals(it, Nivel.BAJO, nivelDe(it)) }
    }
}
