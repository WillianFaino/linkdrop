# Mini-Spec — LinkDrop (v0.7.0)

## 1. Objetivo / Problema
Evitar acúmulo de APKs de ~190 MB na pasta Downloads e eliminar idas ao navegador: o próprio LinkDrop baixa a atualização no cache privado, dispara a instalação nativa e apaga o APK automaticamente ao abrir na versão nova.

## 2. Contrato Exato
- **Permissão:** `android.permission.REQUEST_INSTALL_PACKAGES`.
- **Updater (`ApkUpdater`):** baixa `.apk` em `cacheDir/updates/` via OkHttp com barra de progresso/MB e cancelamento; abre instalador via `FileProvider`.
- **Limpeza automática:** `LinkDropApplication.onCreate()` apaga todos os arquivos em `cacheDir/updates/` automaticamente ao abrir o app.
- **Versão:** `versionCode = 9`, `versionName = "0.7.0"`.

## 3. Aceite e Verificação
- Testes unitários (`ApkUpdaterUtilsTest`) e build assinado verde no GitHub Actions publicando a Release `v0.7.0`.