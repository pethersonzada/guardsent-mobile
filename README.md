# Guardsent

Aplicativo Android nativo de código aberto para proteção de aplicativos. Fundação técnica (etapa 01), sem implementação de bloqueio ou autenticação.

## Estado

Versão 0.2.0 (versionCode 2), package `com.guardsent.app`, Kotlin, Jetpack Compose, Material 3, Android API 34–36. A etapa 02.1 adiciona verificação e download de atualizações pela API pública do GitHub Releases. O bloqueio e o serviço de acessibilidade permanecem offline; não há backend, cadastro, anúncios ou telemetria.

**Recuperação:** o ZIP da etapa 01.2 foi identificado na Biblioteca do ChatGPT, porém não pôde ser recuperado como bytes no ambiente de execução. O repositório remoto continha apenas um README. A fundação foi reconstruída a partir dos requisitos conhecidos. Não há equivalência de código comprovada com 01.2. Ver `docs/reconstrucao-etapa-01-3.md`.

## Build, CI e distribuição

```sh
./gradlew --version
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :app:lintDebug
```

Android SDK 36, Build Tools 36.0.0 e JDK 17. O wrapper oficial Gradle 8.13 está versionado. O CI existente continua produzindo APK debug e relatórios. A publicação assinada está no workflow manual **Publish signed Android release** e depende dos quatro Secrets de assinatura. Consulte [docs/etapa-02.1.md](docs/etapa-02.1.md) antes de configurar credenciais ou publicar.

## Escopo

O AccessibilityService e o overlay da etapa 02 são experimentais, não uma barreira de segurança. A assinatura de distribuição não está configurada até que o proprietário crie e armazene a chave persistente nos GitHub Actions Secrets.

Licença MIT.
