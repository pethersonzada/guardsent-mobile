# Guardsent

Aplicativo Android nativo de código aberto para proteção de aplicativos. Fundação técnica (etapa 01), sem implementação de bloqueio ou autenticação.

## Estado

Versão 0.1.0 (versionCode 1), package `com.guardsent.app`, Kotlin, Jetpack Compose, Material 3, Android API 34–36. Aplicativo offline, sem backend, cadastro, anúncios, telemetria ou permissão de rede.

**Recuperação:** o ZIP da etapa 01.2 foi identificado na Biblioteca do ChatGPT, porém não pôde ser recuperado como bytes no ambiente de execução. O repositório remoto continha apenas um README. A fundação foi reconstruída a partir dos requisitos conhecidos. Não há equivalência de código comprovada com 01.2. Ver `docs/reconstrucao-etapa-01-3.md`.

## Build e CI

```sh
./gradlew --version
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug
```

Android SDK 36, Build Tools 36.0.0 e JDK 17. O wrapper oficial Gradle 8.13 está versionado. No GitHub Actions, abra **Actions → Android CI → Run workflow** ou consulte as execuções disparadas por push. O APK debug é entregue no artefato `guardsent-debug-apk`, sem release no GitHub.

## Escopo

O aplicativo atual exibe uma interface introdutória e telas de informações. AccessibilityService, autenticação biométrica, PIN, bloqueio efetivo e atualização interna **não estão implementados**. Nenhuma chave de assinatura de produção é configurada.

Licença MIT.