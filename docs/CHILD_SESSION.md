# Modo criança: sessões, credencial e integração

Implementação das issues #28, #29 e #30. O modo criança está integrado à Guardsent Home opcional e ao monitoramento. A Guardsent não administra o dispositivo nem substitui o bloqueio de tela nativo do Android.

## Sessão

- Estado independente da seleção habitual de aplicativos, com ID único, revisão, modo de contagem, lista permitida e prazo restante.
- Modos contínuo e uso efetivo; duração entre 1 minuto e 24 horas; extensões de 5, 15, 30 e 60 minutos, limitadas a 24 horas restantes.
- Avisos aos 15, 5 e 1 minutos. Ao atravessar vários limiares de uma vez, emitir apenas o mais urgente; os demais não são repetidos.
- A expiração preserva o estado de tempo encerrado. Somente uma ação parental autenticada poderá encerrá-lo ou estendê-lo.
- Relógio monotônico durante o mesmo boot. No reinício, recuperar pelo relógio de parede quando consistente. Se houver regressão suspeita do relógio entre boots, expirar de forma conservadora em vez de conceder tempo indevido. Sem fonte temporal externa confiável, não há garantia contra manipulação arbitrária do relógio.
- No modo de uso efetivo, registrar transições de tela interativa e desbloqueada. Após intervalo não observado (processo recriado ou reboot), cobrar o intervalo de forma conservadora; isso pode reduzir o tempo em caso de reinicialização ou suspensão.
- Persistência local em um único registro versionado. Falha de gravação ou dados corrompidos retornam erro explícito; não devem ser tratados como sessão encerrada.

## Credencial

- PIN ASCII de 6 a 12 dígitos, sem armazenamento em texto puro. PBKDF2-HMAC-SHA256 com 600.000 iterações e salt aleatório de 32 bytes; o resultado é selado por HMAC-SHA256 com chave não exportável no Android KeyStore.
- A derivação deve ser executada fora da thread de interface. As entradas recebidas em CharArray são limpas após a operação.
- A tentativa é reservada e persistida antes da verificação, para que fechar o processo no meio da operação não apague tentativas. Cinco erros iniciam um intervalo de 30 segundos; falhas seguintes aumentam o intervalo até 15 minutos. Reiniciar ou alterar o relógio de parede não reduz o intervalo pendente.
- Nenhuma substituição silenciosa do PIN ou geração automática de nova chave quando um registro existente perde acesso à chave original.
- A configuração inicial é acessível após a autenticação habitual do Android e exige confirmação do novo PIN. A troca do PIN exige a credencial anterior. A biometria parental opcional permanece pendente: a biometria do Android não distingue as digitais cadastradas; o modo estrito exige o PIN parental.
- O controlador valida o ticket da sessão antes da autenticação e novamente no repositório na mutação. Um sucesso de autenticação pertence somente à ação solicitada, não a um estado global de desbloqueio. Tickets obsoletos não alteram sessões novas ou já estendidas.

## Uso e limites da integração

1. Em Ajustes > Modo criança, é possível configurar o PIN, selecionar a Guardsent Home como launcher, verificar as permissões e iniciar o monitoramento.
2. Selecionar os aplicativos permitidos, duração e modo contínuo ou uso efetivo. Confirmar a ação com o PIN parental. O uso efetivo acompanha o tempo de tela interativa e desbloqueada, não apenas o tempo dentro de um aplicativo.
3. Durante a sessão, a Guardsent Home mostra os apps permitidos e o tempo restante. Apps ocultos previamente continuam ocultos. Ao expirar, a lista de apps de uso comum fica restrita, inclusive os anteriormente permitidos.
4. O monitoramento também aplica a política parental aos aplicativos elegíveis abertos por outros caminhos. A sobreposição distingue a restrição parental do bloqueio comum e encaminha ao gerenciamento; autenticar um aplicativo individual não libera a restrição parental.
5. Para encerrar ou estender, confirmar o PIN parental. Uma sessão expirada continua exigindo gerenciamento. A tela de gerenciamento sinaliza monitoramento indisponível; ao retomar a Guardsent Home, o app tenta restaurar o serviço quando as permissões estão disponíveis.
6. Os avisos dependem das permissões de notificação do Android. O tempo e o estado são recuperados localmente mesmo sem internet.

Chamadas, configurações de recuperação e o launcher padrão do sistema precisam permanecer acessíveis. O usuário pode trocar de launcher, revogar permissões, parar ou desinstalar o aplicativo pelo Android. Em particular, a Guardsent não pode garantir bloqueio de todo o telefone, nem recuperação automática em todos os cenários de reinício ou encerramento forçado. Não é um modo quiosque nem substitui o Family Link ou um dispositivo gerenciado. Uma sessão com armazenamento inacessível deve conservar a restrição até recuperação explícita, sem redefinir a credencial automaticamente.

## Validação

- Testes unitários com armazenamento em memória, relógio injetado e regras de restrição independentes da seleção habitual.
- Testes instrumentados de credenciais em preferências e chave de teste isoladas no Android KeyStore, além de interface do launcher com estados de sessão simulados.
- Homologação física ainda necessária: Motorola Edge 60 Neo e Galaxy A15, reinício real, expiração durante biometria, atalhos de outros apps, revogação de permissões, alteração de relógio, serviço encerrado e TalkBack.
- A biometria parental opcional e a recuperação de PIN perdido ainda não foram implementadas. Não publicar a função como bloqueio integral do dispositivo.
