package com.hossa.centinela.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LlamadasTest {
    private val t = 1_800_000_000_000L
    private val todo = Filtros(activo = true, exterior = true, ocultas = true, desconocidas = true)
    private fun de(n: String, d: Decision = Decision.VISTO, ultima: Long = 0) = Sospechoso(Telefonos.clave(n), true, n, primera = 0, ultima = ultima, decision = d)
    private fun accion(n: String, f: Filtros, l: List<Sospechoso> = emptyList()) = ReglasLlamada.decidir(Telefonos.clave(n), f, l, t).first

    @Test fun elMismoNumeroEscritoDistintoEsUnoSolo() {
        for (n in listOf("300 123 4567", "+57 300 1234567", "573001234567", "00573001234567", "(300) 123-4567")) assertEquals("+573001234567", Telefonos.clave(n))
        assertEquals("+576012345678", Telefonos.clave("6012345678"))
        assertEquals("123", Telefonos.clave("123"))
        assertEquals("018000912345", Telefonos.clave("018000912345"))
    }
    @Test fun describe() {
        assertEquals("Celular de Colombia", Telefonos.describir("+573001234567"))
        assertEquals("Fijo de Bogotá y Cundinamarca", Telefonos.describir("+576012345678"))
        assertEquals("De otro país: Venezuela", Telefonos.describir("+584121234567"))
        assertEquals("De otro país: República Dominicana", Telefonos.describir("+18091234567"))
        assertEquals("De otro país: Estados Unidos o Canadá", Telefonos.describir("+13051234567"))
        assertEquals("Línea gratuita", Telefonos.describir("018000912345"))
        assertEquals("300 123 4567", Telefonos.legible("+573001234567"))
    }
    @Test fun apagadoTodoSuena() = assertEquals(Accion.SONAR, accion("3001234567", todo.copy(activo = false), listOf(de("3001234567", Decision.BLOQUEADO))))
    @Test fun soloActivoNoCallaANadie() {
        for (n in listOf("3001234567", "+584121234567", "6012345678")) assertEquals(Accion.SONAR, accion(n, Filtros(activo = true)))
    }
    @Test fun bloqueaListaYPrefijo() {
        assertEquals(Accion.BLOQUEAR, accion("3001234567", Filtros(true), listOf(de("3001234567", Decision.BLOQUEADO))))
        assertEquals(Accion.BLOQUEAR, accion("6017770000", Filtros(true, prefijos = setOf("+57601777"))))
        assertEquals(Accion.SONAR, accion("6018880000", Filtros(true, prefijos = setOf("+57601777"))))
    }
    @Test fun laConfianzaManda() = assertEquals(Accion.SONAR, accion("+584121234567", todo.copy(prefijos = setOf("+58")), listOf(de("+584121234567", Decision.CONFIABLE))))
    @Test fun silenciaSegunLoElegido() {
        assertEquals(Accion.SILENCIAR, accion("+584121234567", Filtros(true, exterior = true)))
        assertEquals(Accion.SONAR, accion("3001234567", Filtros(true, exterior = true)))
        assertEquals(Accion.SILENCIAR, accion("3001234567", Filtros(true, desconocidas = true)))
        assertEquals(Accion.SILENCIAR, ReglasLlamada.decidir(ReglasLlamada.OCULTO, todo, emptyList(), t).first)
        assertEquals(Accion.SONAR, ReglasLlamada.decidir(ReglasLlamada.OCULTO, Filtros(true), emptyList(), t).first)
    }
    @Test fun siInsisteSuena() {
        assertEquals(Accion.SONAR, accion("3001234567", todo, listOf(de("3001234567", ultima = t - 60_000))))
        assertEquals(Accion.SILENCIAR, accion("3001234567", todo, listOf(de("3001234567", ultima = t - 3_600_000))))
    }
    @Test fun losCortosNuncaSeCallanSolos() { for (n in listOf("123", "165", "85432")) assertEquals(Accion.SONAR, accion(n, todo)) }
    @Test fun elMensajeGuardadoCallaLaLlamada() {
        val m = Sospechoso("m", false, "300 123 4567", "x", primera = 0, ultima = 0)
        assertEquals(Accion.SILENCIAR, accion("3001234567", Filtros(true), listOf(m)))
        assertEquals(Accion.SONAR, accion("3009999999", Filtros(true), listOf(m.copy(quien = "Mamá"), m)))
    }
    @Test fun prefijosPeligrososNoEntran() {
        for (p in listOf("", "3", "57", "+57", "30", "+573")) assertNull(p, Telefonos.prefijo(p))
        assertEquals("+57601", Telefonos.prefijo("601")); assertEquals("+58", Telefonos.prefijo("+58")); assertEquals("+57300", Telefonos.prefijo("57300"))
    }
    @Test fun cuentaYLimpia() {
        var l = ReglasLlamada.anotar(emptyList(), "+573001234567", Accion.SONAR, "", t)
        l = ReglasLlamada.anotar(l, "+573001234567", Accion.BLOQUEAR, "Lo bloqueaste", t + 1)
        assertEquals(1, l.size); assertEquals(2, l[0].veces); assertEquals(1, l[0].frenadas)
        val viejo = de("3001111111", ultima = t - 100L * 86_400_000)
        val queda = ReglasLlamada.limpiar(listOf(viejo, viejo.copy(id = "b", decision = Decision.BLOQUEADO), viejo.copy(id = "c", conservar = true)), t)
        assertEquals(listOf("b", "c"), queda.map { it.id })
        assertEquals(ReglasLlamada.TOPE, ReglasLlamada.limpiar((1..700).map { de("300${1000000 + it}", ultima = t) }, t).size)
    }
    @Test fun elInformeTraeLoNecesario() {
        val x = ReglasLlamada.informe(listOf(Sospechoso("m", false, "300 123 4567", "deme la clave", listOf("Te pide un código"), t, t)), setOf("+58")) { "F" }
        assertTrue("deme la clave" in x && "300 123 4567" in x && "+58" in x && "puede ser falso" in x)
    }
    @Test fun mensajesSinEnlace() {
        val malos = listOf(
            "Mamá cambié de número, me puedes transferir 200 mil?", "Me mandas el código que te llegó por mensaje?", "Instala AnyDesk para ayudarte",
            "Tiene una cuenta bloqueada, llame al 3001234567 para activar su cuenta",
        )
        val buenos = listOf("Tu código es 1234, no lo compartas con nadie", "Me mandas la clave del wifi?", "Préstame 20 mil", "Nos vemos mañana", "")
        for (m in malos) assertTrue(m, ReglasMensaje.revisar(m).nivel != Nivel.BAJO)
        for (b in buenos) assertEquals(b, Nivel.BAJO, ReglasMensaje.revisar(b).nivel)
        assertFalse(Telefonos.esNumero("Bancolombia"))
    }
}
