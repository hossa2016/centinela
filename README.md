# Centinela

App personal que revisa las apps y los archivos de un teléfono Android (11 o superior) y explica en lenguaje claro por qué algo es riesgoso.

- **Vigilancia automática** de apps y archivos nuevos, con aviso si el teléfono la cierra y un botón para probarla.
- **Control del teléfono:** avisa cuando una app recibe accesibilidad, notificaciones o administración.
- **¿Me vigilan?:** revisa teclados, certificados, VPN, depuración USB, control del teléfono y bloqueo de pantalla, y guía la revisión de WhatsApp y Google. La vigilancia avisa si algo de eso cambia.
- **Bloqueo con huella** o PIN para que nadie más apague la vigilancia.
- **Cambios:** permisos nuevos, otra firma, ícono escondido o cambio de nombre.
- **Estafas frecuentes:** bancos y entidades falsas, control remoto, préstamos extorsivos y copia de tarjetas por NFC.
- **Archivos:** instaladores disfrazados o alterados, PDF y páginas con trampas.
- **Mensajes y enlaces:** revisa lo que compartes, tenga enlace o no, sin abrir nada.
- **Llamadas:** dice qué se sabe de los números que no están en contactos, y silencia o bloquea los que elijas. Android solo le pasa esos números, así que no pide permiso de contactos ni de registro de llamadas.
- **Sospechosos:** guarda esas llamadas y los mensajes que elijas, solo en el teléfono, y los exporta.
- **Ya caí, ¿qué hago?:** pasos y teléfonos de Colombia para los casos más comunes, sin internet.
- **Versión nueva:** avisa si hay una; nunca se instala sola.
- **Respaldo** de confianza, memoria, historial, números y mensajes guardados.

## Qué sale del teléfono

| Qué | A quién | Cuándo |
|---|---|---|
| Nada: solo descarga la lista de apps espía | GitHub (Echap) | Cada semana y al tocar «Actualizar ahora» |
| Nada: solo descarga el número de la última versión | GitHub (este repositorio) | Una vez al día y al tocar «Buscar versión nueva» |
| El enlace acortado | El acortador | Si tocas «Ver a dónde lleva» |
| Huella SHA-256 de instaladores, programas, archivos sospechosos y apps que no son de tienda; nunca el archivo | MalwareBazaar | Solo si pusiste tu clave, que viaja en cada consulta y liga esas huellas a tu cuenta |
| El enlace completo | URLhaus | Con tu clave y si tocas «Buscarlo en URLhaus» |

Como en cualquier conexión, esos sitios ven tu dirección IP. El respaldo es un archivo legible con tus apps, sus permisos, el historial y los números y mensajes completos que guardaste: guárdalo donde solo tú lo veas.

## Límites

Puede dejar pasar malware y puede alertar por apps legítimas. Úsala junto con Play Protect. Sin root no puede ver los datos privados de otras apps,
las apps duales ni el segundo espacio. No lee los SMS ni WhatsApp por su cuenta: Play Protect bloquea la instalación de apps de fuera de la tienda que lo piden. Y no puede impedir una instalación: avisa justo después.

## Firma

El APK se firma con el secreto `LLAVE_CENTINELA` (el archivo PKCS12 en base64). Sin él, GitHub compila y prueba, pero no publica.
La huella SHA-256 del certificado es `2cf6c7754ad77d7e827df56cc746cd4f4d21cbd2ade48c1d522319ab00ebbd8f`; el flujo la comprueba antes de publicar.

## Datos de terceros

`app/src/main/assets/espias.tsv` se deriva de [stalkerware-indicators](https://github.com/AssoEchap/stalkerware-indicators),
de Echap, con licencia [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Se adaptó el formato con `herramientas/lista_espias.py`.
