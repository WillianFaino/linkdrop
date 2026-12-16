# Mini-Spec — LinkDrop (v0.6.0)

## 1. Objetivo / Problema
Permitir acumular links em uma fila real enquanto o usuário navega pelas redes sociais (sem sair do vídeo e sem usar Acessibilidade), controlando concorrência, prioridade, pausa global e execução automática no Wi-Fi.

## 2. Contrato Exato
- **Ação rápida (`QuickShareAction`):** `Perguntar no Bottom Sheet` (com botões **Adicionar à fila** e **Baixar agora**), `Baixar imediatamente` e `Só adicionar à fila` (silencioso).
- **Motor de Fila (`DownloadQueueManager` + `QueueScheduler` + Room v3):** status `WAITING` + coluna `priority` (`↑ Priorizar`), limite real de downloads simultâneos (`1..5`), **Iniciar fila**, **Pausar tudo**, **Retentar falhos** e **Somente Wi-Fi** (`NetworkType.UNMETERED`).
- **Bolinha Flutuante Sob Demanda (`FloatingBubbleService`):** apenas `SYSTEM_ALERT_WINDOW`, ligada/desligada manualmente, abre `ClipboardQuickActivity` em 1 toque e fecha no `×`.
- **Versão:** `versionCode = 8`, `versionName = "0.6.0"`.

## 3. Aceite e Verificação
- Testes unitários (`QueueSchedulerTest`) e build assinado verde no GitHub Actions publicando a Release `v0.6.0`.