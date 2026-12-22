# Guardsent

Aplicativo Android nativo de código aberto para proteção experimental de aplicativos.

## Estado atual

Versão configurada na branch `main`: **0.3.0** (`versionCode 5`). Última release pública confirmada: **v0.2.2** (`versionCode 4`). Pacote `com.guardsent.app`, Kotlin, Jetpack Compose, Material 3, Android API 34–36.

A branch `main` agora contém um protótipo alternativo sem AccessibilityService: detecta aplicativos por eventos de uso (`UsageStatsManager`) e exibe uma sobreposição (`TYPE_APPLICATION_OVERLAY`) a partir de um serviço em primeiro plano iniciado pelo usuário. Exige autorização manual de acesso ao uso e sobreposição. A seleção de aplicativos permanece salva localmente. A liberação para testes **não autentica o usuário**. O monitoramento pode atrasar, parar ou ser restringido pelo Android; não trate este protótipo como uma barreira de segurança.

Não há backend, cadastro, anúncios ou telemetria. A rede é utilizada pelo mecanismo de atualização.

## Canal de atualizações

O canal está implementado no aplicativo, em **Atualizações**, usando as versões estáveis publicadas em [GitHub Releases](https://github.com/pethersonzada/guardsent-mobile/releases). Inclui:

- Verificação ao abrir o aplicativo e verificações periódicas opcionais (diárias ou semanais), via WorkManager.
- Consulta à release estável, exibição das novidades, download com progresso e cancelamento.
- Verificação da origem HTTPS, do SHA-256, do pacote, da versão e da compatibilidade do certificado de assinatura.
- Instalação iniciada somente por ação do usuário, com confirmação do instalador do Android.

**Disponibilidade:** o canal só oferece APKs quando existir uma release publicada. A última release pública confirmada é a [`v0.2.2`](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.2.2). A arquitetura de monitoramento por uso da `main` ainda não foi publicada nem validada no Galaxy A15. O aplicativo não instala atualizações silenciosamente.

**Atenção:** APKs de debug ou assinados com outra chave não recebem atualização por cima da versão oficial. A primeira instalação oficial e as versões posteriores precisam usar o mesmo certificado.

## Build e distribuição

Requisitos: JDK 17, Android SDK 36 e Build Tools 36.0.0. Gradle wrapper 8.13 versionado.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

O CI compila e executa testes. A publicação assinada ocorre exclusivamente pelo workflow manual [Publicar release assinada](https://github.com/pethersonzada/guardsent-mobile/actions/workflows/publish-release.yml), com confirmação `PUBLICAR` na branch `main`. Não execute novamente o workflow de inicialização da chave. Consulte [docs/etapa-02.1.md](docs/etapa-02.1.md) e [docs/assinatura-sem-termux.md](docs/assinatura-sem-termux.md).

## Recuperação do projeto

A fundação foi reconstruída a partir dos requisitos conhecidos porque o ZIP anterior não estava disponível como bytes. Não há equivalência de código comprovada com a versão anterior. Consulte [docs/reconstrucao-etapa-01-3.md](docs/reconstrucao-etapa-01-3.md).

Licença MIT.
