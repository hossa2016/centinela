"""Recorrido en un Android virtual: abre, vigila, analiza y comprueba los avisos."""
import re, subprocess, sys, time
P = "com.hossa.centinela"
fallos = []
def adb(*a, bin=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120)
    return r.stdout if bin else (r.stdout + r.stderr).decode(errors="replace")
def sh(c): return adb("shell", c)
def foto(n): open(f"salida/{n}.png", "wb").write(adb("exec-out", "screencap", "-p", bin=True))
def pantalla():
    for _ in range(5):
        sh("uiautomator dump /data/local/tmp/v.xml"); x = sh("cat /data/local/tmp/v.xml")
        if "<hierarchy" in x: return x
        time.sleep(2)
    return ""
def tocar(patron):
    for _ in range(6):
        m = re.search(patron + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', pantalla())
        if m:
            a, b, c, d = map(int, m.groups()[-4:]); sh(f"input tap {(a+c)//2} {(b+d)//2}"); return True
        time.sleep(2)
    return False
def espera(que, f, seg):
    t = time.time()
    while time.time() - t < seg:
        if f(): print("BIEN", que, f"{time.time()-t:.0f}s", flush=True); return
        time.sleep(3)
    print("FALLO", que, flush=True); fallos.append(que)
def avisos(): return sh("dumpsys notification --noredact")

print(adb("install", "-r", "centinela.apk"))
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE allow"); sh(f"pm grant {P} android.permission.POST_NOTIFICATIONS")
sh("mkdir -p /sdcard/Download /sdcard/Documents")
sh(f"am start -n {P}/.MainActivity"); time.sleep(8); foto("1-inicio")
if not tocar(r'checkable="true"'): fallos.append("no encontré el interruptor")
espera("servicio activo", lambda: "Vigilante" in sh(f"dumpsys activity services {P}") and "Vigilancia activa" in avisos(), 40)
foto("2-vigilancia"); time.sleep(15)
sh("""printf '%s%s%s' 'X5O!P%@AP[4\\PZX54(P^)7CC)7}' '$EICAR-STANDARD-ANTIVIRUS' '-TEST-FILE!$H+H*' > /sdcard/Download/prueba.txt""")
espera("aviso de archivo nuevo", lambda: "prueba.txt: riesgo alto" in avisos(), 60)
adb("push", "falsa.apk", "/sdcard/Documents/foto.jpg")
espera("aviso de APK disfrazado", lambda: "foto.jpg: riesgo alto" in avisos(), 90)
print(adb("install", "-r", "falsa.apk"))
espera("aviso de app espía instalada", lambda: "Centinela: riesgo alto" in avisos(), 60)
sh("cmd statusbar expand-notifications"); time.sleep(3); foto("3-avisos"); sh("cmd statusbar collapse"); time.sleep(2)
tocar(r'text="Analizar ahora"')
espera("análisis completo", lambda: "Analizar de nuevo" in pantalla(), 180); foto("4-resultado")
for i in (5, 6, 7): sh("input swipe 500 1900 500 500 400"); time.sleep(2); foto(f"{i}-lista")
sh(f"am start -n {P}/.MainActivity -d 'centinela:com.fone#paquete'"); time.sleep(5); foto("8-detalle")
if "TheTruthSpy" not in pantalla(): fallos.append("el detalle no abrió desde el aviso")
sh(f"am start -n {P}/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Nequi:\\ cuenta\\ bloqueada\\ https://nequi-verificacion.com/login'")
espera("enlace compartido", lambda: "Se hace pasar por Nequi" in pantalla(), 30); foto("9-enlace")
tocar(r'text="Volver"'); time.sleep(2)
for _ in range(3): sh("input swipe 500 500 500 2000 200")
tocar(r'text="Historial[^"]*"'); espera("historial", lambda: "prueba.txt: riesgo alto" in pantalla(), 20); foto("91-historial")
tocar(r'text="Volver"'); time.sleep(2)
for _ in range(5): sh("input swipe 500 1900 500 300 200")
time.sleep(2); foto("92-final")
espera("lista descargada", lambda: "Actualizada el" in pantalla(), 40)
sh(f"am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{P}"); time.sleep(4); foto("93-icono")
sh("input keyevent HOME"); time.sleep(2); sh("input swipe 500 1800 500 400 300"); time.sleep(3); foto("94-cajon")
log = adb("logcat", "-d"); open("salida/logcat.txt", "w").write(log)
for l in log.splitlines():
    if "FATAL EXCEPTION" in l or f"ANR in {P}" in l: fallos.append(l)
print([l for l in log.splitlines() if " Centinela" in l][:20])
print("FALLOS:", fallos); sys.exit(bool(fallos))
