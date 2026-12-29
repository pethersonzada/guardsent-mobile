# Arquitetura da Guardsent

Documento sobre o código desta branch; recursos ainda podem depender de validação física e não estar nas releases públicas.

O projeto usa `minSdk 34` (Android 14) e `targetSdk 36` (Android 16). A instalação em Android 13 ou anterior não é suportada por esta configuração.

## Componentes

- `MainActivity.kt`: interface Jetpack Compose/Material 3, autenticação para gerenciar a Guardsent, seleção de aplicativos, ajustes e atualizações.
- `GuardState.kt`: preferências locais, seleção de pacotes e `GuardMachine`, máquina de estados sincronizada que controla bloqueio, sessão e liberação.
- `UsageGuardService.kt`: serviço em primeiro plano iniciado pelo usuário; observa eventos de uso via `UsageStatsManager` e apresenta janela `TYPE_APPLICATION_OVERLAY`.
- `UnlockActivity.kt`: tela imersiva com `BiometricPrompt` nativo, biometria forte ou credencial do dispositivo. Só libera o pacote se a sessão bloqueada ainda corresponder.
- `updates/`: consulta GitHub Releases, verificação de metadados, download, validação do APK e encaminhamento ao instalador do Android.
- `child/`: sessões temporárias ou ilimitadas, perfis locais, credencial parental e controle de ações autenticadas.
- `GuardHomeActivity.kt`: launcher opcional, com filtragem própria de apps. Não altera launchers de terceiros.
- `GuardsentDeviceAdminReceiver.kt`: administrador opcional ativado pelo diálogo do Android, sem provisionamento Device Owner.

## Fluxo de proteção

1. Usuário concede acesso a estatísticas de uso e sobreposição, seleciona apps e inicia monitoramento.
2. Serviço observa eventos `ACTIVITY_RESUMED` e atualiza `GuardMachine`.
3. Se um pacote protegido entra em primeiro plano, o serviço cobre seu conteúdo com uma sobreposição.
4. O serviço tenta abrir `UnlockActivity`; o Android pode restringir essa abertura automática.
5. A Activity apresenta `BiometricPrompt`. Autenticação válida libera somente a sessão esperada.
6. A Activity tenta devolver o aplicativo protegido ao primeiro plano. Cancelamento mantém a proteção.

## Limites de segurança

- Não é um mecanismo do sistema operacional nem uma garantia contra invasor com controle do aparelho.
- Eventos de uso podem chegar atrasados; sobreposição pode mostrar brevemente barras do app subjacente.
- O Android pode interromper o serviço e limitar abertura de Activities em segundo plano.
- Não há ocultação universal de apps, filtragem de conteúdo adulto ou bloqueio confiável de desinstalação nesta implementação.
- Não há servidor, conta ou telemetria de uso; atualizações exigem rede.
- Não capturamos conteúdo de telas nem recebemos impressões digitais ou a credencial do dispositivo. O PIN parental é inserido no app, verificado localmente e representado por um verificador protegido; não é persistido em texto claro.

## Testes e revisão

Executar `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
Revisar cenários de sessão obsoleta, troca de aplicativo, cancelamento, permissões revogadas e reinício de serviço.
Testes em CI não substituem testes físicos, especialmente no Android 16.

Consulte `docs/ANDROID_16_TEST_PLAN.md`, `docs/UX_ROADMAP_CHECKLIST.md` e issues abertas.
