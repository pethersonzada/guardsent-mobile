# Guardsent

[English](README.en.md)

**Proteção de aplicativos Android com autenticação nativa, código aberto e foco em privacidade.**

A Guardsent permite escolher aplicativos que exigirão biometria forte ou credencial do dispositivo antes de continuar. Desenvolvida em Kotlin e Jetpack Compose, com interface em português brasileiro.

> **Estado do projeto:** [v0.3.14](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.3.14) é a última release estável publicada; [v0.3.15-beta.1](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.3.15-beta.1) é experimental. O código desta branch pode conter alterações ainda não publicadas. A proteção depende das restrições do Android e não garante proteção contra furto.

## Recursos nesta branch

- Seleção de apps protegidos e monitoramento iniciado pelo usuário.
- Bloqueio com sobreposição e autenticação via BiometricPrompt nativo (biometria forte ou PIN/senha/padrão do dispositivo).
- Proteção de acesso à própria Guardsent.
- Tema claro, escuro ou conforme o sistema; interface Compose/Material 3.
- Atualizações via GitHub Releases, com download, verificação de integridade e assinatura, e confirmação do instalador Android.
- Diagnóstico de tela imersiva e testes automatizados da máquina de estados.
- Modo criança com sessões temporárias ou sem limite, perfis salvos, edição autenticada de apps permitidos e PIN parental próprio, sujeito às limitações do monitoramento e da Guardsent Home opcional.
- Perfis locais para pré-configurar regras e administrador Android opcional, cuja ativação é confirmada pelo responsável. A remoção continua possível após desativar o administrador.

As alterações de perfis e proteção administrativa desta branch aguardam validação em dispositivos físicos e publicação. As releases podem ter recursos e comportamentos diferentes.

**Limitações:** a ocultação implementada se aplica à Guardsent Home, quando escolhida como launcher; não oculta apps universalmente em launchers de terceiros. Configurações do Android pode ser ocultado da grade e da busca da Guardsent Home sem bloquear as rotas de acesso do sistema. Filtragem de conteúdo adulto e Device Owner estão em estudo.

## Instalar e atualizar

