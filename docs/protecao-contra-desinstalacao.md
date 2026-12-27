# Proteção contra desinstalação

## Modelo de segurança

O Guardsent oferece um administrador do dispositivo **opcional**, ativado exclusivamente pela tela oficial do Android. A ativação exige confirmação explícita da pessoa que administra o aparelho. O aplicativo não tenta ocultar sua presença, desabilitar o Play Protect nem recuperar privilégios sem consentimento.

### Aparelho pessoal

O `GuardsentDeviceAdminReceiver` solicita apenas o registro de administrador, sem políticas administrativas adicionais no XML. Quando ativo, a remoção normalmente exige desativar o administrador nas configurações do sistema. Isso **não garante** que a criança não consiga remover o aplicativo. O Android e o proprietário do aparelho mantêm o controle final.

O histórico local registra `previously_enabled` e `disabled_since_activation`. O receptor atualiza esses valores ao receber eventos de ativação/desativação; a interface também reconcilia o estado real por `DevicePolicyManager.isAdminActive()`. A perda é exibida na tela do Modo criança. O aviso é local, não equivale a uma notificação remota e não sobrevive à desinstalação ou limpeza dos dados do aplicativo.

### Dispositivo gerenciado

O modo Device Owner **não está implementado** neste PR. Uma futura implementação exigirá provisionamento oficial do Android, indicação clara do responsável e testes em dispositivos gerenciados. Somente nesse cenário devem ser consideradas políticas como `setUninstallBlocked`, sujeitas às restrições da versão do Android. Não solicitar ou tentar obter Device Owner em aparelhos pessoais já configurados por meios não oficiais.

## Verificações antes de integrar

- Compilação, testes unitários e instrumentados no Android 16 aprovados.
- Ativação e desativação voluntárias do administrador em aparelho real.
- Remoção do aplicativo após desativação do administrador, sem bloquear a recuperação do aparelho.
- Reinicialização do aplicativo após desativação e persistência do aviso.
- Verificação manual em Android 14, 15 e 16, incluindo diferenças entre fabricantes.
- Confirmar que o Play Protect e as configurações de segurança continuam acessíveis.

## Limitações conhecidas

- Sem bloqueio absoluto da desinstalação em aparelhos pessoais.
- Sem prevenção de limpeza de dados, restauração de fábrica ou remoção por proprietário com acesso às configurações.
- Sem alerta remoto garantido após interrupção, limpeza ou remoção.
- O teste automatizado do receptor verifica o estado local; não substitui a confirmação manual do fluxo de consentimento do Android.
