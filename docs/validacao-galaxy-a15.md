# Validação manual no Samsung Galaxy A15

Esta lista verifica o protótipo experimental da etapa 02. O CI não substitui os testes em aparelho físico. Não selecionar aplicativos de chamadas, emergência, configurações, launcher ou serviços essenciais.

## Preparação

1. Instalar um APK de teste compatível, sem sobrescrever uma instalação com assinatura diferente.
2. Abrir Guardsent, habilitar manualmente o serviço nas configurações de Acessibilidade e voltar ao aplicativo.
3. Selecionar um aplicativo comum sem dados sensíveis para os testes. Anotar o nome e a versão do Android/One UI.

## Casos de teste

- [ ] Abrir o aplicativo selecionado: a sobreposição experimental aparece.
- [ ] Pressionar **Voltar à tela inicial**: retorna à tela inicial sem manter a sobreposição.
- [ ] Reabrir o aplicativo selecionado: a sobreposição aparece novamente.
- [ ] Pressionar **Liberar para teste**: libera apenas a sessão atual, sem solicitar autenticação.
- [ ] Sair do aplicativo liberado e entrar novamente: a sobreposição reaparece.
- [ ] Encerrar o processo do Guardsent e reabri-lo: a seleção anterior continua marcada.
- [ ] Reiniciar o telefone e abrir Guardsent: a seleção anterior continua marcada.
- [ ] Após reiniciar, confirmar se o serviço de acessibilidade está realmente habilitado e conectado; se o Android o desabilitou, reativar manualmente.
- [ ] Desabilitar a acessibilidade nas configurações: não deve restar sobreposição presa na tela.
- [ ] Reabilitar a acessibilidade: o bloqueio volta a funcionar para os aplicativos selecionados.
- [ ] Desmarcar o aplicativo: novos acessos não devem exibir a sobreposição.
- [ ] Confirmar que apps de chamadas, emergência, sistema e launcher continuam utilizáveis.

## Registro de problemas

Para cada falha, anotar: versão do Android/One UI, versão do APK, aplicativo selecionado, passos para reproduzir, resultado esperado e resultado observado. Não incluir PIN, senhas, dados de outros aplicativos nem capturas com informações pessoais.

## Limites

O bloqueio continua experimental e oferece uma liberação sem autenticação. O Android e a One UI podem alterar o ciclo de vida do serviço. A etapa de PIN e biometria não está implementada.
