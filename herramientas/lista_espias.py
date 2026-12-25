"""Convierte la lista de Echap (stalkerware-indicators) al formato que lee la app.
Uso: python3 lista_espias.py CARPETA_DEL_REPOSITORIO SALIDA"""
import csv, sys, yaml
from pathlib import Path
origen, salida = Path(sys.argv[1]), Path(sys.argv[2])
# Llaves públicas de prueba de Android: las usan muchas apps que no tienen nada que ver.
COMUNES = {"61ED377E85D386A8DFEE6B864BD85B0BFAA5AF81", "27196E386B875E76ADF700E7EA84E4C6EEE33DFA",
           "5B368CFF2DA2686996BC95EAC190EAA4F5630FE5", "B79DF4A82E90B57EA76525AB7037AB238A42F5D3"}
filas = set()
for f in yaml.safe_load((origen / "ioc.yaml").read_text()):
    filas |= {("P", p, f["name"]) for p in f.get("packages") or []}
    filas |= {("C", c.upper(), f["name"]) for c in f.get("certificates") or [] if c.upper() not in COMUNES}
with open(origen / "samples.csv") as a:
    filas |= {("H", r["SHA256"].lower(), r["App"]) for r in csv.DictReader(a) if len(r["SHA256"]) == 64}
cab = ("# Fuente: Echap, https://github.com/AssoEchap/stalkerware-indicators (CC BY 4.0). "
       "Formato adaptado; P=paquete, C=certificado SHA-1, H=archivo SHA-256.\n")
salida.write_text(cab + "".join("\t".join(x) + "\n" for x in sorted(filas)))
print({t: sum(x[0] == t for x in filas) for t in "PCH"})
