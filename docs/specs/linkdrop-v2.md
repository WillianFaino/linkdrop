# Mini-Spec — LinkDrop (v0.2.0)

## 1. Objetivo / Problema
Tornar o fluxo por *copiar link* tão rápido quanto o *Compartilhar* (sem depender de acessibilidade em segundo plano) e dar identidade visual própria (**Obsidian Mint**) ao aplicativo e ao ícone no launcher.

## 2. Contrato Exato
- **Quick Settings Tile (`LinkDropTileService`):** atalho na barra de notificações do Android que abre `ClipboardQuickActivity` em primeiro plano, lê o link da área de transferência após `onWindowFocusChanged(true)` e exibe o `QuickDownloadSheet` (ou enfileira direto se *download imediato* estiver ativo).
- **Auto-detecção do Clipboard no `HomeScreen`:** ao retomar a tela (`ON_RESUME`), lê a área de transferência usando `ClipboardLinkTracker` (deduplicado na sessão), exibindo banner *"Link detectado na área de transferência"* com botão *"Baixar agora"* e opção nas configurações para abrir o Bottom Sheet automaticamente.
- **Identidade Visual Obsidian Mint:** ícone adaptativo próprio (`ic_launcher`, `ic_launcher_round`, camada `monochrome` para Android 13+ e `ic_tile_linkdrop`), paleta grafite fosco (`#0E1113` / `#14181C`) com acento verde-menta (`#10B981` / `#34D399`), badges coloridos por plataforma e toggle opcional para *Material You (cores dinâmicas)*.

## 3. Fora de Escopo (v0.2.0)
- Monitoramento silencioso de clipboard em segundo plano via Serviço de Acessibilidade.
- Mudanças no motor `yt-dlp`/FFmpeg ou nos extratores nativos.

## 4. Aceite e Verificação
- Testes unitários (`gradle testDebugUnitTest`) incluindo `ClipboardLinkTrackerTest`.
- Build `assembleDebug` verde no GitHub Actions gerando o APK da v0.2.0.