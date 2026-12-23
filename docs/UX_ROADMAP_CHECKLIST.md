# Checklist de evolução da Guardsent

Atualizado em 23/12/2026. Checklist de trabalho, não comprovação de testes no aparelho.

## Objetivo de UX

Usuário entende em poucos segundos: **o monitoramento está ligado?** **Quais apps exigem biometria?** **Como desativar a proteção?**

Princípios aplicados a partir do método Impeccable: contexto do produto, clareza, hierarquia visual, redução de ruído, estados explícitos, acessibilidade e revisão iterativa. Referência: https://impeccable.style/tutorials/getting-started/

## Prioridade P1: fluxo funcional

- [ ] Ao abrir app protegido, apresentar autenticação automaticamente, sem botão intermediário. #10 #13 #16
- [ ] Autenticação bem-sucedida retorna ao app correto (99) e não à Guardsent. #12 #16
- [ ] Cancelamento ou falha mantém o app protegido; sem bypass por alternância. #16
- [ ] Barras do sistema não exibem as cores do app protegido na tela de autenticação, dentro das possibilidades do Android 16. #10
- [ ] Testar com 99 no Motorola Edge 60 Neo Android 16.
- [ ] Verificar GitHub Actions após cada alteração relevante.

## Prioridade P1: UX/UI

- [x] Esclarecer textos da tela inicial e da seleção de apps: proteção por biometria/PIN, monitoramento e permissões.
- [ ] Uma ação principal por tela; mostrar status do monitoramento com verbo claro. #14
- [ ] Reduzir duplicação entre Segurança, Ajustes e Início; testar navegação com usuários. #14
- [ ] Mostrar estados vazios, falta de permissão e monitoramento interrompido com solução prática. #14
- [ ] Alvos de toque de pelo menos 48dp; suporte a fonte grande, TalkBack e contraste. #14
- [ ] Registrar sistema de cores, tipografia, espaçamento e componentes em DESIGN.md. #14
- [ ] Revisão visual no aparelho em tema claro e escuro. #14

## Prioridade P2: ocultação de apps

- [ ] Pesquisar viabilidade real de esconder ícones de **outros aplicativos** no launcher padrão Motorola/Android 16. #15
- [ ] Comparar launcher próprio, integração com launcher compatível e modos gerenciados (Device Owner/Profile Owner). #15
- [ ] Desenhar UX que distingue claramente **Bloquear** de **Ocultar**. #15
- [ ] Não oferecer uma chave de ocultação se o sistema não permitir ocultação efetiva. #15
- [ ] Definir recuperação, reexibição e riscos de permissões antes de implementar. #15

## Regras de entrega

- Código próprio e identidade Guardsent; ideias arquiteturais podem ser estudadas sem copiar código de terceiros.
- Nenhuma promessa de ocultação do launcher sem capacidade comprovada.
- Testes automatizados, compilação, inspeção de segurança e teste real no Android 16 antes de fechar issues de bloqueio.
- Release assinada somente depois de CI verde e validação do fluxo crítico.
