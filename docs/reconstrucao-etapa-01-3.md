# Etapa 01.3: recuperação e reconstrução

Data: 2026-12-20.

## Evidências de origem

- Repositório remoto antes da alteração: apenas `README.md`, SHA `bff6a54813d208fef7167c433af2e0c982fd37eb`. Seu texto ainda usava o nome antigo Oakmew.
- ZIP `guardsent-mobile-etapa-01-2.zip` identificado na Biblioteca do ChatGPT (70.372 bytes), mas duas tentativas de materializar o conteúdo original foram recusadas pelo sistema de permissões.
- Não foi possível verificar nem incorporar os arquivos Kotlin, recursos, testes ou scripts presentes no ZIP original. A reconstrução NÃO comprova equivalência de código.

## Diferenças conhecidas e desconhecidas

- Conhecida: o README remoto foi atualizado da identidade antiga Oakmew para Guardsent.
- Conhecida: o wrapper binário e os scripts foram obtidos da tag oficial `v8.13.0` do repositório Gradle, e não copiados do ZIP perdido.
- Conhecida: o código Kotlin, a interface de duas telas, o manifesto, os testes, a documentação e o CI foram reconstruídos.
- Desconhecida: equivalência visual, estrutural e funcional com a etapa 01.2, pois não há acesso ao seu conteúdo.
- O aplicativo ainda não inclui biometria, PIN, AccessibilityService, bloqueio de apps ou autoatualização.

## Privacidade

Manifesto sem permissões declaradas; `allowBackup=false`; sem INTERNET, SDK de anúncios, telemetria, backend e serviços de acessibilidade. A validação do manifesto mesclado e das dependências transitivas deve ser confirmada no CI.

## Build

Workflow `.github/workflows/android-ci.yml`: valida wrapper; instala JDK/SDK; executa `--version`, `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `lintDebug`; registra relatórios e envia APK debug como artefato. `assembleRelease` NÃO configura assinatura de produção e pode resultar em APK não assinado.

## Limitações

A validação física no Samsung Galaxy A15 depende da instalação manual do APK no aparelho. Os resultados do workflow, logs e checksums devem ser conferidos na execução correspondente.

## Validação experimental do CI

- Execução inicial `50691415265`: falha no setup-android v3 por busca do pacote obsoleto `tools`.
- Execução `50691512967`: `sdkmanager` não estava no PATH do runner; foi localizado explicitamente dentro do Android SDK.
- Execução `50691564865`: BOM Compose 2026.09.00 resolveu Compose 1.12.1, que exige API 37 e AGP 9.1; incompatível com a fundação API 36/AGP 8.13.2.
- Execução `50691757186`, tentativa 1: Maven Central respondeu HTTP 429 ao resolver Kotlin/Coroutines; tentativa 2 aprovada em build debug, release, teste unitário e Lint.
- O BOM foi fixado em 2025.10.01, Activity Compose em 1.11.0. Kotlin 2.3.20, Gradle 8.13, AGP 8.13.2, Core KTX 1.17.0, SDK 36 foram mantidos.
- Lint inicial aprovado com 0 erros e 7 avisos. Corrigidos posteriormente ícone ausente e regra explícita de extração, para desautorizar backup/transferência. Avisos de versões fixadas são deliberados.
- `app-debug.apk` na execução aprovada tinha 28.010.072 bytes, package `com.guardsent.app`, versionCode `1`, versionName `0.1.0`, minSdk 34, targetSdk 36.
- SHA-256 do APK dessa tentativa: `74216a51d7b14b13453bbb1b0a4f7cb356c4c4a60186fa2b120f0754109393f1`; certificado Debug Android, assinatura v2 verificada.
- Manifesto mesclado continha apenas permissão interna `com.guardsent.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` com proteção `signature`. Nenhum serviço declarado.
- Os testes instrumentados não foram executados: runner sem emulador configurado.
- As mudanças finais em backup/ícone requerem nova execução do CI; resultados anteriores não certificam a revisão subsequente.
