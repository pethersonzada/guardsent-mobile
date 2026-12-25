# Ocultação no launcher opcional

O Android oferece a função HOME, concedida pelo próprio usuário ao escolher seu aplicativo de tela inicial. A Guardsent Home é um launcher opcional e independente da proteção por biometria. A implementação é original e não altera componentes de outros aplicativos.

## Como funciona

1. Abra a Guardsent e autentique-se.
2. Acesse Bloquear > Ocultar ou Ajustes > Ocultar aplicativos.
3. Selecione os aplicativos e salve. A seleção é local e separada da lista de bloqueio.
4. Use Escolher tela inicial e confirme a Guardsent como launcher no diálogo do Android.
5. Use a tela inicial para abrir aplicativos visíveis. A busca também exclui os ocultos.
6. Para restaurar ícones, desmarque e salve ou use Mostrar todos. Para retornar ao launcher anterior, use Trocar tela inicial.

Não é necessário root, administrador de dispositivo, acesso de acessibilidade nem desativar pacotes. A Guardsent, as configurações, os aplicativos HOME e os componentes de emergência e telefonia preservados pela política de recuperação não podem ser ocultados.

## Limites

- Somente ícones da Guardsent Home são ocultados. Não há ocultação do sistema, aplicativos recentes, notificações, configurações, outros launchers, links ou aplicativos de terceiros.
- O launcher inicial é uma grade com pesquisa dos aplicativos acessíveis no perfil atual. Não é um substituto completo de launchers de fabricantes: widgets, atalhos fixados, múltiplos perfis e Private Space não foram implementados.
- A escolha do launcher é voluntária e reversível pelo Android. A funcionalidade não protege contra alguém que possa trocar o launcher ou acessar Configurações.
- Ocultar não equivale a bloquear. Se o aplicativo também precisa de autenticação, selecione-o no catálogo Bloquear e mantenha o monitoramento ativo. O serviço reconhece o novo launcher como retorno à tela inicial para invalidar a sessão anterior.

## Validação antes de publicar

- Android 16/Motorola e Samsung: ativação e reversão pelo seletor oficial de HOME, inclusive após reiniciar.
- Ocultar e restaurar apps; pesquisa sem resultados ocultos; instalação e remoção de apps; seleção persistente.
- Acessibilidade; fonte ampliada; abertura de Telefone, Configurações e Guardsent; launcher alternativo.
- Com monitoramento ativo: abrir aplicativo protegido, autenticar, voltar à Guardsent Home, reabrir e confirmar nova autenticação.
- Sem monitoramento: confirmar que ocultação continua funcionando somente no launcher escolhido.
- Confirmar que outros launchers continuam mostrando os apps e que nenhum pacote teve seus dados ou componentes alterados.

Referências oficiais: [RoleManager](https://developer.android.com/reference/android/app/role/RoleManager#ROLE_HOME), [RoleManagerCompat](https://developer.android.com/reference/androidx/core/role/RoleManagerCompat#ROLE_HOME()).

Issues #15 e #24. Protótipo candidato, ainda sem homologação em dispositivo físico.
