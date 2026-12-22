# Instalação e atualização no Galaxy A15

## Versões

- Release pública confirmada: [v0.2.0](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.2.0), assinada, versionCode 2.
- Branch main: v0.2.1, versionCode 3, ainda sem release publicada na data desta atualização.
- O APK da v0.2.0 não inclui todas as correções posteriores da main.

## Primeira instalação

1. Abrir a página da release pública no navegador do Galaxy A15.
2. Baixar `guardsent-v0.2.0.apk` da página oficial. Não utilizar APKs de terceiros.
3. Autorizar a instalação pelo navegador ou gerenciador de arquivos apenas quando o Android solicitar.
4. Conferir que o aplicativo instalado é Guardsent e abrir o aplicativo.
5. Habilitar manualmente o serviço de acessibilidade e seguir o roteiro [Validação no Galaxy A15](validacao-galaxy-a15.md).

## Atualização para 0.2.1 após publicação

1. Confirmar que a [release v0.2.1](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.2.1) foi efetivamente publicada antes de tentar baixar.
2. No Guardsent, abrir **Atualizações** e verificar a nova versão; alternativamente baixar o APK pela página oficial da release.
3. Aceitar a instalação no Android. A atualização preserva dados somente quando pacote e assinatura correspondem e o código da versão aumenta.
4. Confirmar a versão instalada e repetir os testes de acessibilidade, persistência e reconexão.

## Cuidados

Não desinstalar a versão anterior apenas para atualizar: a desinstalação apaga a seleção persistida. APKs debug com assinatura diferente não podem atualizar a instalação oficial. O bloqueio continua experimental e permite liberação sem autenticação. Não usar para proteger dados sensíveis.
