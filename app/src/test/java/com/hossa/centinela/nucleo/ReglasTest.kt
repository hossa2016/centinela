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
}
