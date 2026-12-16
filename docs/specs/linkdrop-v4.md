# Mini-Spec — LinkDrop (v0.4.0)

## 1. Objetivo / Problema
Assistir vídeos, ouvir áudios e visualizar GIFs animados **direto dentro da Galeria do LinkDrop**, sem precisar sair do app.

## 2. Contrato Exato
- **Player de Vídeo (`ExoPlayer` + `PlayerView`):** reprodução automática no modal da Galeria com play/pause, barra de progresso (seek) e alternância de tela cheia.
- **Player de Áudio (`ExoPlayer`):** controles em Compose (play/pause, seek e tempo decorrido/total).
- **GIFs animados (`coil-gif`):** `ImageLoaderFactory` configurado com `ImageDecoderDecoder` (API 28+) e `GifDecoder` (API 26–27).
- **Ciclo de vida:** pausa ao ir para segundo plano (`ON_PAUSE`) e libera `ExoPlayer` ao fechar o modal.
- **Versão:** `versionCode = 6`, `versionName = "0.4.0"`.

## 3. Fora de Escopo (v0.4.0)
- Picture-in-Picture (PiP), reprodução em segundo plano com notificação ou edição/corte.

## 4. Aceite e Verificação
- Testes unitários (`MediaPlayerUiUtilsTest`) + build assinado verde no GitHub Actions publicando a Release `v0.4.0`.