Baixe somente o APK assinado da [página oficial de releases](https://github.com/pethersonzada/guardsent-mobile/releases). Depois, use **Ajustes → Atualizações** dentro do aplicativo. A instalação exige confirmação do Android; erros HTTP 403 de consulta estão em investigação ([issue #17](https://github.com/pethersonzada/guardsent-mobile/issues/17)).

Para monitorar apps, conceda manualmente acesso ao uso e permissão para exibir sobre outros aplicativos. Em certos aparelhos, o Android restringe execução em segundo plano. O serviço pode ser interrompido, e o prompt automático pode falhar em alguns modelos.

Esta branch exige Android 14 ou superior (`minSdk 34`) e tem como alvo Android 16 (`targetSdk 36`). Esses requisitos de compilação não indicam homologação em todos os aparelhos ou versões.

## Como funciona

A Guardsent observa eventos de primeiro plano por `UsageStatsManager` e exibe `TYPE_APPLICATION_OVERLAY` quando detecta um app selecionado. `UnlockActivity` delega a autenticação do dispositivo ao Android e só libera a sessão correspondente. A biometria e a credencial do dispositivo não são recebidas pelo aplicativo. O modo criança usa um PIN parental independente: a entrada é processada localmente e o aplicativo guarda um verificador protegido, não o PIN em texto claro no armazenamento persistente. Não usa conta, backend, anúncios ou telemetria; a rede é usada para atualizações.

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
- [Compatibilidade e validação](docs/COMPATIBILIDADE.md)
- [Modo criança](docs/CHILD_SESSION.md)
- [Proteção contra desinstalação](docs/protecao-contra-desinstalacao.md)
- [Análise de concorrentes e lacunas](docs/COMPETITIVE_ANALYSIS.md)
- [Checklist de UX](docs/UX_ROADMAP_CHECKLIST.md)
- [Issues e roadmap](https://github.com/pethersonzada/guardsent-mobile/issues)

Bugs, propostas de interface, testes em aparelhos e pull requests são bem-vindos. Inclua versão do Android, modelo do aparelho, passos para reproduzir e logs sem dados pessoais.

## Licença

[MIT](LICENSE).

Os recursos descritos refletem o código em desenvolvimento; consulte a versão instalada e as notas de cada release para saber o que já foi publicado.


## Publicação e distribuição (procedimento operacional)

**Canal oficial:** GitHub Releases público, exclusivamente **pré-releases experimentais** nesta fase. Não habilitar o canal estável sem aprovação específica. A publicação não ocorre por push ou merge.

1. Abra [Actions > Publicar Android](https://github.com/pethersonzada/guardsent-mobile/actions/workflows/publish-release.yml) na branch `main` e escolha **Run workflow**.
2. Preencha `confirmation=PUBLICAR`, `channel=experimental`, `version_name` (ex.: `0.3.15-beta.3`) e `version_code` inteiro maior que o de todas as versões anteriores. Informe também `approved_sha` (SHA completo da revisão aprovada). Verifique que o código candidato está aprovado antes de iniciar: este acionamento **publica** se as verificações passarem.
3. Configure previamente os segredos `GUARDSENT_ANDROID_KEYSTORE_BASE64`, `GUARDSENT_ANDROID_KEYSTORE_PASSWORD`, `GUARDSENT_ANDROID_KEY_ALIAS`, `GUARDSENT_ANDROID_KEY_PASSWORD` e `GUARDSENT_RELEASE_TOKEN`. O token deve pertencer a `pethersonzada`. Não copiar chaves entre projetos nem imprimir segredos.
4. O workflow valida contexto e histórico, executa testes e lint, compila e assina o APK, confere pacote/certificado, gera SHA-256, changelog e metadados, publica a pré-release e baixa os arquivos para confirmar integridade.
5. Confirme na aba [Releases](https://github.com/pethersonzada/guardsent-mobile/releases) que a tag `v<version_name>` é inédita, está marcada **Pre-release**, contém APK, checksum e metadados. Instale em aparelho de teste e confira atualização sobre a versão anterior sem trocar a assinatura.

**Falhas:** consulte o job e seus logs sem divulgar segredos. Corrija a causa e execute novamente somente após verificar se a tag/release já foi criada. Nunca sobrescreva tag, reaproveite `versionCode`, substitua o certificado de produção ou faça force-push. Caso uma publicação parcial exista, interrompa a operação e avalie a recuperação manual antes de criar nova versão. Não há rollback automático de APK instalado.

**Política compartilhada:** alterações em workflows passam por PR e validação; CI não faz commits; artefatos de teste não equivalem a releases. O autor e committer de qualquer commit devem ser conferidos como `pethersonzada`.


### Backup da assinatura e recuperação

O cofre privado deve guardar o keystore Guardsent original, alias, senhas e SHA-256 do certificado. O procedimento antigo de bootstrap em `docs/assinatura-sem-termux.md` é histórico; não reexecutar nem substituir os secrets atuais para recuperar uma chave. O artifact antigo de backup expira; confirmar sua disponibilidade e restaurabilidade antes de revogar qualquer credencial. O token `GUARDSENT_RELEASE_TOKEN` é reemitível pelo proprietário; guardar em gerenciador de senhas e cadastrar somente pelo GitHub. Não enviar credenciais para logs, repositórios ou tickets. Usar `keytool -list -v` e confrontar com `apksigner verify --print-certs` de APK oficial.

Comando único (publicação real): `gh workflow run publish-release.yml --ref main -f confirmation=PUBLICAR -f channel=experimental -f version_name=<versao> -f version_code=<codigo> -f approved_sha=<sha-completo>`. Preencher os marcadores, validar o gate e respeitar a política de pré-releases.

## Credenciais e continuidade de publicação

Consulte [o procedimento de credenciais e recuperação](docs/credenciais-e-publicacao.md) e [AGENTS.md](AGENTS.md) antes de publicar ou migrar nomes de Secrets/Variables. Referências legadas permanecem compatíveis durante a transição. Nenhuma troca de chave ou remoção de credenciais faz parte da padronização de nomes.
