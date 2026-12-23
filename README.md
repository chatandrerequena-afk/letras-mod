<p align="center">
  <img src="docs/logo.png" alt="Letras+, mod de letras de canciones en 3D para Minecraft" width="820">
</p>

<h1 align="center">Letras+ | Mod de música y letras en 3D para Minecraft</h1>

<p align="center">
  <b>Tu canción no suena de fondo: aparece en tu mundo.</b><br>
  Gratis, en español, sin Spotify y sin cuentas.
</p>

<p align="center">
  <a href="https://github.com/chatandrerequena-afk/letras-mod/releases"><img src="https://img.shields.io/badge/Descargar-Gratis-ff7ad6?style=for-the-badge" alt="Descargar gratis"></a>
  <img src="https://img.shields.io/badge/Minecraft-26.1.2-b388ff?style=for-the-badge" alt="Minecraft 26.1.2">
  <img src="https://img.shields.io/badge/Loader-Fabric-5eead4?style=for-the-badge" alt="Fabric">
  <img src="https://img.shields.io/badge/Licencia-MIT-ffe066?style=for-the-badge" alt="Licencia MIT">
</p>

---

## Imagina esto

Vas caminando por la playa al atardecer. Pones tu canción y las palabras empiezan a brotar delante de ti,
justo cuando el cantante las dice. Tu amigo se acerca, ve sobre tu cabeza qué estás escuchando,
pulsa `Ctrl + N` y de pronto los dos están en la misma canción.

Eso es Letras+.

## Lo que lo hace diferente

Muchos mods de letras muestran lo que ya está sonando en otro programa. Letras+ apuesta por otra cosa:

| Función | Cómo funciona |
|---|---|
| **Reproductor dentro del juego** | Buscas la canción o pegas un link de YouTube. No necesitas salir de Minecraft. |
| **Tu música sobre tu cabeza** | Otros jugadores ven la canción, el artista, el minuto y la frase que suena. |
| **Escuchar juntos** | `Ctrl + N`, eliges al jugador más cercano y escuchan lo mismo casi al mismo tiempo. |
| **Hecho en español** | Menú y 16 estilos con nombres en español. |
| **Código abierto** | Licencia MIT: míralo, cámbialo y compártelo. |

## Elige tu estilo

| Ambiente | Estilos |
|---|---|
| Para brillar | Neón, Arcoíris, Galaxia, Oro |
| Con energía | Fuego, Rebote, Temblor, Giro, Gigante |
| Tranquilos | Hielo, Lluvia, Fantasma, Algodón, Clásico |
| Retro | Matrix, Máquina |

¿No te decides? Pulsa `K` y que decida la suerte. O activa el aleatorio por palabra y deja que cada una salga distinta.

## Todo lo que trae

- Letras flotando en 3D que aparecen delante de ti mientras avanzas.
- Palabra por palabra, frases completas o modo Mixto.
- Destellos de colores alrededor de la letra.
- Búsqueda de canciones y links de YouTube, con portadas.
- Categorías: Éxitos latinos, Reguetón, Trap latino, Salsa, Bachata, Cumbia, Corridos, Baladas, Pop, Rock en español, Electrónica y K-pop.
- Ordena los resultados por más nuevos, más likes o más vistas.
- Instala solo lo que necesita: no hay que ejecutar nada.
- Letra automática: [LRCLIB](https://lrclib.net) o, si no está, los subtítulos del video. Sin botones.
- Música de Audius y tus propios MP3.
- Ajuste de sincronización, tamaño, volumen y barra de karaoke.

## Controles

| Tecla | Acción |
|---|---|
| `Ctrl + M` | Abrir el menú |
| `Ctrl + N` | Escuchar juntos |
| `K` | Estilo aleatorio |

Se pueden cambiar en *Opciones > Controles*.

## Instalación en 3 pasos

1. Instala [Fabric Loader](https://fabricmc.net/use/) para Minecraft 26.1.2.
2. Descarga `letras-2.1.0.jar` desde [Releases](https://github.com/chatandrerequena-afk/letras-mod/releases) y el [Fabric API](https://modrinth.com/mod/fabric-api).
3. Pon ambos archivos en la carpeta `.minecraft/mods` y abre el juego.

### La primera vez

En Windows, al abrir el juego el mod descarga solo (cerca de 90 MB, una única vez)
[yt-dlp](https://github.com/yt-dlp/yt-dlp), [FFmpeg](https://github.com/eugeneware/ffmpeg-static) y [Deno](https://deno.com)
desde sus publicaciones en GitHub, comprueba su SHA-256 y los guarda en `.minecraft/config/letras/bin`.
Verás el avance en el menú (`Ctrl + M`). Algún antivirus puede pedir confirmación.
En Linux y macOS, instala esos programas con tu gestor de paquetes.

## Jugar con amigos

| Dónde juegas | Letras y música | Ver canciones y escuchar juntos |
|---|---|---|
| Un jugador | Sí | No aplica |
| Mundo abierto a LAN | Sí | Sí, si todos tienen el mod |
| Servidor Fabric con el mod | Sí | Sí |
| Servidor sin el mod (vanilla, Paper y otros) | Sí | No |

- En un servidor Fabric, pon el mismo `.jar` y Fabric API en su carpeta `mods`.
- Entre jugadores no se envía audio: cada PC descarga la canción, así que cada quien descarga sus componentes la primera vez.
- Puede haber una diferencia de 1 a 2 segundos.
- Los MP3 propios no se comparten.
- ¿Modo secreto? `Ctrl + M`, pestaña Estilos, **Compartir: no**.

## Preguntas frecuentes

**¿Es de verdad gratis?** Sí, y no pide cuentas.

**¿Necesito Spotify?** No.

**La letra va adelantada o atrasada.** En la pestaña *Letra* usa `-0.5s` y `+0.5s`.

**No sale la letra.** Se busca sola. Algunas canciones no tienen letra publicada ni subtítulos.

**El video tiene una intro larga.** Elige la versión "Audio" o "Lyrics".

**YouTube dejó de funcionar.** Reinicia el juego: el mod intenta actualizarse solo cuando algo falla.

**¿Dónde van mis MP3?** En `.minecraft/config/letras/musica`, con el nombre `Artista - Canción.mp3`.

## Para curiosos

Se compila con JDK 25 y Gradle 9.4.1 (`gradle build`), o automáticamente en GitHub Actions al subir cambios a `main`.

## Aviso

Descargar audio de YouTube va contra sus términos de servicio; úsalo bajo tu responsabilidad y para uso personal.
Las canciones y letras pertenecen a sus autores. Proyecto no afiliado a Mojang, Microsoft, YouTube ni Spotify.

---

<sub>Palabras clave: mod de letras para Minecraft, mod de música para Minecraft, letras en 3D, karaoke en Minecraft,
escuchar música con amigos, YouTube en Minecraft, Fabric 26.1.2, Minecraft lyrics mod, synced lyrics, listen together.</sub>
