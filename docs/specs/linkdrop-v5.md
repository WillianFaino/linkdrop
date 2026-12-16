# Mini-Spec — LinkDrop (v0.5.0)

## 1. Objetivo / Problema
Transformar vídeos, GIFs e fotos (da Galeria do LinkDrop ou do celular) em figurinhas prontas para o WhatsApp com edição completa, remoção de fundo opcional por IA, preview realista no chat e gerenciamento de pacotes.

## 2. Contrato Exato
- **Navegação:** 5 abas (`Início`, `Galeria`, `Figurinhas`, `Histórico`, `Ajustes`); `Contas e Cookies` via card no topo de `Ajustes`.
- **Editor de Figurinha:** corte início/fim até 10s, velocidade (`0.5x` a `2x`), enquadramento (`Preencher 1:1` / `Encaixar transparente`), forma (`Quadrado`, `Arredondado`, `Círculo`), texto estilo meme (`Topo`/`Rodapé`) e toggle opcional **Remover fundo (IA)** via ML Kit Subject Segmentation para figurinhas estáticas.
- **Conversão:** WebP `512x512` via FFmpeg + Canvas com compressão adaptativa (`<= 500 KB` animada, `<= 100 KB` estática).
- **Preview WhatsApp:** simulador de conversa Claro/Escuro antes de salvar no pacote.
- **Pacotes + WhatsApp:** múltiplos pacotes (`Animado` ou `Estático`, `3..30` figurinhas) integrados via `StickerPackContentProvider` + `ENABLE_STICKER_PACK`.
- **Versão:** `versionCode = 7`, `versionName = "0.5.0"`.

## 3. Aceite e Verificação
- Testes unitários (`StickerValidationTest`) e build assinado verde no GitHub Actions publicando a Release `v0.5.0`.