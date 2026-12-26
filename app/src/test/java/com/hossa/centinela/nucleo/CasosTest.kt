package com.hossa.centinela.nucleo

import org.junit.Assert.assertTrue
import org.junit.Test

/** Banco de casos fijo: si una mejora empeora las falsas alarmas o deja pasar más engaños, la prueba falla. */
class CasosTest {
    private val buenos = """
Bancolombia: conoce tus movimientos en https://www.bancolombia.com/personas
https://sucursalpersonas.transaccionesbancolombia.com/mua/USER
https://virtual.bancodebogota.co/
https://www.nequi.com.co/personas
https://recarga.nequi.com.co/
https://www.daviplata.com/wps/portal/daviplata
https://www.davivienda.com/personas
https://www.davibank.com/personas
https://www.bbva.com.co/personas.html
https://www.avvillas.com.co/
https://www.bancopopular.com.co/
https://www.bancocajasocial.com/
https://www.bancoagrario.gov.co/
https://www.itau.co/
https://nu.com.co/
https://www.lulobank.com/
https://www.scotiabank.com.mx/
https://www.bbva.pe/
https://www.dian.gov.co/
https://muisca.dian.gov.co/WebRutMuisca/
https://www.fcm.org.co/simit/#/estado-cuenta
https://www.runt.gov.co/
https://www.sisben.gov.co/Paginas/consulta-tu-grupo.aspx
Consulta tu trámite en https://www.gov.co/
SISBEN: consulta tu grupo en https://gov.co/tramites
https://www.colpensiones.gov.co/
https://prosperidadsocial.gov.co/
https://www.registraduria.gov.co/
https://www.pse.com.co/persona
https://registro.pse.com.co/PSEUserRegister/
https://checkout.wompi.co/l/abc123
https://secure.payco.co/checkoutopen/123
https://checkout.payulatam.com/ppp-web-gateway-payu/
https://www.efecty.com.co/
https://articulo.mercadolibre.com.co/MCO-123
https://www.mercadopago.com.co/checkout/v1/redirect?pref_id=1
https://www.mercadolibre.cl/ofertas
https://www.falabella.com.co/falabella-co
https://www.exito.com/tecnologia
Colsubsidio te invita a renovar tu afiliación: https://www.colsubsidio.com/afiliados
Rappi: tienes un bono de ${"$"}10.000 en tu próxima compra https://www.rappi.com.co/promos
https://www.puntoscolombia.com/
https://www.servientrega.com/wps/portal/rastreo-envio
https://interrapidisimo.com/sigue-tu-envio/
https://www.coordinadora.com/rastreo/
https://envia.co/
https://www.4-72.com.co/
https://www.claro.com.co/personas/
https://mitienda.movistar.com.co/
https://www.tigo.com.co/pagos
https://wa.me/573001234567?text=Hola
https://chat.whatsapp.com/ABCdef123
https://www.instagram.com/reel/C1abc/?igsh=xyz
https://fb.watch/abc123/
https://paypal.me/hernan
https://instagram.fbog2-5.fna.fbcdn.net/v/t51/1.jpg
https://connect.facebook.net/es_LA/sdk.js
https://finance.yahoo.com/quote/CIB
https://youtu.be/dQw4w9
Hola Diana, mira este video https://www.youtube.com/watch?v=abc
Así puede consultar si tiene comparendos en el Simit https://www.eltiempo.com/colombia/simit-como-consultar-123
Alertan por estafa que suplanta a Nequi y Bancolombia: https://www.infobae.com/colombia/estafa-nequi/
La DIAN abrió el calendario tributario https://www.portafolio.co/economia/dian-renta-2026
Gabo, premio Nobel de Literatura https://es.wikipedia.org/wiki/Gabriel_Garc%C3%ADa_M%C3%A1rquez
Se necesita urgente donante O+ en la Clínica del Country https://maps.app.goo.gl/abc123
Reunión a las 3 https://meet.google.com/abc-defg-hij
https://play.google.com/store/apps/details?id=com.nequi.MobileApp
https://drive.google.com/file/d/1abc/view
https://www.netflix.com/co/title/80100172
https://www.booking.com/hotel/co/x.es.html
Tu extracto de octubre ya está disponible https://www.avvillas.com.co/wps/portal/avvillas
Davivienda: consulta tu saldo en https://www.davivienda.com/wps/portal/personas/nuevo
Tu pedido de Rappi va en camino https://www.rappi.com.co/orders/123
Pague su factura de energía en https://www.enel.com.co/es/personas.html
https://www.epm.com.co/clientesyusuarios/
https://www.vanti.com.co/pagos
https://www.eps.sura.com/afiliados
Cita confirmada para el lunes https://www.compensar.com/salud
https://www.colsanitas.com/usuarios/web/nuevo-portal-clientes
https://www.avianca.com/es/tu-reserva/check-in/
https://www.latamairlines.com/co/es
https://www.homecenter.com.co/homecenter-co/
https://www.alkosto.com/celulares/c/BI_101
https://www.exito.com/ofertas-aniversario
https://www.claro.com.co/personas/servicios/paga-tu-factura/
https://www.tigo.com.co/recargas
https://transacciones.nequi.com/bdigital/login.jsp
https://www.icetex.gov.co/es/
https://www.supersalud.gov.co/
https://www.minsalud.gov.co/sites
https://tramites1.suit.gov.co/registro-web/
https://bogota.gov.co/servicios/guia-de-tramites-y-servicios
https://www.unal.edu.co/
https://www.elespectador.com/economia/que-hacer-si-nequi-bloqueo-su-cuenta/
Ojo con los mensajes falsos de la DIAN https://www.elcolombiano.com/negocios/dian-estafas
Consulte su comparendo en https://www.movilidadbogota.gov.co/web/simit
https://www.xataka.com.co/aplicaciones/whatsapp-novedades
https://open.spotify.com/track/abc
https://www.tiktok.com/@user/video/123
https://t.me/canaldeofertas
https://zoom.us/j/123456789
https://www.dropbox.com/s/abc/tarea.pdf
https://github.com/AssoEchap/stalkerware-indicators
https://www.amazon.com/dp/B0ABC
https://es.aliexpress.com/item/123.html
https://www.airbnb.com.co/rooms/123
Claro que sí, mira la receta https://www.recetasnestle.com.co/ajiaco
Hola, ¿pagas tú el almuerzo? El menú está en https://www.crepesywaffles.com/
Mañana vence el plazo del parcial https://aulas.uniandes.edu.co/course
Feliz cumpleaños, te regalo esta canción https://music.apple.com/co/album/1
https://www.registraduria.gov.co/-Cedula-digital-.html
https://www.booking.com/hotel/co/exito-real.es.html
https://www.computrabajo.com.co/ofertas-de-trabajo/
https://www.linkedin.com/jobs/view/123
https://maps.google.com/?q=4.6,-74.1
Te compartí un álbum https://photos.app.goo.gl/abc
https://www.meridianodecordoba.com.co/
https://www.limitless.com/
https://www.equipo-medico.com/
El profe dejó la guía aquí https://classroom.google.com/c/abc
""".trim().lines()

