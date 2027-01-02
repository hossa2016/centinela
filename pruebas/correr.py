"""Recorrido en un Android virtual con el mismo APK que se publica."""
import os, re, subprocess, sys, time, zipfile
P = "com.hossa.centinela"
fallos = []
def adb(*a, bin=False, t=180):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=t)
    return r.stdout if bin else (r.stdout + r.stderr).decode(errors="replace")
def sh(c, t=180): return adb("shell", c, t=t)
def foto(n): open(f"salida/{n}.png", "wb").write(adb("exec-out", "screencap", "-p", bin=True))
def pantalla():
    for _ in range(5):
        sh("rm -f /data/local/tmp/v.xml; uiautomator dump /data/local/tmp/v.xml"); x = sh("cat /data/local/tmp/v.xml")
        if "<hierarchy" in x: return x
        time.sleep(2)
    return ""
def que_se_ve():
    x = pantalla()
    print("   foco:", sh("dumpsys window | grep mCurrentFocus").strip()[:200], flush=True)
    print("   textos:", re.findall(r'text="([^"]+)"', x)[:12], flush=True)
    print("   proceso:", sh(f"pidof {P}").strip(), flush=True)
def quitar_dialogo():
    """El Android virtual recién encendido a veces muestra «System UI isn't responding». Si es de Centinela, es un fallo."""
    x = pantalla()
    m = re.search(r'text="([^"]*(?:isn\'t responding|keeps stopping)[^"]*)"', x)
    if not m: return
    print("DIÁLOGO", m[1], flush=True)
    if "Centinela" in m[1]: fallos.append(m[1])
    b = re.search(r'text="(?:Wait|Close app)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    if b: a, c, d, e = map(int, b.groups()); sh(f"input tap {(a+d)//2} {(c+e)//2}"); time.sleep(3)
def tocar(patron, bajar=True):
    for i in range(9):
        m = re.search(patron + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', pantalla())
        if m:
            a, b, c, d = map(int, m.groups()[-4:])
            if d - b > 10 and b < 2250: sh(f"input tap {(a+c)//2} {(b+d)//2}"); return True
        if bajar and i > 0: sh("input swipe 500 1700 500 900 300")
        time.sleep(1.5)
    print("FALLO no encontré", patron, flush=True); que_se_ve(); quitar_dialogo(); fallos.append("no encontré " + patron); return False
def arriba():
    for _ in range(6): sh("input swipe 500 700 500 2100 150")
    time.sleep(1)
def espera(que, f, seg):
    t = time.time()
    while time.time() - t < seg:
        if f(): print("BIEN", que, f"{time.time()-t:.0f}s", flush=True); return
        time.sleep(1)
    print("FALLO", que, flush=True); que_se_ve(); quitar_dialogo(); fallos.append(que)
def avisos(): return sh("dumpsys notification --noredact")
def servicio(): return "ServiceRecord" in sh(f"dumpsys activity services {P}/.Vigilante")
def abre(): sh(f"am start -n {P}/.MainActivity"); time.sleep(4)

if os.path.exists("anterior.apk"):
    print("anterior:", adb("install", "-r", "anterior.apk")); abre(); sh(f"am force-stop {P}")
    x = adb("install", "-r", "centinela.apk"); print("BIEN" if "Success" in x else "FALLO", "se instala encima de la publicada", x)
    if "Success" not in x: fallos.append("no se instala encima de la publicada")
else: print(adb("install", "-r", "centinela.apk"))
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE deny")
sh("mkdir -p /sdcard/Download /sdcard/Documents")
abre(); time.sleep(4); quitar_dialogo(); foto("01-primeros-pasos")
tocar('text="Analizar solo apps por ahora"')
espera("análisis solo de apps avisa que faltan archivos", lambda: "Solo revisé tus apps" in pantalla(), 120); foto("02-incompleto")
sh(f"am force-stop {P}"); abre()
espera("tras cerrar la app sigue diciendo incompleto", lambda: "Faltan los archivos" in pantalla(), 15); foto("025-incompleto-reabierta")
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE allow"); sh(f"pm grant {P} android.permission.POST_NOTIFICATIONS")
sh(f"am force-stop {P}"); abre()
tocar(r'checkable="true"'); espera("servicio activo", lambda: servicio() and "Vigilancia activa" in avisos(), 40)
arriba(); foto("03-vigilancia"); time.sleep(12)
tocar('text="Probar ahora"'); espera("probar ahora", lambda: "Funciona: detect" in pantalla(), 60); foto("04-probar")

# «¿Me vigilan?»: con la depuración encendida y sin PIN tiene que decirlo.
arriba(); tocar('text="¿Me vigilan\\?"')
espera("revisión de vigilancia", lambda: "depuración USB está encendida" in pantalla() or "cosas por revisar" in pantalla(), 30); foto("041-me-vigilan")
sh("input swipe 500 1900 500 500 400"); time.sleep(1); foto("042-me-vigilan-abajo")
tocar('content-desc="Volver"', bajar=False)
# Certificado añadido a mano, como haría quien quiere leer tu conexión.
subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -keyout /dev/null -out ca.pem -days 30 -subj '/CN=Espia de prueba' 2>/dev/null", shell=True)
h = subprocess.run("openssl x509 -in ca.pem -noout -subject_hash_old", shell=True, capture_output=True, text=True).stdout.strip()
adb("root"); time.sleep(5); adb("wait-for-device"); adb("push", "ca.pem", f"/data/local/tmp/{h}.0")
D = "/data/misc/user/0/cacerts-added"
print(sh(f"mkdir -p {D} && cp /data/local/tmp/{h}.0 {D}/ && chown -R system:system {D} && chmod 755 {D} && chmod 644 {D}/{h}.0 && restorecon -R {D}; am broadcast -a android.security.action.TRUST_STORE_CHANGED"))
espera("aviso de certificado nuevo", lambda: "Certificado nuevo" in avisos(), 40)
# Bloqueo con PIN.
sh("locksettings set-pin 1234"); abre(); arriba(); tocar('text="Ajustes y respaldo"'); time.sleep(2); foto("043-candado")
tocar(r'checkable="true"', bajar=False); time.sleep(4); foto("044-pide-pin"); sh("input text 1234"); sh("input keyevent 66")
espera("bloqueo activado", lambda: "Activo. Pide tu huella" in pantalla(), 20); foto("045-candado-activo")
sh(f"am force-stop {P}"); abre(); time.sleep(3)
if "Ajustes y respaldo" in pantalla(): fallos.append("se abrió sin pedir el PIN")
for _ in range(3):  # El primer «atrás» solo cierra el teclado del PIN.
    if "BiometricPrompt" not in sh("dumpsys window | grep mCurrentFocus"): break
    sh("input keyevent 4"); time.sleep(2)
espera("queda cerrada si se cancela", lambda: "Centinela está bloqueada" in pantalla(), 15); foto("046-bloqueada")
tocar('text="Desbloquear"', bajar=False); time.sleep(4); sh("input text 1234"); sh("input keyevent 66")
espera("abre con el PIN", lambda: "Ajustes y respaldo" in pantalla() or "Vigilancia automática" in pantalla(), 20)
arriba(); tocar('text="Ajustes y respaldo"'); time.sleep(2); tocar(r'checkable="true"', bajar=False); time.sleep(4); sh("input text 1234"); sh("input keyevent 66")
espera("bloqueo quitado", lambda: "Apagado. Actívalo" in pantalla(), 20); tocar('content-desc="Volver"', bajar=False)
sh("locksettings clear --old 1234")
espera("servicio sigue activo", servicio, 30)

# Llamadas: se elige el filtro con el diálogo de Android, como lo haría una persona.
def suena(): return bool(re.search(r"mCallState=1", sh("dumpsys telephony.registry")))
def llama(n): print("llama", n, adb("emu", "gsm", "call", n).strip(), flush=True)
def cuelga(n): adb("emu", "gsm", "cancel", n); time.sleep(4)
abre(); arriba(); tocar(r'text="Llamadas y mensajes[^"]*"'); time.sleep(2); foto("050-llamadas-apagado")
tocar(r'checkable="true"', bajar=False); time.sleep(4); foto("051-elegir-filtro")
tocar(r'text="Centinela"', bajar=False); time.sleep(1); tocar(r'(?i)text="Set as default"', bajar=False)
espera("filtro activo", lambda: "Activo. Te digo" in pantalla(), 20); foto("052-filtro-activo")
llama("3001234567"); espera("avisa del desconocido", lambda: "No está en tus contactos: 300 123 4567" in avisos(), 20)
espera("el desconocido suena", suena, 10); time.sleep(1); foto("053-llamada"); cuelga("3001234567")
# Un contacto no pasa por Centinela.
sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:")
rid = re.findall(r"_id=(\d+)", sh("content query --uri content://com.android.contacts/raw_contacts --projection _id"))[-1]
sh(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{rid} --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Ana")
sh(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{rid} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:3017654321")
llama("3017654321"); espera("el contacto suena", suena, 15); time.sleep(5)
if "301 765 4321" in avisos(): fallos.append("Centinela vio la llamada de un contacto")
cuelga("3017654321")
abre(); arriba(); tocar('text="Bloquear"'); time.sleep(2); foto("054-bloqueado")
llama("3001234567"); espera("aviso de bloqueo", lambda: "Bloqueé a 300 123 4567" in avisos(), 20)
if suena(): fallos.append("la llamada bloqueada siguió sonando")
cuelga("3001234567")
arriba(); tocar(r'text="Del exterior"'); time.sleep(2)
llama("+584121234567"); espera("aviso de llamada silenciada", lambda: "Silencié a +584121234567" in avisos(), 20)
print("silencio:", [l.strip()[:160] for l in sh("dumpsys telecom").splitlines() if re.search("silen|SKIP_RINGING", l, re.I)][-6:])
foto("055-silenciada"); cuelga("+584121234567")
abre(); arriba(); espera("queda en la lista", lambda: "Silenciadas (1)" in pantalla() or tocar('text="Silenciadas .1."'), 40); foto("056-lista")
tocar('content-desc="Volver"', bajar=False)
# Un mensaje sin enlace, guardado como sospechoso.
sh(f"am start -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Mama cambie de numero me puedes transferir 200 mil'")
espera("estafa sin enlace", lambda: "Parece una estafa" in pantalla(), 20); foto("057-mensaje")
tocar('text="Guardar en Sospechosos"'); time.sleep(2); tocar('content-desc="Volver"', bajar=False); time.sleep(1)
arriba(); tocar(r'text="Llamadas y mensajes[^"]*"'); time.sleep(2); tocar(r'text="Mensajes guardados[^"]*"'); foto("058-guardado")
sh(f"am force-stop {P}"); abre(); arriba(); tocar(r'text="Llamadas y mensajes .2."'); time.sleep(1); tocar('content-desc="Volver"', bajar=False)
abre(); espera("servicio sigue tras las llamadas", servicio, 30)

# «Ya caí, ¿qué hago?»
abre(); arriba(); tocar('text="Ya caí, ¿qué hago\\?"'); time.sleep(2); foto("060-ayuda")
tocar('text="Me están extorsionando"'); espera("pasos de extorsión", lambda: "Marcar 165" in pantalla(), 10); foto("061-extorsion")
sh("input keyevent 4"); time.sleep(1); espera("atrás vuelve a los casos", lambda: "Di un código de WhatsApp" in pantalla(), 10)
tocar('content-desc="Volver"', bajar=False)
# Aviso de versión nueva, con una inventada.
sh(f"am force-stop {P}"); D2 = f"/data/data/{P}/shared_prefs/version.xml"
sh(f"""echo '<map><string name="publicada">codigo=999
version=9.9.9
cambios=Prueba</string><long name="intento" value="'$(date +%s)'000" /></map>' > {D2}; chown $(stat -c %u:%g /data/data/{P}) {D2}; restorecon {D2}""")
abre(); arriba(); espera("avisa de versión nueva", lambda: "versión nueva: 9.9.9" in pantalla(), 15); foto("062-version-nueva")
sh(f"am force-stop {P}; rm {D2}"); abre()
# Un PDF preparado para atascar la revisión: lo que llega después se tiene que seguir revisando.
open("trampa.pdf", "w").write("%PDF-1.4\n" + "stream endstream " * 480000)
adb("push", "trampa.pdf", "/sdcard/Download/trampa.pdf")

# Un APK disfrazado de foto y con marca falsa de cifrado, que ZipFile se niega a abrir.
b = bytearray(open("falsa.apk", "rb").read()); i = 0
while (i := b.find(b"PK\x01\x02", i)) >= 0: b[i + 8] |= 1; i += 4
open("recibo.jpg", "wb").write(b)
adb("push", "recibo.jpg", "/sdcard/Documents/recibo.jpg")
espera("APK disfrazado y alterado", lambda: "Riesgo alto: recibo.jpg" in avisos(), 60)

with zipfile.ZipFile("juego.xapk", "w") as z: z.writestr("manifest.json", "{}"); z.write("falsa.apk", "com.juego.apk")
adb("push", "juego.xapk", "/sdcard/Download/juego.xapk")
espera("instalador dentro de un xapk", lambda: "Riesgo alto: juego.xapk" in avisos(), 60)

# Avalancha: 600 archivos y, en medio, una app espía recién instalada.
subprocess.Popen(["adb", "shell", "for i in $(seq 1 600); do echo $i > /sdcard/Download/n$i.txt; done"])
time.sleep(1); print(adb("install", "-r", "falsa.apk"))
espera("app espía en plena avalancha", lambda: "Riesgo alto: Centinela" in avisos(), 25)
# Los avisos no salen en la pantalla bloqueada.
v = sh("dumpsys notification --noredact"); mias = [b for b in v.split("NotificationRecord(")[1:] if f"pkg={P} " in b[:200]]
print("avisos:", len(mias), "secretos:", sum("vis=SECRET" in b for b in mias))
for b in mias:
    if "vis=SECRET" not in b: print("VISIBLE:", " ¦ ".join(l.strip() for l in b.splitlines()[:60] if re.search("flags=|vis=|title|text|channel=|group|key=", l, re.I))[:1500])
# Android junta los avisos en un resumen propio, sin título ni texto: solo dice que hay avisos de Centinela.
def del_sistema(b): return "AUTOGROUP_SUMMARY" in b and not re.search(r"android\.(title|text|bigText)=(?!null)", b)
if len(mias) < 2 or not any("channel=alertas" in b for b in mias) or any("vis=SECRET" not in b and not del_sistema(b) for b in mias): fallos.append("hay avisos visibles con el teléfono bloqueado")
sh("cmd statusbar expand-notifications"); time.sleep(3); foto("05-avisos"); sh("cmd statusbar collapse"); time.sleep(1)

abre(); arriba(); espera("el inicio muestra las alertas nuevas", lambda: "alertas nuevas" in pantalla(), 15); foto("055-alertas-nuevas")
tocar(r'text="Analizar (de nuevo|con archivos)"'); time.sleep(1); foto("06-analizando")
espera("análisis completo", lambda: "Para revisar (" in pantalla(), 180); arriba(); foto("07-resultado")
sh("input swipe 500 1900 500 700 400"); time.sleep(2); foto("08-resultado-abajo")
# El análisis puede acabar antes de alcanzar a tocar «Cancelar»: se repite, y si nunca se logra es un fallo.
cancelado = False
for _ in range(6):
    arriba(); tocar('text="Analizar de nuevo"')
    m = re.search(r'text="Cancelar"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', pantalla())
    if m:
        a, b, c, d = map(int, m.groups()); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(2)
        if (x := pantalla()) and "Cancelar" not in x: cancelado = True; break
if not cancelado: fallos.append("no se pudo cancelar el análisis")
espera("cancelar conserva lo anterior", lambda: "Analizar de nuevo" in pantalla(), 30)

# Otra app no puede abrir fichas dentro de Centinela.
sh(f"am start -n {P}/.MainActivity -d 'centinela:com.fone#paquete'"); time.sleep(4)
if "Detalle de la app" in pantalla(): fallos.append("una app ajena abrió una ficha")
arriba(); tocar(r'text="Historial[^"]*"'); time.sleep(2); foto("11-historial")
if "recibo.jpg" not in pantalla(): fallos.append("el historial no tiene la alerta")
tocar('text="Riesgo alto: Centinela"'); time.sleep(4); foto("09-detalle-espia")
if "Antes de quitarla" not in pantalla(): fallos.append("el detalle de la app espía no abrió")
tocar('content-desc="Volver"', bajar=False); time.sleep(1); tocar('content-desc="Volver"', bajar=False); time.sleep(2)
if P not in sh("dumpsys activity activities | grep -i topResumed"): fallos.append("la app se cerró al volver")
sh(f"am start -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Ingresa a nequi.com.co.validacion.pro/ingreso'")
espera("enlace sin https detectado", lambda: "No lo abras" in pantalla(), 30); foto("10-enlace"); tocar('content-desc="Volver"', bajar=False)
arriba(); tocar('text="Ajustes y respaldo"'); time.sleep(2); foto("12-ajustes")
tocar('text="Copiar diagnóstico"'); time.sleep(1); foto("125-diagnostico")
tocar('text="Actualizar ahora"'); espera("lista descargada", lambda: "Actualizada:" in pantalla(), 40); foto("13-ajustes-abajo")
tocar('content-desc="Volver"', bajar=False)
sh("cmd uimode night yes"); time.sleep(3); arriba(); foto("14-oscuro")
sh("settings put system font_scale 2.0"); time.sleep(4); arriba(); foto("15-letra-grande"); sh("settings put system font_scale 1.0"); sh("cmd uimode night no")

sh("logcat -d > /data/local/tmp/antes.txt")
fatal = [l for l in adb("logcat", "-d").splitlines() if "FATAL EXCEPTION" in l or f"ANR in {P}" in l]
fallos += fatal
sh(f"am crash {P}"); time.sleep(3); espera("revive tras un cierre", servicio, 90); adb("logcat", "-c")
print(adb("install", "-r", "centinela.apk")); espera("revive al actualizar", servicio, 60)
adb("reboot"); time.sleep(15); adb("wait-for-device", t=300)
espera("arranque", lambda: sh("getprop sys.boot_completed").strip() == "1", 300)
espera("revive al reiniciar", servicio, 180)
log = adb("logcat", "-d"); open("salida/logcat.txt", "w").write(log)
fallos += [l for l in log.splitlines() if "FATAL EXCEPTION" in l or f"ANR in {P}" in l]
print("\n".join([l for l in log.splitlines() if " Centinela" in l][:20]))
print("FALLOS:", fallos); sys.exit(bool(fallos))
