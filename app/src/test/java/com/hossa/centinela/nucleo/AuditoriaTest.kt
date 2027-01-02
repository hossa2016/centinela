package com.hossa.centinela.nucleo

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que encontró la auditoría de la 0.7: que no vuelva. */
class AuditoriaTest {
    private val p = "android.permission."
    private val app = FichaApp("com.tv.x", "TVTap", tieneIcono = true)
    private fun permisos(vararg v: String) = v.map { p + it }.toSet()
    private fun nivel(m: String) = ReglasMensaje.revisar(m).nivel
    private fun temporal(nombre: String, b: ByteArray) = File(File.createTempFile("cen", "").apply { delete(); mkdir(); deleteOnExit() }, nombre).apply { writeBytes(b); deleteOnExit() }

    @Test fun ningunPrefijoCortaColombia() {
        for (x in listOf("+", "+5", "+57", "+573", "0057", "005", "57", "573", "5", "00", "033", "03300", "5730")) assertNull(x, Telefonos.prefijo(x))
        assertEquals("+58", Telefonos.prefijo("0058")); assertEquals("+57300", Telefonos.prefijo("57300")); assertEquals("+57601", Telefonos.prefijo("601"))
        assertEquals("018000", Telefonos.prefijo("018000"))
        for (x in listOf("+58", "+57300", "+57601", "018000")) assertEquals(x, Telefonos.prefijo(x))
    }
    @Test fun losOcultosYDelExteriorSuenanSiInsisten() {
        val t = 1_000_000_000L
        val f = Filtros(true, exterior = true, ocultas = true)
        fun antes(id: String) = listOf(Sospechoso(id, true, id, primera = 0, ultima = t - 60_000))
        for (id in listOf(ReglasLlamada.OCULTO, "+13051234567")) {
            assertEquals(Accion.SILENCIAR, ReglasLlamada.decidir(id, f, emptyList(), t).first)
            assertEquals(Accion.SONAR, ReglasLlamada.decidir(id, f, antes(id), t).first)
        }
        assertEquals(Accion.SILENCIAR, ReglasLlamada.decidir(ReglasLlamada.OCULTO, Filtros(true, desconocidas = true), emptyList(), t).first)
    }
    @Test fun estafasQueSeEscapaban() {
        for (m in listOf(
            "Hola, me lo puedes pasar? el código que te llegó por error", "Me regala la clave que le acaba de llegar por favor", "Tengo un pedido para usted. Me dicta el código de 6 dígitos que le llegó",
            "Dime el número que te llegó por mensaje", "Cambié de número, mándame \$200000", "Mami este es mi otro número, el micrófono no me sirve, necesito que me prestes 300k",
            "Compra por \$1.849.900. Si no la reconoce llame al 301 234 5678", "Pague el comparendo con descuento escribiendo al WhatsApp 3131234567",
            "Su préstamo fue aprobado, debe pagar el seguro de \$180.000 antes del desembolso", "Confirma tu llave Bre-B en http://breb-confirma.com",
            "Usted le estuvo escribiendo a una menor de edad, para arreglar consigne 2 millones", "Préstamos sin codeudor para reportados",
            "Somos del frente 33, debe pagar la cuota",
        )) assertNotEquals(m, Nivel.BAJO, nivel(m))
    }
    @Test fun mensajesNormalesQueAsustaban() {
        for (m in listOf(
            "Vecinos del bloque dos, recuerden pagar la administración", "El comandante de bomberos invita a colaborar con la rifa", "Salón del bloque norte: reunión de familia",
            "Colpensiones: su mesada ya fue consignada", "En el código del edificio me confirman mañana", "Me mandas la clave del wifi?", "Me regalas el código postal?",
            "Compra por \$45.000 en EXITO. Si no la reconoce llame al 018000912345", "Pagué la cuota del apartamento", "Me confirmas el código del pedido?",
            "El trabajo queda listo el martes, me debes 200 mil", "Necesito el número de Andrés", "Tu código es 482913, no lo compartas", "Páseme el contrato de arriendo firmado y mañana le consigno los 900.000",
        )) assertEquals(m, Nivel.BAJO, nivel(m))
        assertNotEquals(Nivel.PELIGRO, nivel("En la oficina usamos TeamViewer"))
    }
    @Test fun instaladoresTrampa() {
        assertNotEquals(Nivel.BAJO, ReglasApp.evaluar(app.copy(pedidos = permisos("REQUEST_INSTALL_PACKAGES"), declaraVpn = true)).nivel)
        assertNotEquals(Nivel.BAJO, ReglasApp.evaluar(app.copy(instaladorDentro = true)).nivel)
        assertEquals(Nivel.BAJO, ReglasApp.evaluar(app.copy(declaraVpn = true)).nivel)
        assertEquals(Nivel.BAJO, ReglasApp.evaluar(app.copy(deTienda = true, declaraVpn = true, pedidos = permisos("REQUEST_INSTALL_PACKAGES"))).nivel)
        assertEquals(Nivel.PELIGRO, ReglasApp.evaluar(app.copy(accesibilidadActiva = true, declaraAccesibilidad = true, pedidos = permisos("SYSTEM_ALERT_WINDOW"))).nivel)
        for (n in listOf("Protección Tarjetas", "Proteção Cartão", "Card Protect")) assertNotEquals(n, Nivel.BAJO, ReglasApp.evaluar(app.copy(nombre = n, pedidos = permisos("NFC"))).nivel)
    }
    @Test fun nombresInocentesNoSonPrestamos() {
        val pide = permisos("READ_CONTACTS", "ACCESS_FINE_LOCATION", "READ_MEDIA_IMAGES", "READ_CALL_LOG")
        for (n in listOf("Plataforma Educativa", "Platanitos", "Credibanco", "Crediseguro", "Cashflow", "Loan Calculator"))
            assertEquals(n, Nivel.BAJO, ReglasApp.evaluar(app.copy(nombre = n, deTienda = true, pedidos = pide)).nivel)
        for (n in listOf("CrediYa", "Préstamo Fácil", "Plata Ya", "Dinero Rápido", "Crédito Fácil"))
            assertEquals(n, Nivel.REVISAR, ReglasApp.evaluar(app.copy(nombre = n, deTienda = true, pedidos = pide)).nivel)
    }
    @Test fun permisosDadosDespues() {
        val antes = Cambios.foto(app)
        val tres = app.copy(concedidos = permisos("RECORD_AUDIO", "READ_CONTACTS", "ACCESS_FINE_LOCATION"))
        assertEquals(1, Cambios.comparar(antes, tres).size)
        assertTrue(Cambios.comparar(antes, tres.copy(deTienda = true)).none { "íntimas" in it })
        assertTrue(Cambios.comparar(antes, app.copy(concedidos = permisos("CAMERA"))).isEmpty())
        assertTrue(Cambios.comparar(Cambios.ponerAlDia(antes, tres), tres).isEmpty())
        // Un recuerdo viejo sí sabía si leía los SMS.
        assertEquals(1, Cambios.comparar(Cambios.ponerAlDia(antes, app.copy(concedidos = permisos("READ_SMS"))), app.copy(concedidos = permisos("READ_SMS"))).size)
    }
    @Test fun espiaQueNoEstaEnLaLista() {
        val x = AppEntorno("a", "Sync", false, false, false, listOf("usar el micrófono", "leer tus contactos"), sinIcono = true)
        assertEquals(Nivel.PELIGRO, ReglasEntorno.revisar(Entorno(intimas = listOf(x)), "2026-12-31").first().nivel)
        assertEquals(Nivel.REVISAR, ReglasEntorno.revisar(Entorno(intimas = listOf(x.copy(sinIcono = false))), "2026-12-31").first().nivel)
        val dos = x.copy(accesos = listOf("accesibilidad", "notificaciones"), sinIcono = false)
        assertEquals(Nivel.PELIGRO, ReglasEntorno.revisar(Entorno(control = listOf(dos)), "2026-12-31").first().nivel)
        assertEquals(Nivel.REVISAR, ReglasEntorno.revisar(Entorno(control = listOf(dos.copy(deTienda = true))), "2026-12-31").first().nivel)
    }
    @Test fun loQueNoSeLeyoNoSeOlvida() {
        val con = ReglasEntorno.claves(Entorno(certificados = listOf("CA"), huellas = listOf("aa")))
        val memoria = ReglasEntorno.recordar(emptySet(), con.keys)
        assertTrue(ReglasEntorno.nuevas(ReglasEntorno.recordar(memoria, emptySet(), setOf("certificados")), con).isEmpty())
        // Otro certificado con el mismo nombre sí avisa; uno recordado por la versión anterior, no.
        assertEquals(1, ReglasEntorno.nuevas(memoria, ReglasEntorno.claves(Entorno(certificados = listOf("CA", "CA"), huellas = listOf("aa", "bb")))).size)
        assertTrue(ReglasEntorno.nuevas(setOf("certificado|CA"), con).isEmpty())
    }
    @Test(timeout = 15_000) fun unPdfPreparadoNoAtasca() {
        val f = temporal("a.pdf", ("%PDF-1.4\n" + "stream endstream ".repeat(450_000)).toByteArray())
        ReglasArchivo.analizar(f)
    }
    @Test fun elPdfConCodigoComprimidoSeSigueViendo() {
        val b = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(b).use { it.write("1 0 << /S /JavaScript /JS (app.alert(1)) >>".toByteArray()) }
        val f = temporal("b.pdf", "%PDF-1.5\n1 0 obj << /Type /ObjStm /N 1 >> stream\n".toByteArray() + b.toByteArray() + "\nendstream".toByteArray())
        assertTrue(ReglasArchivo.analizar(f).hallazgos.any { it.titulo == "PDF con código" })
    }
    @Test(timeout = 25_000) fun unaBombaZipSeSenala() {
        val b = java.io.ByteArrayOutputStream()
        ZipOutputStream(b).use { z -> z.putNextEntry(ZipEntry("a.txt")); val cero = ByteArray(1_000_000); repeat(120) { z.write(cero) } }
        assertTrue(ReglasArchivo.analizar(temporal("a.zip", b.toByteArray())).hallazgos.any { it.titulo == "Comprimido anormal" })
    }
    @Test fun unInstaladorEscondidoEnOtro() {
        fun zip(vararg v: Pair<String, ByteArray>) = java.io.ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { z -> v.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c) } } }.toByteArray()
        val relleno = ByteArray(5000).also { java.util.Random(1).nextBytes(it) }
        val dentro = zip("AndroidManifest.xml" to relleno, "classes.dex" to relleno)
        assertTrue(ReglasArchivo.instaladorDentro(temporal("a.apk", zip("AndroidManifest.xml" to relleno, "assets/m.dat" to dentro))))
        assertFalse(ReglasArchivo.instaladorDentro(temporal("b.apk", zip("AndroidManifest.xml" to relleno, "assets/m.dat" to zip("datos.json" to relleno)))))
    }
    @Test fun versionPublicada() {
        assertEquals(Novedad(9, "0.8.0", "Cosas = nuevas"), Novedad.leer("codigo=9\nversion=0.8.0\ncambios=Cosas = nuevas\n"))
        for (x in listOf("", "Not Found", "codigo=x\nversion=1.0", "codigo=9\nversion=<b>")) assertNull(x, Novedad.leer(x))
    }
}
