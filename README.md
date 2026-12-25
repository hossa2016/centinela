# Centinela

App personal que revisa las apps y los archivos de un teléfono Android (11 o superior) y explica en lenguaje claro por qué algo es riesgoso.

- **Vigilancia automática:** revisa cada app instalada o actualizada y cada archivo que llega, y avisa.
- **Control del teléfono:** avisa cuando una app recibe accesibilidad, notificaciones o administración.
- **Cambios:** avisa si una app conocida pide permisos nuevos o cambia de firma.
- **Archivos:** instaladores disfrazados, nombres engañosos, PDF y páginas con trampas, en toda la memoria compartida.
- **Enlaces:** comparte un mensaje con Centinela y revisa si el enlace parece un engaño, sin abrirlo.
- **Historial** de las últimas 200 alertas.
- **Apps espía conocidas:** lista incluida, que se renueva sola cada semana desde Echap.
- **MalwareBazaar:** opcional, con tu propia clave. Solo envía la huella SHA-256, nunca el archivo. Con la misma clave puedes buscar un enlace en URLhaus.

## Límites

Puede dejar pasar malware y puede alertar por apps legítimas. Úsala junto con Play Protect.
Sin root no puede ver los datos privados de otras apps ni impedir una instalación: avisa justo después.

## Datos de terceros

`app/src/main/assets/espias.tsv` se deriva de [stalkerware-indicators](https://github.com/AssoEchap/stalkerware-indicators),
de Echap, con licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Se adaptó el formato con `herramientas/lista_espias.py`.
