# Mini-Spec — LinkDrop (v0.8.0)

## 1. Objetivo / Problema
Permitir acessar o link original de downloads que falharam no Histórico e na Fila, exibir thumbnails dos conteúdos nos cards de download/histórico, oferecer uma prévia completa no Bottom Sheet (incluindo player de vídeo embutido e prévia em lote para múltiplos links), além de consolidar a correção da preview preta e conversão de GIFs em Criar Figurinha.

## 2. Contrato Exato
- **Acesso ao link em falhas (`HistoryScreen`, `HomeScreen`, `MediaGalleryHelper`):** validação `http://`/`https://` (`openUrl`), exibição da mensagem de erro no Histórico, URL clicável em falhas/cancelamentos e botão explícito **Abrir link**.
- **Preview e Player no Bottom Sheet (`QuickDownloadSheet` + `LinkPreviewFetcher` + `LinkPreviewParser` + `YtDlpEngine`):** busca rápida em segundo plano sem bloquear **Na fila** e **Baixar agora** (YouTube oEmbed, FxTwitter, Reddit JSON, TikTok oEmbed, OpenGraph HTML com cookies locais e cache em memória), seletor em lote quando houver múltiplos links e player inline Media3 (`ExoPlayer`) sob demanda para reprodução de prévia em vídeo dentro do Bottom Sheet.
- **Thumbnails nos downloads (`DownloadThumbnail`, Room `v4` / `MIGRATION_3_4`):** coluna `thumbnailUrl` em `downloads`, preenchida a partir da prévia do Bottom Sheet ou em background pelo `DownloadQueueManager`/`DownloadWorker`, com fallback local para mídias já baixadas e ícone neutro por tipo.
- **Correção de GIF em Criar Figurinha:** separação de `StickerSourceType` (`IMAGE`, `GIF`, `VIDEO`), leitura real de duração via `GifMetadataParser`, prévia animada via Coil / estática congelada via `Bitmap`, e conversão WebP animada/estática sem `MediaMetadataRetriever` ou seek inválido em GIFs.
- **Versão:** `versionCode = 10`, `versionName = "0.8.0"`.

## 3. Aceite e Verificação
- Testes unitários (`LinkPreviewParserTest`, `StickerValidationTest`, `GifMetadataParserTest` e suíte completa), `testDebugUnitTest` + `assembleDebug` verdes e publicação automática da Release `v0.8.0` no GitHub Actions.
