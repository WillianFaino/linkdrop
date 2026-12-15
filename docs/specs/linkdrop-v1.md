# Mini-Spec — LinkDrop (v1)

## 1. Objetivo / Problema
App Android pessoal (compartilhável via APK com conhecidos) para baixar vídeos, GIFs, áudios, imagens e carrosséis de qualquer rede social apenas a partir do link, sem depender de servidores externos ou sites com anúncios.

## 2. Contrato Exato
- **Entrada:** Share Sheet do Android (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) abrindo um **Bottom Sheet rápido** sobre o app atual (1 toque para escolher Vídeo/Áudio/GIF/Imagens e qualidade, com opção nas configurações de *download imediato* sem diálogo) + campo para colar links no app principal.
- **Motor Híbrido Local:**
  - `youtubedl-android` (`yt-dlp` + `FFmpeg` + `aria2c` embutidos) para vídeos, áudios, playlists e conversão de qualquer vídeo em **GIF animado** (presets de FPS/resolução + `palettegen`/`paletteuse`).
  - **Extratores nativos em Kotlin** (OkHttp) para posts só de imagem e carrosséis mistos (Instagram, X, Reddit, TikTok slideshows + fallback OpenGraph).
- **Autenticação Local (Cookies):** WebView interno por rede + importação/exportação de `cookies.txt` (salvos apenas no aparelho) compartilhados entre `yt-dlp` e os extratores nativos.
- **Fila e Armazenamento:** Fila simultânea com pause/retry (`WorkManager` + Foreground Service) salvando via `MediaStore` em subpastas por tipo (`Vídeos`, `Áudios`, `GIFs`, `Imagens`) dentro de uma pasta raiz configurável.
- **Atualizações:** Auto-update do `yt-dlp` dentro do app + checagem opcional de novo APK via GitHub Releases.
- **UI:** Kotlin + Jetpack Compose, **Material You** (Material 3 com cores dinâmicas e modo escuro).

## 3. Fora de Escopo (v1)
- Corte/edição de trecho (trim) de vídeo antes de baixar.
- SponsorBlock, download/embutimento de legendas e codecs exóticos (foco em MP4 compatível, MP3/M4A, GIF e JPG/PNG/WEBP).
- Backend em nuvem ou publicação na Google Play Store.

## 4. Aceite e Verificação
- Build Gradle (`testDebugUnitTest assembleDebug`) compilando sem erros e gerando APK instalável.
- Testes unitários cobrindo parsing de URLs, extratores de imagem/carrossel, geração de comandos `yt-dlp`/FFmpeg (incluindo pipeline de GIF), codec de cookies Netscape e checagem de releases GitHub.
