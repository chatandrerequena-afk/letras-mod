# 🎵 Letras+ — Letras de canciones en 3D para Minecraft (gratis, sin Spotify)

**Mod de Fabric para Minecraft 26.1.2** que reproduce música dentro del juego y hace aparecer la letra,
palabra por palabra, flotando en el mundo mientras caminas. Sin Spotify, sin cuentas y sin pagar.

*Minecraft lyrics mod · synced lyrics in 3D · YouTube music in Minecraft · listen together · karaoke*

## ⬇️ Descargar

Ve a **[Releases](https://github.com/chatandrerequena-afk/letras-mod/releases)** y baja `letras-2.0.0.jar`.

## ✨ Funciones

- **Letras 3D en el mundo:** aparecen delante de ti y se quedan flotando mientras avanzas.
- **Palabra por palabra**, frases completas o modo **Mixto**.
- **16 estilos en español:** Clásico, Neón, Arcoíris, Fuego, Hielo, Galaxia, Oro, Matrix, Rebote, Temblor, Giro, Lluvia, Gigante, Fantasma, Algodón y Máquina.
- **Estilos aleatorios:** con un botón, con la tecla `K`, o automático por palabra o por frase.
- **Partículas de colores** alrededor de la letra.
- **YouTube:** busca por nombre o pega un link y se reproduce solo.
- **Letra automática:** se busca en [LRCLIB](https://lrclib.net) y se sincroniza sola.
- **Sobre tu cabeza:** otros jugadores ven tu canción, artista, minuto y la línea que suena.
- **Escuchar juntos (`Ctrl+N`):** elige al jugador más cercano y escucha su canción al mismo tiempo.
- **Tus MP3** y música de Audius.
- Barra de karaoke opcional, tamaño de letra y "ver a través de bloques".

## 🎮 Controles

| Tecla | Qué hace |
|---|---|
| `Ctrl + M` | Abre el menú |
| `Ctrl + N` | Escuchar juntos |
| `K` | Estilo aleatorio |

Se pueden cambiar en *Opciones > Controles*.

## 📦 Instalación

1. Instala [Fabric Loader](https://fabricmc.net/use/) para Minecraft 26.1.2.
2. Pon en `.minecraft/mods` el [Fabric API](https://modrinth.com/mod/fabric-api) y `letras-2.0.0.jar`.

### Activar YouTube (Windows, una sola vez)

Baja `instalar-youtube.bat` (está en Releases), haz doble clic y reinicia Minecraft y tu launcher.
Instala [yt-dlp](https://github.com/yt-dlp/yt-dlp), FFmpeg y Deno.
En Linux o macOS, instala esos tres programas con tu gestor de paquetes.

Sin esto el mod funciona igual, pero solo busca en Audius y en tus MP3.

## 👥 Multijugador

| Dónde juegas | Letras y música | Ver canciones de otros y escuchar juntos |
|---|---|---|
| Un jugador | ✅ | — |
| Mundo abierto a LAN | ✅ | ✅ todos con el mod |
| Servidor Fabric con el mod instalado | ✅ | ✅ |
| Servidor sin el mod (vanilla, Paper, etc.) | ✅ | ❌ |

- En un servidor, pon el mismo `.jar` y Fabric API en la carpeta `mods` del servidor.
- No se envía audio entre jugadores: cada PC descarga la canción, así que **quien escucha también necesita yt-dlp**.
- Puede haber una diferencia de 1 a 2 segundos entre jugadores.
- Los MP3 propios no se pueden compartir.
- Si no quieres que vean tu música: `Ctrl+M` > Estilos > **Compartir: no**.

## ❓ Problemas comunes

- **La letra va adelantada o atrasada:** pestaña *Letra*, botones `-0.5s` / `+0.5s`.
- **Sale sin letra:** escribe `artista canción` en *Letra* y pulsa *Buscar letra*. No todas las canciones tienen letra publicada.
- **El video tiene una intro larga:** elige la versión "Audio" o "Lyrics".
- **YouTube dejó de funcionar:** `winget upgrade yt-dlp.yt-dlp`
- **Tus MP3:** cópialos a `.minecraft/config/letras/musica` como `Artista - Canción.mp3`.

## 🛠️ Compilar

Con JDK 25 y Gradle 9.4.1: `gradle build`. El `.jar` queda en `build/libs/`.
También se compila solo en GitHub Actions al subir cambios a `main`.

## ⚖️ Aviso

Descargar audio de YouTube va contra sus términos de servicio; úsalo bajo tu responsabilidad y para uso personal.
Las canciones y letras pertenecen a sus autores. Este proyecto no está afiliado a Mojang, Microsoft, YouTube ni Spotify.

Licencia [MIT](LICENSE): gratis para usar y modificar.
