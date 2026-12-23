@echo off
echo Instalando lo necesario para YouTube (yt-dlp, ffmpeg, deno)...
winget install -e --id yt-dlp.yt-dlp
winget install -e --id yt-dlp.FFmpeg
winget install -e --id DenoLand.Deno
echo.
echo Listo. Cierra Minecraft y tu launcher, y vuelve a abrirlos.
pause
