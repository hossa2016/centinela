"""Recorrido en un Android virtual con el mismo APK que se publica."""
import re, subprocess, sys, time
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
def tocar(patron, bajar=True):
    for i in range(9):
        m = re.search(patron + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', pantalla())
        if m:
            a, b, c, d = map(int, m.groups()[-4:])
            if d - b > 10 and b < 2250: sh(f"input tap {(a+c)//2} {(b+d)//2}"); return True
        if bajar and i > 0: sh("input swipe 500 1700 500 900 300")
        time.sleep(1.5)
    print("FALLO no encontré", patron, flush=True); fallos.append("no encontré " + patron); return False
def arriba():
    for _ in range(6): sh("input swipe 500 700 500 2100 150")
    time.sleep(1)
def espera(que, f, seg):
    t = time.time()
    while time.time() - t < seg:
        if f(): print("BIEN", que, f"{time.time()-t:.0f}s", flush=True); return
        time.sleep(1)
    print("FALLO", que, flush=True); fallos.append(que)
def avisos(): return sh("dumpsys notification --noredact")
def servicio(): return "ServiceRecord" in sh(f"dumpsys activity services {P}/.Vigilante")
def abre(): sh(f"am start -n {P}/.MainActivity"); time.sleep(4)

print(adb("install", "-r", "centinela.apk"))
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE deny")
sh("mkdir -p /sdcard/Download /sdcard/Documents")
abre(); time.sleep(4); foto("01-primeros-pasos")
tocar('text="Analizar solo apps por ahora"')
espera("análisis solo de apps avisa que faltan archivos", lambda: "Solo revisé tus apps" in pantalla(), 120); foto("02-incompleto")
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE allow"); sh(f"pm grant {P} android.permission.POST_NOTIFICATIONS")
sh(f"am force-stop {P}"); abre()
tocar(r'checkable="true"'); espera("servicio activo", lambda: servicio() and "Vigilancia activa" in avisos(), 40)
arriba(); foto("03-vigilancia"); time.sleep(12)
tocar('text="Probar ahora"'); espera("probar ahora", lambda: "Funciona: detect" in pantalla(), 60); foto("04-probar")

# Un APK disfrazado de foto y con marca falsa de cifrado, que ZipFile se niega a abrir.
b = bytearray(open("falsa.apk", "rb").read()); i = 0
while (i := b.find(b"PK\x01\x02", i)) >= 0: b[i + 8] |= 1; i += 4
open("recibo.jpg", "wb").write(b)
adb("push", "recibo.jpg", "/sdcard/Documents/recibo.jpg")
espera("APK disfrazado y alterado", lambda: "Riesgo alto: recibo.jpg" in avisos(), 60)

# Avalancha: 600 archivos y, en medio, una app espía recién instalada.
subprocess.Popen(["adb", "shell", "for i in $(seq 1 600); do echo $i > /sdcard/Download/n$i.txt; done"])
time.sleep(1); print(adb("install", "-r", "falsa.apk"))
espera("app espía en plena avalancha", lambda: "Riesgo alto: Centinela" in avisos(), 25)
sh("cmd statusbar expand-notifications"); time.sleep(3); foto("05-avisos"); sh("cmd statusbar collapse"); time.sleep(1)

abre(); arriba(); tocar('text="Analizar de nuevo"'); time.sleep(1); foto("06-analizando")
espera("análisis completo", lambda: "Para revisar (" in pantalla(), 180); arriba(); foto("07-resultado")
sh("input swipe 500 1900 500 700 400"); time.sleep(2); foto("08-resultado-abajo")
arriba(); tocar('text="Analizar de nuevo"'); tocar('text="Cancelar"', bajar=False)
espera("cancelar conserva lo anterior", lambda: "Analizar de nuevo" in pantalla(), 30)

sh(f"am start -n {P}/.MainActivity -d 'centinela:com.fone#paquete'"); time.sleep(4); foto("09-detalle-espia")
if "Antes de quitarla" not in pantalla(): fallos.append("el detalle de la app espía no abrió")
# Abrir algo limpio desde un aviso viejo y volver no debe cerrar la app.
sh(f"am start -n {P}/.MainActivity -d 'centinela:/sdcard/Download/n1.txt#ruta'"); time.sleep(4)
tocar('content-desc="Volver"', bajar=False); time.sleep(2)
if P not in sh("dumpsys activity activities | grep -i topResumed"): fallos.append("la app se cerró al volver")
sh(f"am start -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Ingresa\\ a\\ nequi.com.co.validacion.pro/ingreso'")
espera("enlace sin https detectado", lambda: "No lo abras" in pantalla(), 30); foto("10-enlace"); tocar('content-desc="Volver"', bajar=False)
arriba(); tocar(r'text="Historial[^"]*"'); espera("historial", lambda: "recibo.jpg" in pantalla(), 20); foto("11-historial"); tocar('content-desc="Volver"', bajar=False)
arriba(); tocar('text="Ajustes y respaldo"'); time.sleep(2); foto("12-ajustes")
tocar('text="Actualizar ahora"'); espera("lista descargada", lambda: "Actualizada:" in pantalla(), 40); foto("13-ajustes-abajo")
tocar('content-desc="Volver"', bajar=False)
sh("cmd uimode night yes"); time.sleep(3); arriba(); foto("14-oscuro")
sh("settings put system font_scale 2.0"); time.sleep(4); arriba(); foto("15-letra-grande"); sh("settings put system font_scale 1.0"); sh("cmd uimode night no")

sh("logcat -d > /data/local/tmp/antes.txt")
fatal = [l for l in adb("logcat", "-d").splitlines() if "FATAL EXCEPTION" in l or f"ANR in {P}" in l]
fallos += fatal
print(adb("install", "-r", "centinela.apk")); espera("revive al actualizar", servicio, 60)
adb("reboot"); time.sleep(15); adb("wait-for-device", t=300)
espera("arranque", lambda: sh("getprop sys.boot_completed").strip() == "1", 300)
espera("revive al reiniciar", servicio, 180)
log = adb("logcat", "-d"); open("salida/logcat.txt", "w").write(log)
fallos += [l for l in log.splitlines() if "FATAL EXCEPTION" in l or f"ANR in {P}" in l]
print("\n".join([l for l in log.splitlines() if " Centinela" in l][:20]))
print("FALLOS:", fallos); sys.exit(bool(fallos))
