# Homologação física no Samsung Galaxy A15

Este roteiro cobre a arquitetura atual: monitor de uso em primeiro plano, permissão de sobreposição e autenticação nativa do Android. O roteiro anterior descrevia um protótipo com Acessibilidade e botão de liberação sem autenticação; **não deve ser usado para aprovar a versão atual**.

Nenhum cenário está aprovado apenas por CI ou emulador. Registrar versão do APK, SHA do commit, Android e One UI, data e resultado de cada execução. Usar aplicativo de teste sem informações sensíveis. Nunca proteger discador, emergência, Configurações ou launcher.

## Preparação

- [ ] Instalar APK assinado de teste, preservando certificado e dados quando aplicável.
- [ ] Configurar bloqueio de tela por PIN/senha e biometria disponível.
- [ ] Conceder acesso aos dados de uso e permissão de sobreposição.
- [ ] Conceder ou negar notificações conscientemente e registrar o estado.
- [ ] Iniciar monitoramento e selecionar um aplicativo comum para proteção.

## P0 #38: configurações e notificações na One UI

- [ ] Abrir as configurações de notificações a partir da Guardsent repetidamente; não deve ocorrer fechamento inesperado do aplicativo Configurações.
- [ ] Verificar que a navegação abre primeiro os detalhes do aplicativo e permite alcançar notificações.
- [ ] Alternar permissão de notificações e confirmar que a interface não informa monitoramento ativo sem evidência do serviço.
- [ ] Verificar notificação persistente quando autorizada; registrar diferenças entre permissão negada e serviço interrompido.
- [ ] Se ocorrer crash, coletar logcat filtrado por horário e processo, sem conteúdo privado.

## P0 #36 e #31: revogação e recuperação

- [ ] Com aplicativo protegido aberto, revogar acesso de uso; confirmar diagnóstico de proteção degradada.
- [ ] Restaurar acesso de uso sem fechar o aplicativo protegido; confirmar novo bloqueio antes de acessar conteúdo.
- [ ] Repetir revogando e restaurando sobreposição.
- [ ] Repetir com intervalo superior a 15 segundos e registrar se o evento de retomada é recuperado.
- [ ] Alternar rapidamente entre dois aplicativos protegidos e cancelar autenticação; nenhum deles deve ser liberado pela sessão do outro.
- [ ] Interromper e reiniciar monitoramento; confirmar que a autenticação anterior não concede acesso.

## P0 #62: compartilhamento

- [ ] Com WhatsApp protegido, iniciar compartilhamento de arquivo de teste via ACTION_SEND para o WhatsApp.
- [ ] Repetir com ACTION_SEND_MULTIPLE, chooser e abertura por link quando disponíveis.
- [ ] Cancelar autenticação: não deve aparecer conteúdo protegido.
- [ ] Autenticar: verificar se a tarefa original, destinatário e anexo de teste foram preservados.
- [ ] Repetir compartilhamento a partir do Nubank apenas com recibo fictício ou material sem dados financeiros reais; registrar falhas de continuidade do Intent.
- [ ] Pressionar Home, voltar e abrir Recentes durante o fluxo; verificar ausência de bypass.

## Evidências e critérios

Registrar por cenário: resultado esperado, resultado observado, horário, versão, modelo, passos reproduzíveis, captura com dados ocultados e logcat sanitizado. Não coletar PIN, biometria, recibos reais, conversas ou tokens.

Falha de bloqueio, acesso sem autenticação, perda de Intent ou crash de Configurações mantém a respectiva issue P0 aberta. Testes automatizados aprovados não substituem esta homologação.
