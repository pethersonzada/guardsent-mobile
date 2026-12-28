# Recuperação da antiga branch redesigned-carnival

## Referência preservada

A branch foi excluída, mas seu último commit continua identificável por `f0ce90514f5dd5827ab994628a43728fb671b971`. A comparação com a `main` registrou 9 commits exclusivos na linha histórica antiga, com 489 commits de evolução posteriores na `main` na data desta auditoria.

Comparação: https://github.com/pethersonzada/guardsent-mobile/compare/main...f0ce90514f5dd5827ab994628a43728fb671b971

## Inventário recuperado

- Atualizações internas: `ReleaseClient.kt`, `UpdateController.kt`, `UpdateSecurity.kt`, `UpdateStore.kt` e `UpdateWork.kt` existem na `main` e evoluíram em relação à versão antiga.
- Testes: `ReleaseClientTest.kt` existe e evoluiu; `UpdateSecurityTest.kt` mantém conteúdo idêntico.
- Configuração de instalação: `update_file_paths.xml` mantém conteúdo idêntico.
- Documentação: `docs/etapa-02.1.md` evoluiu; `docs/termux-assinatura-etapa-02-2.md` mantém conteúdo idêntico.
- A comparação histórica também identifica alterações em `MainActivity.kt`, `AndroidManifest.xml`, `app/build.gradle.kts`, `README.md` e workflows de CI/publicação. Esses arquivos exigem comparação semântica antes de qualquer reaplicação.

## Decisão de integração

Não substituir arquivos atuais por versões antigas: isso pode reverter correções de segurança, validação de releases e publicação. As funcionalidades de atualização, configuração e testes já estão representadas na `main`; o trabalho restante é identificar algum comportamento específico que ainda não esteja coberto, com teste de regressão antes de portar.

Esta documentação preserva a referência e o inventário; não afirma que os 9 commits antigos foram reintegrados ou que todas as diferenças funcionais foram auditadas. Não publicar release com base nesta auditoria.

## Comparação funcional dos componentes de atualização (28/12/2026)

Comparação direta do conteúdo no commit antigo `f0ce905` e na `main` após o PR #82:

- **Validação de APK (`UpdateSecurity.kt`)**: ambas as versões verificam origem oficial, SHA-256, identificador de pacote, incremento de `versionCode` e compatibilidade de assinatura. Não foi identificada função exclusiva da versão antiga a recuperar neste componente.
- **Cliente de releases (`ReleaseClient.kt`)**: a implementação atual adiciona seleção de canal de atualização e `Mutex` para serializar downloads. O código antigo consulta apenas o endpoint de última release. Preservar a implementação atual.
- **Controle de instalação (`UpdateController.kt`)**: a implementação atual inclui recuperação de APK previamente baixado, `installJob`, proteção contra operações simultâneas e troca de canal. A versão antiga apaga APKs ao abrir o aplicativo. Não restaurar esse comportamento.
- **Persistência (`UpdateStore.kt`)**: a versão atual mantém seleção de canal, revisão de seleção e operações sincronizadas; a antiga não possui essas proteções. Preservar a versão atual.
- **Trabalho em segundo plano (`UpdateWork.kt`)**: ambas possuem `UpdateWorker` e agendamento de verificações. Não foi identificada funcionalidade exclusiva a portar a partir da comparação das APIs.

### Resultado e limites

Nos cinco componentes acima, **não foi identificada funcionalidade ausente na `main` que justifique restaurar a implementação antiga**. Esta conclusão se refere às interfaces e fluxos inspecionados, não equivale a teste de regressão nem a equivalência semântica de todos os ramos internos.

**Pendente:** comparar em detalhe os fluxos de interface (`MainActivity.kt`), manifesto, configuração Gradle, workflows e documentação; verificar se algum comportamento exclusivo ainda é desejável. Antes de qualquer porte, adicionar testes específicos. Não recuperar workflows antigos de publicação que possam gerar releases fora da política de pré-releases públicas.

## Auditoria adicional de configuração e publicação

- `.github/workflows/android-ci.yml`: a `main` mantém compilação, testes, lint e análise de APK, e adiciona `scripts/test-release-policy.sh`. Não restaurar o workflow antigo.
- `.github/workflows/publish-release.yml`: a `main` acrescenta seleção de canal, validação de versão e histórico, verificação de gates e grupo de concorrência para publicação. A versão antiga tem menos barreiras. Não restaurar.
- `app/build.gradle.kts`: mesmo `applicationId`, `compileSdk` e `targetSdk`; a versão antiga usa valores padrão `versionCode=2` e `versionName=0.2.0`, inferiores aos valores atuais. Não reverter.
- `AndroidManifest.xml`: a `main` possui componentes e permissões adicionais para biometria, monitoramento, launcher e proteção. Restaurar o manifesto antigo removeria funcionalidades atuais.

**Conclusão parcial:** nenhum dos quatro arquivos examinados contém melhoria antiga que justifique substituição integral. A análise da interface `MainActivity.kt` e do histórico detalhado de commits permanece pendente. Esta auditoria não executou testes locais.
