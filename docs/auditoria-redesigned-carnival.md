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
