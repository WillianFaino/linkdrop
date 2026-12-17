# Mini-Spec — Figurinhas com Som (WhatsApp Sticker Sounds) e Pastas por Categoria (`v0.9.0`)

## Objetivo
Permitir criar figurinhas (estáticas e animadas) com som opcional usando o próprio áudio do vídeo ou um áudio externo escolhido no aparelho, reproduzir o som nas prévias e nos pacotes, manter o áudio **desativado por padrão** no editor e organizar os pacotes em **4 categorias separadas**:
1. `Estático`
2. `Estático com som`
3. `Animado`
4. `Animado com som`

## Contrato exato
1. **Compatibilidade WhatsApp (`WhatsApp/stickers` oficial):**
   - Áudio em Ogg Opus (`.opus`), mono (`-ac 1`), `loudnorm`, `aresample=48000:async=1:first_pts=0`, `-c:a libopus`, ladder de bitrate `32k -> 24k -> 16k`, `-map_metadata -1`.
   - Limites validados localmente via [`StickerSoundValidator`](../../app/src/main/java/com/linkdrop/app/stickers/StickerSoundValidator.kt): cabeçalho `OggS` + `OpusHead`, duração `1ms..10_000ms` (`<= 10s`), tamanho `<= 256 KB`, nome `<= 128` chars sem `/`, `\` ou `..`.
   - [`StickerPackContentProvider`](../../app/src/main/java/com/linkdrop/app/stickers/StickerPackContentProvider.kt) expõe a 4ª coluna `sticker_sound_file_name` em `/stickers/<pack_id>` e serve `.opus` com MIME `audio/ogg` em `stickers_asset/<pack_id>/<sound_file>`.
   - Funciona no WhatsApp Android `2.26.48.10+` (versões anteriores ignoram `sticker_sound_file_name`).
2. **Editor ([`StickerEditorScreen.kt`](../../app/src/main/java/com/linkdrop/app/ui/screens/StickerEditorScreen.kt)):**
   - Som **desativado por padrão** (`StickerSoundSource.NONE`).
   - Em **vídeos**: toggle **"Incluir som do vídeo"** (desabilitado se `METADATA_KEY_HAS_AUDIO != "yes"`); usa o mesmo recorte `startMs..endMs` e mesma velocidade (`0.5x` a `2.0x`), inclusive em figurinhas estáticas criadas a partir de um frame do vídeo. Ao ativar o toggle, o som na prévia do vídeo é ativado automaticamente; também há botão explícito de ativar/mutar na prévia.
   - Em **qualquer mídia** (`IMAGE`, `GIF`, `VIDEO`): **"Escolher áudio externo"** (`OpenDocument` com `audio/*` e `video/*`), recorte próprio de `0.5s` a `10s`, botão **"Ouvir trecho"** / **"Parar"** e **"Remover som"**.
3. **Prévia WhatsApp e Pacotes ([`WhatsAppStickerPreviewPane.kt`](../../app/src/main/java/com/linkdrop/app/ui/components/WhatsAppStickerPreviewPane.kt), [`StickersScreen.kt`](../../app/src/main/java/com/linkdrop/app/ui/screens/StickersScreen.kt)):**
   - Tocar na figurinha da prévia simulada ou no botão dedicado reproduz o `.opus` final; badges mostram tamanho WebP e tamanho do áudio (`KB / 256 KB`).
   - Pacotes estritamente separados nas **4 categorias** (`isAnimated` × `hasSound`): filtro por chips na tela de Figurinhas, criação de pacote escolhendo tipo + áudio, movimentação apenas entre pacotes da mesma categoria, e exportação para WhatsApp validando imagem + som.
4. **Persistência (Room v4 → v5):**
   - `MIGRATION_4_5` adiciona `hasSound` em `sticker_packs` e `soundFileName` + `soundFileSizeBytes` em `sticker_items`.

## Fora de escopo
- Gravação de áudio ao vivo pelo microfone.
- Efeitos de voz / mudança de pitch independente.
- Adicionar ou editar som em figurinhas já salvas dentro de um pacote sem recriá-las pelo editor.

## Aceite / Verificação
- Comando FFmpeg `libopus` gera `.opus` válido aprovado no parser OggS/OpusHead (`<= 256 KB`, `<= 10s`).
- Testes unitários cobrindo `StickerSoundValidator`, `buildAtempoFilterChain`, `buildStickerSoundFfmpegCommand`, `StickerPackCategory` e `STICKER_COLUMNS` com `sticker_sound_file_name`.
- Build local `testDebugUnitTest assembleDebug` verde e release `v0.9.0` publicada no GitHub Actions.
