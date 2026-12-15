# LinkDrop

Aplicativo Android pessoal e open-source para baixar **vídeos, GIFs animados, áudios, imagens e carrosséis** de redes sociais diretamente pelo link ou pelo menu **Compartilhar** do Android — rodando 100% local no aparelho com `yt-dlp` + `FFmpeg` + extratores nativos em Kotlin.

## Recursos

- **Share Sheet (`ACTION_SEND`) inteligente:** compartilhe o link de qualquer app para abrir um *Bottom Sheet* rápido sobre a tela atual (com opção de *download imediato* nas configurações).
- **Motor Híbrido Local:**
  - `youtubedl-android` (`yt-dlp` + `FFmpeg` + `aria2c`) para vídeos, áudios e conversão de vídeo para **GIF animado** com geração de paleta (`palettegen` / `paletteuse`).
  - **Extratores nativos em Kotlin** para imagens e carrosséis (Reddit, X/Twitter via FxTwitter, Instagram, Threads, TikTok e fallback OpenGraph).
- **Autenticação Local (Cookies):** WebView interno por rede + importação/exportação de `cookies.txt` (salvos apenas no dispositivo).
- **Fila e Galeria:** fila simultânea via `WorkManager` + Foreground Service, salvando via `MediaStore` em subpastas por tipo (`Vídeos`, `Áudios`, `GIFs`, `Imagens`).
- **Auto-update:** atualização do extrator `yt-dlp` com 1 toque dentro do app + checagem de novo APK via GitHub Releases.

## Como obter o APK

1. Acesse a aba **Actions** ou **Releases** deste repositório no GitHub.
2. Baixe o artefato `app-debug.apk` (ou release mais recente) e instale no Android.

## Como compilar localmente

Requer JDK 17 e Android SDK (API 35):

```bash
gradle testDebugUnitTest assembleDebug
```
