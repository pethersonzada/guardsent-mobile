# Guardsent

**Proteção de aplicativos Android com autenticação nativa, código aberto e foco em privacidade.**

A Guardsent permite escolher aplicativos que exigirão biometria forte ou credencial do dispositivo antes de continuar. Desenvolvida em Kotlin e Jetpack Compose, com interface em português brasileiro.

> **Estado do projeto:** versão pública mais recente confirmada: [v0.3.11](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.3.11). Desenvolvimento ativo. A proteção é experimental e está sujeita às restrições do Android; não substitui os controles de segurança do sistema nem garante proteção contra furto.

## O que funciona hoje

- Seleção de apps protegidos e monitoramento iniciado pelo usuário.
- Bloqueio com sobreposição e autenticação via BiometricPrompt nativo (biometria forte ou PIN/senha/padrão do dispositivo).
- Proteção de acesso à própria Guardsent.
- Tema claro, escuro ou conforme o sistema; interface Compose/Material 3.
- Atualizações via GitHub Releases, com download, verificação de integridade e assinatura, e confirmação do instalador Android.
- Diagnóstico de tela imersiva e testes automatizados da máquina de estados.

**Em desenvolvimento:** refinamento de UX, botão Salvar para seleção, Início com lista compacta, melhor compatibilidade com sensores biométricos e atualização contextual.

**Em estudo, ainda indisponível:** ocultação de apps do launcher, modo criança, filtro de conteúdo adulto e anti-desinstalação. Android não permite ocultar outros aplicativos universalmente sem recursos especiais.

## Instalar e atualizar

Baixe somente o APK assinado da [página oficial de releases](https://github.com/pethersonzada/guardsent-mobile/releases). Depois, use **Ajustes → Atualizações** dentro do aplicativo. A instalação exige confirmação do Android; erros HTTP 403 de consulta estão em investigação ([issue #17](https://github.com/pethersonzada/guardsent-mobile/issues/17)).

Para monitorar apps, conceda manualmente acesso ao uso e permissão para exibir sobre outros aplicativos. Em certos aparelhos, o Android restringe execução em segundo plano. O serviço pode ser interrompido, e o prompt automático pode falhar em alguns modelos.

## Como funciona

A Guardsent observa eventos de primeiro plano por `UsageStatsManager` e exibe `TYPE_APPLICATION_OVERLAY` quando detecta um app selecionado. `UnlockActivity` delega a autenticação ao Android e só libera a sessão de bloqueio correspondente. Não armazena biometria nem PIN. Não usa conta, backend, anúncios ou telemetria; a rede é usada para atualizações.

Detalhes: [Arquitetura](docs/ARCHITECTURE.md) e [plano de testes Android 16](docs/ANDROID_16_TEST_PLAN.md).

## Desenvolver

Requisitos: **JDK 17**, **Android SDK 36**, Gradle wrapper versionado.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

CI executa verificações automatizadas. A release assinada usa [workflow manual](https://github.com/pethersonzada/guardsent-mobile/actions/workflows/publish-release.yml) com confirmação `PUBLICAR`; nunca exponha as chaves de assinatura.

## Documentação e comunidade

- [Perguntas frequentes](docs/FAQ.md)
- [Como contribuir](CONTRIBUTING.md)
- [Política de segurança](SECURITY.md)
- [Arquitetura](docs/ARCHITECTURE.md)
- [Análise de concorrentes e lacunas](docs/COMPETITIVE_ANALYSIS.md)
- [Checklist de UX](docs/UX_ROADMAP_CHECKLIST.md)
- [Issues e roadmap](https://github.com/pethersonzada/guardsent-mobile/issues)

Bugs, propostas de interface, testes em aparelhos e pull requests são bem-vindos. Inclua versão do Android, modelo do aparelho, passos para reproduzir e logs sem dados pessoais.

## Licença

[MIT](LICENSE).
