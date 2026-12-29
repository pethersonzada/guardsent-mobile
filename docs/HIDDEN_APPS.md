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
- A Guardsent Home usa o papel de parede atual do sistema, sem ler ou copiar a imagem. A troca iniciada no launcher exige biometria ou credencial do Android; em uma sessão infantil, exige PIN parental e não encerra a sessão. A escolha do launcher continua reversível pelos Ajustes do Android. A perda do papel de launcher padrão é indicada na interface, mas o app não pode impedir a mudança externa.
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

## Decisão de arquitetura para ocultação fora da Guardsent Home (issue #33)

**Requisito do usuário:** selecionar um aplicativo, ocultá-lo e conseguir restaurá-lo depois, sem obrigar a usar a Guardsent como tela inicial.

### Capacidades reais do Android

- **Aplicativo pessoal comum:** não possui permissão pública para remover ícones de outros launchers. Acesso ao uso, sobreposição, biometria e serviço de acessibilidade não concedem esse poder. Filtrar apenas o catálogo interno da Guardsent não satisfaz o requisito.
- **Administrador de dispositivo legado:** a ativação simples de administrador não concede, por si só, o papel de proprietário do dispositivo nem a API de ocultação de pacotes.
- **Device Owner / Profile Owner:** um DPC devidamente provisionado pode usar `DevicePolicyManager.setApplicationHidden` dentro do escopo administrado. Exige configuração explícita de gerenciamento, pode envolver perfil de trabalho separado e possui limitações de provisionamento em aparelhos pessoais já configurados. Um perfil de trabalho não oculta automaticamente a instalação pessoal do mesmo aplicativo.
- **Integração com launcher de terceiro:** só funciona quando o launcher fornece recurso ou integração documentada; não é uma solução universal.
- **Root ou privilégios de sistema:** fora do escopo do aplicativo distribuído ao público; não solicitar essas permissões como condição disfarçada para a função.

### Decisão para a instalação comum

Não introduzir fluxo que prometa ocultação universal, nem ativar Device Admin/Accessibility apenas para aparentar o efeito. Manter a proteção por autenticação separada da ocultação de ícones. O modo de launcher opcional deve continuar reversível, mas a interface deve identificar claramente seu alcance.

### Proposta de evolução, dependente de autorização

1. Fazer protótipo isolado de DPC em dispositivo de testes, sem afetar a instalação pessoal do usuário.
2. Validar requisitos de provisionamento, propriedade do perfil, apps que podem ser ocultados e restauração após reinício.
3. Criar fluxo de recuperação com lista de aplicativos ocultos, botão de restaurar todos e proteção contra ocultação de Configurações, instalador, telefone, launcher e Guardsent.
4. Testar desinstalação, remoção do perfil administrado, troca de launcher e acesso por notificações, links, aplicativos recentes e configurações.
5. Só apresentar o modo gerenciado se o usuário entender os efeitos sobre o aparelho e consentir com o provisionamento.

**Critério de aceite:** nenhum aplicativo é declarado oculto fora da Guardsent Home sem confirmação verificável no ambiente de gerenciamento correspondente. A restauração deve funcionar mesmo quando a Guardsent não é a tela inicial.

Referência oficial: [DevicePolicyManager.setApplicationHidden](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setApplicationHidden(android.content.ComponentName,%20java.lang.String,%20boolean)).
