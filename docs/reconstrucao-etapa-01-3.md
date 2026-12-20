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
