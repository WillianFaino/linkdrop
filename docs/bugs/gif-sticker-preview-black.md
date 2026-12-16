# Bug: Preview preta na tela "Criar Figurinha" ao usar um GIF baixado

- **Versão testada:** `v0.7.0` (`versionCode = 9`)
- **Ambiente do teste:** Emulador local `medium_phone` (`emulator-5554`), Android 16.0 (API 36), `x86_64`
- **Data da reprodução:** 2026-12-16
- **Status:** Confirmado com evidências

## Passos para reproduzir

1. No LinkDrop (`v0.7.0`), baixar o link público `https://x.com/TwitterDev/status/1460323737035677698` selecionando o formato **GIF** (salvo como `image/gif` em `/storage/emulated/0/Pictures/LinkDrop/GIFs/...gif`).
2. Abrir a aba **Galeria** — o item aparece listado com a badge `GIFs` ([evidência 01](evidence/01-gallery-gif.png)).
3. Tocar no item da Galeria e selecionar **Criar Figurinha WhatsApp**.
4. Observar a tela `Criar Figurinha` com o switch **"Figurinha animada"** ligado por padrão ([evidência 02](evidence/02-animated-on-black-preview.png)).
5. Desmarcar o switch **"Figurinha animada"** ([evidência 03](evidence/03-animated-off-gif-visible.png)).
6. *(Adicional observado no teste)* Com **"Figurinha animada"** desmarcada, tocar em **Gerar prévia no WhatsApp**.

## Comportamento observado

1. **Com "Figurinha animada" marcada (padrão):** o quadro de pré-visualização no topo fica **totalmente preto** ([`02-animated-on-black-preview.png`](evidence/02-animated-on-black-preview.png)).
2. **Ao desmarcar "Figurinha animada":** a pré-visualização passa a exibir o **GIF em movimento** ([`03-animated-off-gif-visible.png`](evidence/03-animated-off-gif-visible.png)), comportamento oposto ao esperado para uma figurinha estática.
3. **Ao tocar em "Gerar prévia no WhatsApp" no modo estático a partir do GIF:** o app dispara erro em `Toast` (`"Não foi possível extrair frame do vídeo."`) e permanece na tela de edição sem gerar a prévia.

## Evidências

| Etapa | Captura |
| --- | --- |
| 1. GIF baixado do X/Twitter listado na Galeria (`GIFs`) | ![Galeria com GIF](evidence/01-gallery-gif.png) |
| 2. "Criar Figurinha" com "Figurinha animada" ligada → preview preta | ![Preview preta com animada ON](evidence/02-animated-on-black-preview.png) |
| 3. "Criar Figurinha" com "Figurinha animada" desligada → GIF visível em movimento | ![GIF visível com animada OFF](evidence/03-animated-off-gif-visible.png) |

### Trecho do `logcat` capturado no emulador (`emulator-5554`)

```text
12-16 17:44:16.276  3157  3157 I ExoPlayerImpl: Init 89ff714 [AndroidXMedia3/1.5.1] [emu64xa, sdk_gphone64_x86_64, Google, 36]
12-16 17:44:16.864  1463  1471 I MediaProvider: Open with lower FS for /storage/emulated/0/Pictures/LinkDrop/GIFs/Developers - Introducing a new era for the Twitter Developer Platform!   📣The [.gif. Uid: 10217
12-16 17:44:17.330  3157  8700 E ExoPlayerImplInternal: Playback error
12-16 17:44:17.330  3157  8700 E ExoPlayerImplInternal:   androidx.media3.exoplayer.ExoPlaybackException: Source error
12-16 17:44:17.330  3157  8700 E ExoPlayerImplInternal:   Caused by: androidx.media3.exoplayer.source.UnrecognizedInputFormatException: None of the available extractors (FlvExtractor, FlacExtractor, WavExtractor, FragmentedMp4Extractor, Mp4Extractor, AmrExtractor, PsExtractor, OggExtractor, TsExtractor, MatroskaExtractor, AdtsExtractor, Ac3Extractor, Ac4Extractor, Mp3Extractor, AviExtractor, JpegExtractor, PngExtractor, WebpExtractor, BmpExtractor, HeifExtractor, AvifExtractor) could read the stream. {contentIsMalformed=false, dataType=1}
```

## Causa raiz no código

O problema ocorre porque `MediaItemType.GIF` está sendo colapsado no booleano `isVideo = true`:

