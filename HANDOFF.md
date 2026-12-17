# HANDOFF — LinkDrop (`com.linkdrop.app`)

Guia de continuidade para trabalhar no LinkDrop a partir do projeto remoto na nuvem (ou desktop), sem perder o histórico construído da `v0.1.0` até a `v0.9.0`.

## 1. Visão geral do projeto

- **App:** LinkDrop (`com.linkdrop.app`) — aplicativo Android pessoal (Kotlin + Jetpack Compose + Material 3) para baixar vídeos, GIFs animados, áudios, imagens e carrosséis de redes sociais a partir de qualquer link, com prévia/player no Bottom Sheet, thumbnails na fila e histórico, acesso ao link original em falhas, galeria e player embutidos, fila de downloads real, criador/gerenciador de figurinhas (estáticas, animadas e com som) para WhatsApp e auto-atualizador de APK pelo GitHub Releases.
- **Versão atual:** `v0.9.0` (`versionCode = 13`, `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`) — release sobre [`v0.8.2`](https://github.com/WillianFaino/linkdrop/releases/tag/v0.8.2).
- **Identidade visual:** **Obsidian Mint** (`#0C0F12` / `#111519` / `#161B20` + esmeralda/menta `#10B981` / `#34D399`, `useDynamicColor = false` por padrão com toggle opcional para Material You).
- **Idioma da UI e das conversas:** Português do Brasil (PT-BR), direto ao ponto.

## 2. Stack técnica e arquitetura

- **Build & CI:** AGP `8.7.3`, Kotlin `2.1.0`, KSP `2.1.0-1.0.29`, Compose BOM `2025.02.00`.
- **Assinatura persistente no CI (`.github/workflows/android-build.yml`):**
  - Keystore PKCS12 salvo nos Secrets do repositório (`SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) e configurado via `signingConfigs.create("ci")` no `app/build.gradle.kts`.
  - **Importante:** qualquer aumento em `versionName` no `app/build.gradle.kts` dispara build, unit tests e publicação automática da release `v<versionName>` com `linkdrop-v<versionName>-debug.apk` assinado com a mesma chave (permitindo atualização in-place sem conflito de pacote desde a `v0.2.2`).
- **Motor híbrido de download e prévia:**
  - `youtubedl-android:0.18.1` (`library`, `ffmpeg`, `aria2c`) — exige `android:extractNativeLibs="true"` no `AndroidManifest.xml` e `packaging { jniLibs { useLegacyPackaging = true } }`.
  - Extração nativa (`NativeImageExtractor` + `NativeImageExtractorParser`) para imagens/carrosséis/fallbacks (Reddit `.json`, X/Twitter via `api.fxtwitter.com`, OpenGraph HTML).
  - Prévia rápida e em lote (`LinkPreviewFetcher` + `LinkPreviewParser`) para YouTube oEmbed, FxTwitter, Reddit JSON, TikTok oEmbed, OpenGraph HTML e resolução sob demanda de stream via `YtDlpEngine.fetchMetadata` para o player Media3 inline do `QuickDownloadSheet`.
  - Cookies por sessão via `WebView` + import/export Netscape `cookies.txt` (`CookieStore`, `NetscapeCookieCodec`).
- **Persistência & Fila:**
  - Room `version = 5` (`MIGRATION_1_2` para tabelas de figurinhas; `MIGRATION_2_3` adicionando `priority` em `downloads`; `MIGRATION_3_4` adicionando `thumbnailUrl` em `downloads`; `MIGRATION_4_5` adicionando `hasSound`, `soundFileName` e `soundFileSizeBytes` para figurinhas com som), DataStore Preferences, WorkManager (`DownloadWorker`, `DownloadQueueManager`, `QueueScheduler`).
- **Mídia & Figurinhas:**
  - `media3-exoplayer:1.5.1` + `media3-ui:1.5.1` + `coil-compose` + `coil-gif:2.7.0` (`ImageDecoderDecoder`/`GifDecoder` registrados em `LinkDropApplication`).
  - `play-services-mlkit-subject-segmentation:16.0.0-beta1` (`BackgroundRemover`, pacote `com.google.mlkit.vision.segmentation.subject`, opcional em figurinhas estáticas).
  - `StickerConverter`: usa `libffmpeg.so` do `youtubedl-android` + Canvas Android para gerar WebP `512x512` (`<= 500 KB` animada, `<= 100 KB` estática) e áudio Ogg Opus (`<= 256 KB`, `<= 10s`), validados via `StickerSoundValidator` e expostos pelo `StickerPackContentProvider` para envio oficial ao WhatsApp (`com.whatsapp` / `com.whatsapp.w4b`).

## 3. Histórico de versões (`docs/specs/`)

Todas as especificações e contratos já aprovados estão salvos no repositório:
- [`docs/specs/linkdrop-v1.md`](docs/specs/linkdrop-v1.md) — Core híbrido (`yt-dlp` + extrator nativo), cookies, MediaStore, checador de releases.
- [`docs/specs/linkdrop-v2.md`](docs/specs/linkdrop-v2.md) — Identidade Obsidian Mint, Quick Settings Tile, detecção de clipboard (`onWindowFocusChanged(true)`).
- [`docs/specs/linkdrop-v3.md`](docs/specs/linkdrop-v3.md) — Aba Galeria embutida + Histórico de downloads.
- [`docs/specs/linkdrop-v4.md`](docs/specs/linkdrop-v4.md) — Player Media3 embutido (vídeo + áudio) e suporte a GIFs animados via Coil.
- [`docs/specs/linkdrop-v5.md`](docs/specs/linkdrop-v5.md) — Criador de figurinhas WhatsApp, remoção de fundo opcional por IA, simulador chat claro/escuro e gerenciador de pacotes.
- [`docs/specs/linkdrop-v6.md`](docs/specs/linkdrop-v6.md) — Fila de downloads real com prioridade, limite concorrente (`1..5`), modo Só Wi-Fi e Bolinha flutuante sob demanda (`SYSTEM_ALERT_WINDOW`).
- [`docs/specs/linkdrop-v7.md`](docs/specs/linkdrop-v7.md) — Auto-atualizador de APK in-app (`FileProvider` + `REQUEST_INSTALL_PACKAGES`) e limpeza automática de APKs antigos em `cacheDir/updates/`.
- [`docs/specs/linkdrop-v8.md`](docs/specs/linkdrop-v8.md) — Acesso ao link em falhas no Histórico/Fila, thumbnails nos downloads, prévia em lote e player de vídeo inline no Bottom Sheet, e correção do preview de GIFs em Criar Figurinha.
- [`docs/specs/sticker-sounds.md`](docs/specs/sticker-sounds.md) — Figurinhas com som oficial do WhatsApp (`Ogg Opus <= 256 KB / <= 10s`), áudio do vídeo ou externo, prévia com som e 4 categorias de pacotes.

## 4. Regras de trabalho do Willian (seguir sempre)

1. **Mini-Spec antes de codar:** para novas features, integrações ou regras de negócio, apresentar uma Mini-Spec curta (5–10 linhas: Objetivo, Contrato exato, Fora de Escopo, Aceite/Verificação), esperar aprovação e salvar em `docs/specs/<slug>.md`. Bugs simples e ajustes visuais podem ser executados direto e verificados.
2. **NUNCA usar `AccessibilityService`:** bloqueia apps bancários no Brasil e sofre com revogações/travamentos no Android.
3. **Sem inventar métricas ou dados não observados:** reportar apenas testes, comandos e saídas executados após a edição final.
4. **Atualização de versão:** ao concluir uma entrega que deva gerar novo APK instalável no celular, incrementar `versionCode` e `versionName` em `app/build.gradle.kts` para o CI publicar a release automaticamente.

## 5. Bugs conhecidos / Status recente

- **Corrigido na `v0.8.0` (aguardando confirmação visual no aparelho/emulador):** bug da preview preta em GIFs na tela **Criar Figurinha** ([`docs/bugs/gif-sticker-preview-black.md`](docs/bugs/gif-sticker-preview-black.md)), corrigido separando `StickerSourceType` (`IMAGE`, `GIF`, `VIDEO`), lendo duração real via `GifMetadataParser`, exibindo prévia animada via Coil / estática congelada via `Bitmap` e corrigindo conversão WebP estática e animada no `StickerConverter`.
- **Corrigido na `v0.8.1`:** travamento/lentidão extrema ao converter GIF/vídeo animado para figurinha WebP no `StickerConverter` (`libwebp_anim`, `-pix_fmt yuva420p`, `-compression_level 3`, `-nostdin`, `-ignore_loop 1`, `-fps_mode passthrough`, `-t` na saída, `chooseNextLadderIndex` com salto de overshoot, timeout de 45s por tentativa e 30s na inicialização do `ytDlpEngine`, dreno não-bloqueante de log, progresso em tempo real e botão "Cancelar conversão" + cancelamento no `onDispose` da `StickerEditorScreen`).

- **Corrigido na `v0.8.2`:** falha silenciosa ao exportar pacotes para o WhatsApp ("nada acontece"): trocado `context.startActivity` por `ActivityResultContracts.StartActivityForResult()` (WhatsApp exige `callingActivity != null`), alinhado o `StickerPackContentProvider` ao contrato oficial (`whatsapp_will_not_cache_stickers`, `sticker_accessibility_text`, cursor não-nulo em pack único e `openFile` com validação de caminho), adicionada validação prévia do pacote/ícone de bandeja (`preparePackForWhatsAppExport`), suporte a WhatsApp Consumer/Business + leitura do status de whitelist (`WhatsAppStickerIntegration`), tratamento visível de erros e botões claros ("Adicionar ao WhatsApp" / "Atualizar no WhatsApp").
- **Implementado na `v0.9.0`:** suporte oficial a **Figurinhas com Som (Sticker Sounds)** para WhatsApp Android `2.26.48.10+`: áudio extraído do próprio vídeo (mesmo recorte e velocidade) ou arquivo de áudio/vídeo externo via `OpenDocument`, conversão Ogg Opus (`libopus`, `-ac 1`, `loudnorm`, `aresample=48000:async=1:first_pts=0`, ladder `32k -> 24k -> 16k`, validação `<= 256 KB` / `<= 10s` no `StickerSoundValidator`), áudio desativado por padrão no editor, controle de som na prévia de vídeo do editor, reprodução interativa na `WhatsAppStickerPreviewPane` e nos pacotes, Room v5 (`MIGRATION_4_5`), `sticker_sound_file_name` + `audio/ogg` no `StickerPackContentProvider`, e separação estrita dos pacotes em 4 categorias (`Estático`, `Estático com som`, `Animado`, `Animado com som`).