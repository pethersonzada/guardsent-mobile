# Guardsent

## Proposta

Proteger o acesso a aplicativos no Android com as credenciais do próprio dispositivo, sem cadastro, publicidade ou coleta de conteúdo. O aplicativo é local e a escolha de bloqueio é sempre do usuário.

## Tarefas principais

- Selecionar os aplicativos a proteger e salvar as mudanças.
- Entender se o monitoramento está realmente ativo e controlar as permissões.
- Abrir um aplicativo protegido, autenticar-se no Android e retornar a ele.
- Personalizar modo e paleta sem alterar a política de proteção.
- Opcionalmente usar a Guardsent Home para esconder ícones da sua lista e pesquisa. A ocultação e o bloqueio são funções independentes.

## Limites e garantias

O Android comum permite ao usuário desativar permissões, trocar o launcher ou desinstalar a Guardsent. O aplicativo não deve se apresentar como solução inviolável contra furto, coerção ou controle administrativo. O launcher opcional não oculta aplicativos de todo o sistema. A proteção principal utiliza dados de uso e uma sobreposição, não coleta texto ou conteúdo de outros apps.

## Critérios de evolução

- A interface deve ser previsível e cumprir a ação indicada. Consulte [DESIGN.md](DESIGN.md).
- A regressão de autenticação, sessões e cancelamento tem prioridade sobre mudanças visuais.
- Testes unitários e instrumentados no Android 16 complementam, mas não substituem, o teste em dispositivos físicos.
- As próximas funcionalidades maiores incluem modo criança com consentimento e sessão reversível (#23), estudos de privacidade em furto (#24) e compatibilidade (#25).
- Distribuir APK de release assinado com a chave persistente. Workflows executam testes e builds; não criam commits.
