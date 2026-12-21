# Guardsent — Etapa 02 (prova de conceito)

## Mecanismo

- Serviço `GuardAccessibilityService`: único evento `TYPE_WINDOW_STATE_CHANGED`, `event.packageName` apenas; `canRetrieveWindowContent=false`, sem `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`, sem `getRootInActiveWindow()`, sem leitura de nós/texto/gestos.
- `GuardMachine`: state machine determinística de foreground, bloqueado e liberação, removendo transições duplicadas. Não é proteção contra adversário.
- `GuardState`: seleção somente em memória do processo, perdida em reinicialização do processo.
- Overlay `TYPE_ACCESSIBILITY_OVERLAY` criado pelo `WindowManager` do serviço, com botões para Home (GLOBAL_ACTION_HOME) e liberação experimental sem credenciais. Evita Activity launch em segundo plano; não precisa de `SYSTEM_ALERT_WINDOW`.
- Lista de apps com `MAIN` + `LAUNCHER` permitidos por `<queries>`. Exclusão de System UI, Settings, launchers, permission controller e Guardsent; outros componentes OEM essenciais podem exigir exclusões adicionais em teste físico.

## Limitações importantes

1. É possível que o aplicativo protegido apareça brevemente antes do overlay, ou que eventos sejam perdidos/atrasados. Não é barreira de segurança robusta nem autenticação. Testar no One UI do Galaxy A15.
2. A liberação de teste é intencionalmente irrestrita e expira quando o detector recebe evento de outra aplicação. Eventos auxiliares do próprio app ou diálogos do sistema podem afetar esta heurística.
3. O serviço pode ser pausado pelo Android e/ou desativado pelo usuário a qualquer momento. Não usa persistência, polling, telemetria nem internet. Serviço necessita consentimento explícito nas Configurações do Android.
4. Não ativa automaticamente o serviço, não bloqueia sistemas, não usa biometria/PIN/Device Admin e não tenta impedir desinstalação.
5. O retorno Home usa ação global do AccessibilityService. Se for impedido pela versão da One UI, o usuário poderá usar navegação do sistema ou desativar o serviço.
6. Compilação no CI não comprova funcionamento real do overlay sobre apps de terceiros.

## Segurança e permissões

`android.permission.BIND_ACCESSIBILITY_SERVICE` é uma permissão de vínculo exigida pelo Android no serviço (concedida ao sistema), **não** um `uses-permission` solicitado ao usuário. `queries` não é uma permissão. Não adicionar `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `INTERNET` ou `PACKAGE_USAGE_STATS`. O Gradle AndroidX pode mesclar permissão interna signature `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; registrar o manifesto mesclado em CI.

## Fontes oficiais

- https://developer.android.com/guide/topics/ui/accessibility/views/service
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo
- https://developer.android.com/guide/components/activities/background-starts
- https://developer.android.com/training/package-visibility/declaring

## Roteiro de validação física no Galaxy A15

1. Instalar APK debug da execução aprovada; se Android retornar conflito de assinatura, desinstalar versão anterior de `com.guardsent.app` após confirmar ausência de dados que queira preservar (a seleção experimental não é persistente).
2. Abrir Guardsent; confirmar indicador **desativado**. Escolher um app não essencial, por exemplo app de demonstração. Ir em Acessibilidade → Aplicativos instalados → Guardsent e habilitar conscientemente.
3. Voltar ao Guardsent e confirmar **ativo e conectado**. Testar app protegido: overlay escuro deve aparecer. Verificar nenhuma leitura de conteúdo ou solicitações adicionais.
4. Apertar voltar à tela inicial. Abrir novamente app protegido, liberar para teste, entrar e sair para app desprotegido, voltar ao protegido: deve bloquear de novo.
5. Testar transições rápidas, Recents, retorno após tela apagada, split screen e interrupção do serviço. Registrar falhas, atrasos e se o app protegido ficou visível.
6. Desabilitar serviço nas configurações; abrir app selecionado e confirmar ausência de overlay. Confirmar acesso contínuo ao launcher, System UI e Configurações.
7. Registrar versão do Android e One UI, build do APK, sucesso/falhas, screenshots e eventuais crashes. Não declarar conclusão física sem essa evidência.

## Critério de conclusão

Requer CI aprovado, APK assinado em debug, inspeção do manifesto e verificação física na Samsung One UI. Etapa 03 (biometria e sessões definitivas) não faz parte desta entrega.