1. **`app/src/main/java/com/linkdrop/app/ui/screens/GalleryScreen.kt` (linha 237):**
   ```kotlin
   onCreateSticker(item.uriString, item.mediaType == MediaItemType.VIDEO || item.mediaType == MediaItemType.GIF)
   ```
2. **`app/src/main/java/com/linkdrop/app/ui/screens/StickerEditorScreen.kt` (linhas 500–515):**
   - Quando `isSourceVideo && config.isAnimated`, o componente renderiza `LoopingTrimPreviewPlayer`, que usa `ExoPlayer` (`Media3 1.5.1`). O `ExoPlayer` não possui extractor para `image/gif`, falha com `UnrecognizedInputFormatException` e deixa a `PlayerView` preta. (O `MediaMetadataRetriever` na linha 365 também não lê duração de `.gif` e cai no fallback `10_000L`.)
   - Quando `config.isAnimated` muda para `false`, o `else` renderiza `AsyncImage(model = sourceUri)` via Coil. Como `LinkDropApplication` registra `ImageDecoderDecoder`/`GifDecoder`, o Coil reproduz o GIF **animado**, mesmo com "Figurinha animada" desmarcada.
3. **`app/src/main/java/com/linkdrop/app/stickers/StickerConverter.kt` (`loadStaticBitmap`, linhas 81–94):**
   - Ao gerar figurinha **estática** (`!config.isAnimated`) com `isSourceVideo = true`, chama `MediaMetadataRetriever.setDataSource(context, uri)` em cima do arquivo `.gif`, que falha ao extrair frame de vídeo em vez de decodificar o primeiro frame via `ImageDecoder`/`BitmapFactory` (ou permitir frame específico do GIF).

## Correção recomendada

1. Diferenciar o tipo de origem na navegação para `StickerEditorScreen` (ex.: `StickerSourceType` com `IMAGE`, `GIF`, `VIDEO`, ou passar `mimeType` / `MediaItemType` no lugar de um booleano `isVideo`). *Nota:* checar também pontos em `StickersScreen.kt` (se usar Photo Picker/mídia externa para criar figurinha).
2. **Preview no topo da `StickerEditorScreen`:**
   - **Vídeo real (`VIDEO`) + `isAnimated = true`:** manter `LoopingTrimPreviewPlayer` (`ExoPlayer`).
   - **GIF (`GIF`) + `isAnimated = true`:** exibir com Coil (`AsyncImage` usando `ImageLoader` com `GifDecoder`/`ImageDecoderDecoder`) para animar de verdade sem erro do ExoPlayer; se GIF não usar recorte temporal do ExoPlayer ou usar FFmpeg `-ss`/`-t` por duração do GIF (via `Movie`/`AnimatedImageDrawable` ou `ffprobe`), alinhar o slider de trecho com a duração real do GIF (ou ocultar o controle de trim quando não houver duração/trim aplicável, se essa for a decisão de UX).
   - **Qualquer mídia + `isAnimated = false` (estática):**
     - Para `IMAGE` ou `GIF`: renderizar frame estático congelado no preview (ex.: `BitmapFactory`/`ImageDecoder` do primeiro frame, ou request Coil sem animação) para não confundir o usuário mostrando movimento no modo estático.
     - Para `VIDEO`: extrair frame no instante `startMs` para preview estática (ou frame congelado) coerente com o que `StickerConverter` vai gerar.
3. **Conversão estática em `StickerConverter.loadStaticBitmap`:**
   - Só usar `MediaMetadataRetriever` quando a origem for `VIDEO`; para `GIF` e `IMAGE`, decodificar o `Bitmap` com `ImageDecoder`/`BitmapFactory` (mantendo `isMutableRequired = true` e `ALLOCATOR_SOFTWARE` para funcionar com `BackgroundRemover` / Canvas).
4. **Conversão animada em `StickerConverter` (`encodeAnimatedWebpAdaptive`):**
   - Validar explicitamente a geração de figurinha **animada** a partir de `image/gif` (extensão `"gif"` em `copyUriToTempFile` e flags FFmpeg compatíveis com GIF de entrada).
5. **Verificação pós-correção:**
   - Unit tests cobrindo resolução de tipo (`GIF` vs `VIDEO` vs `IMAGE`) e fluxo estático/animado.
   - Reteste manual/automatizado no emulador seguindo os mesmos 6 passos acima, garantindo preview visível animada com switch ligado, preview congelada com switch desligado e geração bem-sucedida de prévia WhatsApp nos dois modos.