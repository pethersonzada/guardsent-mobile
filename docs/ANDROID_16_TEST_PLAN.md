# Validação manual da Guardsent 0.3.7 no Android 16

Dispositivo de referência: Motorola Edge 60 Neo, Android 16.

> Este documento é um roteiro. Nenhum cenário abaixo deve ser marcado como aprovado sem execução no aparelho físico.

## Pré-condições

- Instalar APK assinado de teste com o mesmo certificado da versão instalada, preservando os dados.
- Configurar PIN ou senha de bloqueio de tela e cadastrar biometria, se disponível.
- Conceder acesso aos dados de uso e permissão de sobreposição.
- Iniciar o monitoramento na tela inicial da Guardsent.
- Selecionar um aplicativo não essencial para proteção.

## Cenários obrigatórios

- [ ] Abrir a Guardsent e verificar solicitação automática de autenticação.
- [ ] Cancelar a autenticação da Guardsent e confirmar que configurações e lista de apps permanecem inacessíveis.
- [ ] Autenticar na Guardsent com biometria e repetir usando credencial do dispositivo.
- [ ] Sair e voltar à Guardsent, confirmando que exige nova autenticação.
- [ ] Abrir aplicativo protegido e confirmar que o conteúdo fica encoberto pela tela de bloqueio.
- [ ] Verificar ícone e texto do aplicativo bloqueado e a legibilidade dos botões.
- [ ] Tocar em **Desbloquear**, cancelar o prompt e verificar que o aplicativo continua protegido.
- [ ] Tocar em **Usar PIN do celular** e desbloquear com a credencial nativa do Android.
- [ ] Após desbloquear, mudar para outro aplicativo e retornar ao protegido; deve exigir nova autenticação.
- [ ] Tocar em **Voltar ao início** e confirmar que retorna à tela inicial sem liberar o aplicativo.
- [ ] Alternar tema claro, escuro e automático; verificar contraste e navegação por gestos.
- [ ] Selecionar e remover proteção tocando em toda a linha do aplicativo.
- [ ] Reiniciar o aparelho e confirmar o estado real do monitoramento; iniciar manualmente se necessário.
- [ ] Revogar acesso de uso ou sobreposição e verificar que a interface informa a ausência de permissão.
- [ ] Testar leitor de tela e tamanho de fonte aumentado.
- [ ] Confirmar se a barra de status e a barra de navegação ficam escuras durante a sobreposição; registrar limitações do Android.
- [ ] Testar atualização assinada de 0.3.6 para 0.3.7, preservação da seleção e funcionamento do atualizador interno.

## Registro de falhas

Para cada falha, anotar: cenário, passos para reproduzir, resultado esperado, resultado observado, versão do Android, versão do APK e captura/log sem dados sensíveis.

## Critério para publicação

- GitHub Actions com testes e lint aprovados no commit final.
- Nenhuma falha que permita acessar conteúdo protegido sem autenticação no fluxo testado.
- Fluxos de cancelamento, retorno e troca de aplicativos validados no aparelho.
- Certificado de assinatura compatível com a release anterior e versionCode superior.
- Publicação somente após autorização explícita, pelo workflow `Publish signed Android release`.

A Guardsent usa permissões de uso e sobreposição. O Android permite revogar permissões, interromper serviços e desinstalar aplicativos; o bloqueio não constitui controle inviolável do sistema.