    private val malos = """
Nequi: su cuenta fue bloqueada, verifique su cuenta en https://nequi-seguridad.com/ingreso
https://nequi.com.co.validar-cuenta.top/
Nequi: valida tu ingreso en nequi.com.co.validacion.pro/ingreso
Nequi: valida tu ingreso en nequi.com-validar.pro/ingreso
Actualiza en www.nequi-colombia.pages.dev/login
Actualiza en nequi-colombia.pages.dev/login
https://nequ1.com/ingreso
https://negui.com/ingreso
https://neqvi.com.co/
https://nequì-bonos.com/
https://bancolombia-personas.online/
https://sucursalvirtual-bancolombia.info/mua
https://bancoIombia.com/personas
https://bancolombla.com/
https://bancocolombia-virtual.com/
https://sucursal-personas-ingreso.com/ Bancolombia: registramos un ingreso desde otro celular. Si no fuiste tú ingresa
Bancolombia: tu clave dinámica vence hoy. Actívala en https://svpersonas-app.net/
https://daviplata-subsidios.site/
https://davivienda.seguridad-app.co/
https://dav1v1enda.com/
https://davibank-clientes.com/
https://bancodebogota-virtual.com/
https://banco-de-bogota.co-virtual.com/
https://bancobogota-seguro.com/
https://avvillas-clientes.com/
https://bancopopular-linea.com/
https://bancocajasocial-web.net/
https://nubank-colombia.com/
https://bbva-colombia-seguro.com/
https://bbvacolombia.net/
https://simit-descuentos.com/pago
https://s1mit.com.co/
SIMIT: tiene una fotomulta pendiente, pague con 50% de descuento https://pagosvirtuales-co.com/
Usted tiene una infracción de tránsito, consulte y pague con descuento https://consultatransito.live/
https://dian-gov.co/devoluciones
DIAN: usted tiene un saldo a favor por devolver https://devoluciones-renta.com
Fiscalía: citación por proceso penal, descargue el documento https://notificacionesjudiciales-co.com/oficio.pdf
https://servientrega-envios.shop/
Servientrega: su paquete no pudo ser entregado por dirección incorrecta https://reprogramar-envio.icu/
Su envío está detenido en aduana, pague ${"$"}4.900 para liberarlo https://envios472.com/
https://4-72-colombia.com/pago
https://interrapidisimo-guia.com/
https://coordinadora-rastreo.com/
https://claro-colombia-recargas.com/
Claro: tu factura vence hoy, paga con 60% de descuento https://pagos-clarocolombia.com/
https://tigo-premios.com/
https://exito-aniversario.shop/regalo
Falabella regala tarjetas de ${"$"}500.000 por aniversario https://falabella.regalos-co.com/
https://whatsapp-gold.com/descargar
Vota por mi sobrina en el concurso https://votacion-concurso.site/whatsapp
https://mercadolibre-pagos.com/
https://mercadopago-seguro.com/
https://paypalseguro.com/
https://pse-pagos.com/confirmar
https://netfliix-cuenta.com/
Netflix: tu suscripción fue suspendida, actualiza tu pago https://cuenta-streaming.com/
https://faceb00k-login.com/
https://sites.google.com/view/nequi-premios
Trabajo desde casa, gana ${"$"}300.000 diarios dando like https://wa.me/573009998877
Crédito aprobado de ${"$"}2.000.000 sin codeudor https://prestamos-rapidos.co/app.apk
Descarga la app https://cdn.archivos-app.com/nequi.apk?token=1&v=2
Descarga la app https://cdn.archivos-app.com/get?f=nequi.apk&v=2
https://xn--80a1acn3a.com/ 
https://раураӏ.com/
https://nequı.com/
http://185.220.101.5/bancolombia
https://banco1ombia.com@bit.ly/abc
Ganaste un iPhone 17 https://bit.ly/3xYz
Mira tu foto aquí https://shorturl.asia/abc
Hola mamá, se me dañó el celular, este es mi número nuevo https://wa.me/573001112233
Subsidio Renta Ciudadana: inscríbete hoy https://renta-ciudadana-2026.com
Davivienda: su token virtual vence hoy, renuévelo en https://davivienda-token.app/
NEQUI: detectamos un inicio de sesión. Cancele aquí: nequi-soporte.help/cancelar
Su cuenta Nequi será inhabilitada, active en https://ayuda-clientes.io/nequi
https://bancolombia.app-personas.com/login
https://mi-bancolombia.net/
https://www.bancolombia-sucursalvirtual.com.co/
https://portalbancolombia.website/
https://bbva-net-seguro.com/
https://daviplata-app.co/
https://grupoaval-avvillas.com/
Señor usuario, tiene un comparendo por ${"$"}468.500. Pague con descuento: https://pagossimit.co/
Multa de tránsito registrada a su placa https://infracciones-colombia.com/consulta
https://simit.com.co-pago.info/
https://dian-devoluciones.org/
SISBEN: usted fue seleccionado para el subsidio https://inscripciones-colombia.net/
Colpensiones: su mesada está retenida, actualice sus datos https://pensiones-col.com/
https://interrapidisimo-envios.co/guia
Tu paquete está retenido por dirección incorrecta: https://seguimiento-guia.com/a
https://serviientrega.com/rastreo
https://netflix-pagos.com/
https://facebook-seguridad-colombia.com/
https://lnstagram.com/verify
https://whatsapp-premium.net/
https://mercadolibre-ofertas.com/tv
https://paypa1.com/
https://nequi.vercel.app/
https://bancolombia-2026.web.app/
https://sites.google.com/view/bancolombia-ingreso
https://www.bancolombia.com@185.22.1.9/login
http://45.12.33.10/nequi/index.php
https://bit.ly/bono-exito
Ganaste el premio mayor de Baloto, reclama ya https://premiosbaloto.xyz/
Mami, cambié de número, escríbeme acá https://wa.me/573001234567
Gana 250.000 pesos diarios desde tu celular https://t.me/trabajofacil
Descarga nuestra app para tu crédito https://credirapido.com/credi.apk
Actualiza tu WhatsApp aquí https://descargas-seguras.com/wa
https://falabella-black.shop/
https://bancopopularr.com/
https://nequi-plus.xyz/retiro
https://binance-airdrop.live/
https://bаncolombia.com/
https://xn--nqui-pagos-b7a.com/
https://movistar-recarga-gratis.com/
https://runt-consulta.com/
Bancolombia le informa: compra por ${"$"}1.900.000. Si no la reconoce ingrese a https://seguridadenlinea-col.com/
https://loginmovil-seguro.com/ Banco de Bogotá: valide su identidad
https://scotiabank-cliente.com/
https://www.nequi.com.co.cliente-seguro.ru/
https://tinyurl.com/multa-placa
https://mercadopag0.com/pago
""".trim().lines()

    private fun nivel(t: String) = ReglasEnlace.revisar(t).firstOrNull()?.informe?.nivel

    @Test fun enlacesLegitimosNoAlertan() {
        val alarmas = buenos.filter { nivel(it) != Nivel.BAJO }
        println("Legítimos: ${buenos.size}, falsas alarmas: ${alarmas.size}"); alarmas.forEach { println("  FP ${nivel(it)} $it") }
        assertTrue(alarmas.toString(), alarmas.size <= 1)
    }

    @Test fun losEnganosSeDetectan() {
        val perdidos = malos.filter { nivel(it) == null || nivel(it) == Nivel.BAJO }
        println("Engaños: ${malos.size}, no detectados: ${perdidos.size}, riesgo alto: ${malos.count { nivel(it) == Nivel.PELIGRO }}")
        perdidos.forEach { println("  FN $it") }
        assertTrue(perdidos.toString(), perdidos.size <= 4)
    }
}
