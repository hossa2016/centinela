# Centinela

App personal que revisa las apps y los archivos de un teléfono Android (11 o superior) y explica en lenguaje claro por qué algo es riesgoso.

- **Vigilancia automática** de apps y archivos nuevos, con aviso si el teléfono la cierra y un botón para probarla.
- **Control del teléfono:** avisa cuando una app recibe accesibilidad, notificaciones o administración.
- **Cambios:** permisos nuevos, otra firma, ícono escondido o cambio de nombre.
- **Estafas frecuentes:** bancos y entidades falsas, control remoto, préstamos extorsivos y copia de tarjetas por NFC.
- **Archivos:** instaladores disfrazados o alterados, PDF y páginas con trampas.
- **Enlaces:** revisa mensajes compartidos sin abrir el enlace.
- **Respaldo** de confianza, memoria e historial.

## Qué sale del teléfono

| Qué | A quién | Cuándo |
|---|---|---|
| Nada: solo descarga la lista de apps espía | GitHub (Echap) | Cada semana |
| El enlace acortado | El acortador | Si tocas «Ver a dónde lleva» |
| Huella SHA-256, nunca el archivo | MalwareBazaar | Solo si pusiste tu clave |
| El enlace completo | URLhaus | Con tu clave y si tocas «Buscarlo en URLhaus» |

Como en cualquier conexión, esos sitios ven tu dirección IP.

## Límites

Puede dejar pasar malware y puede alertar por apps legítimas. Úsala junto con Play Protect. Sin root no puede ver los datos privados de otras apps,
las apps duales ni el segundo espacio, y no puede impedir una instalación: avisa justo después.

## Firma

El APK se firma con el secreto `LLAVE_CENTINELA` (el archivo PKCS12 en base64). Sin él, GitHub compila y prueba, pero no publica.

## Datos de terceros

`app/src/main/assets/espias.tsv` se deriva de [stalkerware-indicators](https://github.com/AssoEchap/stalkerware-indicators),
de Echap, con licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Se adaptó el formato con `herramientas/lista_espias.py`.
