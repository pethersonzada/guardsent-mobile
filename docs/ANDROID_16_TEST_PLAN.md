# Homologação física da Guardsent no Android 16

Dispositivo de referência: Motorola Edge 60 Neo, Android 16. Usar a versão candidata efetivamente instalada e registrar `versionName`, `versionCode`, SHA do commit, certificado de assinatura, data e versão do sistema. Este documento não presume aprovação de nenhum cenário.

O CI e o emulador verificam regressões, mas não comprovam a política de abertura de Activities em segundo plano nem o comportamento de sobreposições do Motorola.

## Preparação

- [ ] Instalar APK assinado de teste com certificado compatível, preservando dados quando aplicável.
- [ ] Configurar PIN/senha e biometria, se disponível.
- [ ] Conceder acesso a dados de uso e permissão de sobreposição; registrar o estado da permissão de notificações.
- [ ] Iniciar o monitoramento e selecionar dois aplicativos não essenciais, sem dados privados.
- [ ] Confirmar notificação persistente quando autorizada e estado real do serviço na interface.

## P0 #5 e #3: abertura da autenticação e sessão

- [ ] Abrir aplicativo protegido com a Guardsent em segundo plano. A autenticação deve surgir ou o overlay deve impedir acesso enquanto a Activity não pode abrir.
- [ ] Repetir após Home, Recentes, troca rápida entre aplicativos e retorno de tela bloqueada.
- [ ] Cancelar prompt biométrico: conteúdo protegido deve permanecer inacessível.
- [ ] Autenticar com BIOMETRIC_STRONG e depois com credencial do dispositivo; somente a sessão corrente pode ser liberada.
- [ ] Iniciar autenticação, mudar de aplicativo e retornar. Callback da sessão anterior não pode liberar a nova.
- [ ] Interromper o monitor durante a abertura/fechamento da tela de autenticação. Registrar crash, perda de overlay e estado do bloqueio.
- [ ] Tocar em Voltar ao início e confirmar que nenhuma sessão antiga permanece liberada.

## P0 #31 e #36: interrupções e permissões

- [ ] Com aplicativo protegido aberto, revogar acesso de uso; registrar se houve exposição de conteúdo e aviso de proteção degradada.
- [ ] Restaurar acesso de uso sem fechar o aplicativo; exigir novo bloqueio e autenticação.
- [ ] Repetir com revogação e restauração da sobreposição.
- [ ] Repetir com interrupção superior a 15 segundos e depois superior a um minuto.
- [ ] Encerrar o serviço ou processo e iniciar novamente; nenhuma liberação anterior pode persistir.
- [ ] Reiniciar o aparelho; verificar seleção persistida e estado verdadeiro do monitoramento, sem presumir inicialização automática.
- [ ] Alternar rapidamente entre dois aplicativos protegidos; cada um exige sua sessão válida.

## P0 #62: compartilhamento e links

- [ ] Compartilhar arquivo fictício via ACTION_SEND para aplicativo protegido e confirmar bloqueio antes de exibir o destino.
- [ ] Repetir com ACTION_SEND_MULTIPLE, chooser e link/deep link, quando disponíveis.
- [ ] Cancelar autenticação e verificar que o destino permanece protegido.
- [ ] Autenticar e confirmar que tarefa, destinatário e anexo fictício continuam corretos, sem reabrir uma Activity inicial diferente.
- [ ] Repetir fluxo Nubank → WhatsApp somente com dados de teste ou recibo sem informações financeiras reais.
- [ ] Repetir com Home, Recentes e retorno à origem.

## Interface, acessibilidade e atualização

- [ ] Verificar texto, ícone, contraste, gestos, tema claro/escuro e fonte ampliada.
- [ ] Testar leitor de tela e foco de acessibilidade.
- [ ] Validar atualização assinada da versão instalada para a candidata, com `versionCode` superior e preservação da seleção.
- [ ] Confirmar que discador, emergência, Configurações e launcher não são bloqueáveis.

## Registro e critério de liberação

Para cada cenário, registrar passos, resultado esperado/observado, hora, versão e logcat sanitizado. Não coletar PIN, dados biométricos, conversas, anexos privados, chaves ou recibos reais.

- [ ] CI e testes instrumentados aprovados no SHA final.
- [ ] Nenhum bypass, crash crítico ou perda de fluxo de compartilhamento nos cenários obrigatórios.
- [ ] Homologação física documentada, com evidência por cenário e assinatura compatível.
- [ ] Issues P0 resolvidas com evidências verificáveis; nenhuma exceção ao bloqueio de publicação sem autorização específica.
- [ ] Publicação exclusivamente como pré-release pública, após autorização explícita.

A proteção depende de permissões e do ciclo de vida do Android. A revogação de permissões pode interromper o bloqueio; o comportamento deve ser relatado com precisão, sem prometer proteção inviolável.
