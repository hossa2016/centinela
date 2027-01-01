package com.hossa.centinela.nucleo

import org.junit.Assert.*
import org.junit.Test

class EntornoTest {
    private val hoy = "2026-12-31"
    private val limpio = Entorno(parche = "2026-11-01")
    private fun app(n: String, fabrica: Boolean = false, tienda: Boolean = false, confia: Boolean = false, vararg a: String) =
        AppEntorno("p.$n", n, fabrica, tienda, confia, a.toList())
    private fun peor(e: Entorno) = ReglasEntorno.revisar(e, hoy).firstOrNull()?.nivel

    @Test fun telefonoLimpioNoDaPuntos() {
        assertTrue(ReglasEntorno.revisar(limpio, hoy).isEmpty())
        val fabrica = limpio.copy(control = listOf(app("Launcher", true, a = arrayOf("notificaciones"))), teclados = listOf(app("Gboard", true)), sms = app("Mensajes", true))
        assertTrue(ReglasEntorno.revisar(fabrica, hoy).isEmpty())
    }
    @Test fun loGraveVaPrimero() {
        val e = limpio.copy(depuracion = true, espias = listOf(app("Sync")), control = listOf(app("X", a = arrayOf("accesibilidad"))))
        val l = ReglasEntorno.revisar(e, hoy)
        assertEquals(3, l.size); assertEquals(Nivel.PELIGRO, l[0].nivel); assertEquals("p.Sync", l[0].paquete)
    }
    @Test fun certificadoSoloSeRevisaPeroConVpnEsPeligro() {
        assertEquals(Nivel.REVISAR, peor(limpio.copy(certificados = listOf("Empresa"))))
        assertEquals(Nivel.PELIGRO, peor(limpio.copy(certificados = listOf("Empresa"), vpnActiva = true)))
    }
    @Test fun tecladoPropioDeConfianzaNoAlarma() {
        assertEquals(Nivel.REVISAR, peor(limpio.copy(teclados = listOf(app("Cristal")))))
        assertEquals(Nivel.BAJO, peor(limpio.copy(teclados = listOf(app("Cristal", confia = true)))))
        assertEquals(Nivel.BAJO, peor(limpio.copy(teclados = listOf(app("SwiftKey", tienda = true)))))
    }
    @Test fun parches() {
        assertEquals(Nivel.REVISAR, peor(limpio.copy(parche = "2026-06-01")))
        assertNull(peor(limpio.copy(parche = "2026-07-01"))); assertNull(peor(limpio.copy(parche = "")))
    }
    @Test fun avisaSoloDeLoNuevo() {
        val antes = ReglasEntorno.claves(limpio.copy(depuracion = true)).keys
        val hoy = ReglasEntorno.claves(limpio.copy(depuracion = true, teclados = listOf(app("Raro")), certificados = listOf("Z")))
        assertEquals(setOf("teclado|p.Raro", "certificado|Z"), ReglasEntorno.nuevas(antes, hoy).keys)
    }
    @Test fun laMismaVpnAvisaUnaSolaVez() {
        val con = ReglasEntorno.claves(limpio.copy(vpnActiva = true, appsVpn = listOf("A"))); val sin = ReglasEntorno.claves(limpio)
        var memoria = ReglasEntorno.recordar(emptySet(), con.keys)
        memoria = ReglasEntorno.recordar(memoria, sin.keys)
        assertTrue(ReglasEntorno.nuevas(memoria, con).isEmpty())
        assertEquals(1, ReglasEntorno.nuevas(memoria, ReglasEntorno.claves(limpio.copy(vpnActiva = true, appsVpn = listOf("A", "B")))).size)
    }
    @Test fun depuracionApagadaYEncendidaVuelveAAvisar() {
        val con = ReglasEntorno.claves(limpio.copy(depuracion = true))
        val memoria = ReglasEntorno.recordar(ReglasEntorno.recordar(emptySet(), con.keys), emptySet())
        assertEquals(setOf("depuracion"), ReglasEntorno.nuevas(memoria, con).keys)
    }
}
