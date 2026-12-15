# Mini-Spec — LinkDrop (v0.3.0)

## 1. Objetivo / Problema
Separar a fila de downloads ativos do **Histórico completo** (busca, filtros e re-download) e oferecer uma **Galeria built-in** com miniaturas para visualizar, abrir, compartilhar e excluir mídias baixadas sem sair do app.

## 2. Contrato Exato
- **Navegação:** 5 abas (`Início`, `Galeria`, `Histórico`, `Contas`, `Ajustes`).
- **Histórico (`HistoryScreen`):** busca por título/URL, filtros por status (`Todos`, `Concluídos`, `Falhos`) e por plataforma, e ações por item (`Copiar link`, `Baixar novamente`, `Abrir mídia`, `Remover`).
- **Galeria Built-in (`GalleryScreen`):** grade com miniaturas reais, filtros por tipo (`Todos`, `Vídeos`, `GIFs`, `Imagens`, `Áudios`), e visualizador rápido com `Compartilhar` (`ACTION_SEND`), `Abrir` (`ACTION_VIEW`) e `Excluir` (com confirmação, removendo do `MediaStore`).
- **Versão:** `versionCode = 5`, `versionName = "0.3.0"`.

## 3. Fora de Escopo (v0.3.0)
- Player de vídeo embutido customizado (Media3/ExoPlayer) ou seleção múltipla em lote.

## 4. Aceite e Verificação
- Testes unitários (`HistoryFilterTest`, `GalleryItemMapperTest`) e build assinado verde no GitHub Actions gerando a Release `v0.3.0`.