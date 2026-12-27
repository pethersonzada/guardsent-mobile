# Estudo: proteção em dispositivo gerenciado

Relacionado à issue #46. Este documento descreve uma possibilidade futura; o Guardsent ainda não provisiona dispositivos nem aplica políticas de Device Owner.

## Escopo

O administrador opcional da proteção atual não transforma o app em Device Owner. A proteção para dispositivos gerenciados deve ser uma função separada, disponível apenas quando o Android confirmar `DevicePolicyManager.isDeviceOwnerApp(packageName)`. Um perfil de trabalho em aparelho pessoal tem alcance diferente de um dispositivo totalmente gerenciado e não deve ser apresentado como proteção de todo o telefone.

O provisionamento de Device Owner normalmente ocorre na configuração inicial de um dispositivo novo ou após restauração de fábrica. A restauração pode apagar dados; não iniciar esse processo automaticamente nem sugeri-lo sem explicar as consequências e obter consentimento. A disponibilidade depende do fabricante, das versões Android e do método de gerenciamento. O Guardsent não deve bloquear Play Protect, configurações de segurança ou recuperação.

## Compatibilidade e política proposta

- Android 14, 15 e 16: exigir testes separados em imagens e aparelhos compatíveis; nenhuma versão está homologada para este projeto.
- Android 12 ou posterior: um controlador de políticas próprio precisa atender aos fluxos oficiais de seleção de modo e conformidade, incluindo `ACTION_GET_PROVISIONING_MODE` e `ACTION_ADMIN_POLICY_COMPLIANCE`. A existência do receptor de administrador atual não é suficiente.
- Confirmar o estado de proprietário antes de exibir opções exclusivas e novamente antes de cada alteração. Consultar `isUninstallBlocked` para refletir o estado real. `setUninstallBlocked` deve ser considerado somente para o próprio pacote, após confirmação explícita, e sua aplicação ou remoção deve ser verificada. Tratar exceções e conflitos de política sem afirmar que a proteção foi aplicada.
- Explicar ao proprietário que o mecanismo depende do gerenciamento ativo e das políticas do sistema. Não prometer proteção absoluta ou persistência após restauração.

## Recuperação e testes antes de disponibilizar

1. Projetar uma opção autenticada de desativação e desprovisionamento, com instruções de recuperação e consequências verificadas por versão e fabricante. Não presumir que remover o gerenciamento preserve todos os dados.
2. Usar exclusivamente emulador ou aparelho de laboratório preparado para teste, com dados descartáveis e autorização para o procedimento. Registrar método oficial, versão, imagem e estado inicial.
3. Verificar elegibilidade, ativação voluntária, bloqueio efetivo, atualização do aplicativo, reinício, remoção autenticada, cancelamento, falhas de API e recuperação. Confirmar também que o recurso não aparece em aparelho pessoal comum.
4. Revisar privacidade, distribuição e política da loja antes de disponibilizar. A implementação e qualquer provisionamento real permanecem sujeitos às restrições da issue #46.

## Fontes oficiais

- [Provisionamento de dispositivos e requisitos de propriedade](https://developers.google.com/android/work/play/emm-api/prov-devices)
- [Mudanças de provisionamento no Android 12](https://developer.android.com/work/versions/android-12)
- [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager)
- [Remoção do gerenciamento de dispositivos](https://developers.google.com/android/management/deprovision-device)
