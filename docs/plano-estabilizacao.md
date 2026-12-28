# Plano de estabilização e entregas do Guardsent

Atualizado em 27/12/2026. A base tinha **59 issues abertas** antes da criação dos cinco agrupadores #72–#76. Os agrupadores não são funcionalidades novas e não representam cinco bugs adicionais.

## Critério de conclusão de cada issue

1. Implementação revisada, com limites e recuperação documentados.
2. Testes automatizados aplicáveis aprovados no commit exato.
3. Homologação em aparelho físico, incluindo fluxo negativo, interrupção, rotação e retorno.
4. Evidência registrada na issue, documentação sincronizada e só então fechamento.

## Lotes e dependências

### Lote A: segurança e bloqueio [#72](https://github.com/pethersonzada/guardsent-mobile/issues/72)

**Bloqueador de publicação.** #38 crash de notificações, #62 compartilhamento, #36 bypass após revogação, #31 transições e monitoramento, #6 testes. Complementares: #5 #3 #10 #12 #16 #70.

Entregar logs sanitizados, testes de sessão obsoleta e cancelamento, verificação de permissões e fluxo de compartilhamento. Testar no telefone antes de marcar concluído.

### Lote B: modo criança e histórico [#73](https://github.com/pethersonzada/guardsent-mobile/issues/73)

#67 redesenho, #65 histórico local de eventos observados, #64 permissões, #58 início de perfil, #59 edição autenticada, #57 sessões sem limite, #60 reautenticação, #28 #29 #30 e persistência de perfis #47–#54.

Priorizar início rápido com perfil salvo, regras e PIN, depois histórico. Registrar apenas pacote, horário e resultado observado com limites de retenção; não coletar conteúdo nem alegar acesso comprovado.

### Lote C: central, launcher e navegação [#74](https://github.com/pethersonzada/guardsent-mobile/issues/74)

#39 #40 #68 #69 #37 #33 #22 #21 #19 #14 #9 #2 #34. Central de bloqueios já criada no PR #71; falta homologar estados, navegação e papel de parede. Android permite troca externa de launcher: informar perda de proteção visual, não prometer bloqueio administrativo.

### Lote D: filtro de conteúdo adulto [#75](https://github.com/pethersonzada/guardsent-mobile/issues/75)

#23. **Ainda não implementado.** Estudar VPN local/DNS, privacidade, consentimento, exceções, revogação e compatibilidade; validar Wi-Fi/dados móveis/DoH/outras VPNs. Não ativar uma opção decorativa como se filtrasse sites.

### Lote E: qualidade e evolução [#76](https://github.com/pethersonzada/guardsent-mobile/issues/76)

#63 desempenho, #50 #56 atualizador, #53 publicação, #55 documentação, #20 #17 #32 canais, #45 proteção administrativa e demais estudos #13 #15 #18 #24 #25 #26 #27 #46 #7. Estudos futuros não bloqueiam a beta.

## Regra de escopo

Essência: bloquear apps, gerenciar sessões infantis e acompanhar proteção local. Novos recursos só entram se reforçarem um desses objetivos, tiverem mecanismo funcional verificável e não comprometerem bateria, privacidade ou recuperação.

## Situação

PR #71 em desenvolvimento. 53 commits confirmados antes deste documento. Android CI #360 e device tests #130 aprovados nesse estado. Isso não substitui homologação física. Não fechar issues apenas por commit.

## Lote de dez issues com mitigação rastreável (27/12/2026)

**Não são dez correções completas feitas neste lote.** São dez issues abertas com mecanismos existentes ou alterações incrementais no PR #71. A lista separa o que foi codificado agora do que já existia. Nenhuma foi homologada fisicamente ou encerrada.

| Issue | Mitigação presente no código | Situação |
| --- | --- | --- |
| #38 | Intent de notificações desacoplada do launcher de resultado; tratamento de argumento inválido e rota alternativa para detalhes do app (commits 834fdfeb, e28b44c) | Parcial; crash não reproduzido novamente |
| #64 | Estado separado das notificações e permissões, caminho de recuperação para detalhes do app | Parcial; fluxo guiado completo requer telefone |
| #63 | Carregamento de resumo e lista de perfis em Dispatchers.IO (667d1789 e ciclo anterior) | Parcial; sem métricas de bateria e latência |
| #54 | Erro de leitura distinto de lista vazia; evita renderizar perfis antigos enquanto carrega/falha (a86fe9ed) | Parcial; testar armazenamento corrompido |
| #47 | Mensagem de falha impede presumir dados perdidos; fluxos de gravação já verificam falhas | Parcial; testar escrita corrompida |
| #58 | Botão Iniciar sessão diretamente no perfil salvo, com confirmação de credencial | Substancial; validar revalidação no aparelho |
| #60 | Regras de reautenticação por aplicativo persistidas e exibidas na central | Substancial; testar intervalos e retorno |
| #68 | Saída voluntária da Guardsent Home exige autenticação; aviso de launcher não padrão | Parcial; troca externa continua permitida pelo Android |
| #69 | Launcher com janela de papel de parede transparente | Parcial; testar wallpapers estáticos/animados |
| #39 | Central de bloqueios e navegação restaurável em Ajustes | Parcial; testar voltar, alternância de abas e mudanças pendentes |

**Próximo portão:** CI no SHA final; depois homologação física, principalmente #38, #54, #58, #60, #68 e #69. Não usar esta lista como comprovação de dez bugs resolvidos.

## Novo ciclo: onze issues com mudanças de código

| Issue | Alteração nova | Validação pendente |
| --- | --- | --- |
| #64 | 6a6fc6a6a: trata argumento inválido nas configurações de permissões | Aparelho físico |
| #38 | 6094ce12b: trata estado inválido nas configurações de notificações | Reproduzir crash original |
| #63 | 818c1a64e e 13e2e1d26: miniaturas de 96 para 64 pixels, incluindo bounds | Medir memória e latência |
| #54 | 0064d0dcb: preserva lista em memória após erro de leitura | Testar armazenamento inválido |
| #58 | 9b80c8ef4: bloqueia início de perfil com leitura falha ou pendente | Testar PIN e retomada |
| #60 | 4082650b8: bloqueia edição de reautenticação com seleção não salva | Testar intervalos |
| #21 | d393b54b5: impede salvar seleção se catálogo falhar | Testar falha e retry |
| #14 | 8ceee23a2: remove nomes técnicos de pacotes da lista visual | Testar acessibilidade |
| #22 | 0977fd863: distingue serviço conectado sem apps protegidos | Conferir estados reais |
| #68 | 5c1c0b876: trata argumento inválido do prompt biométrico | Testar cancelamento e troca externa |
| #40 | 70dc4b678: informa limite de ocultação e monitoramento | Testar outros launchers |

Todas as onze issues tiveram alterações novas neste ciclo. Correções parciais não equivalem a conclusão integral. Nenhuma issue foi fechada. Testes CI e físicos são necessários no SHA final.

## Ciclo de robustez do monitoramento e reautenticação

Alterações deste ciclo: #31 e #36 recebem tratamento de falhas de estado na verificação de permissões, início e cancelamento do serviço (17ccd1ea, 7a791c2c, 8eb457b9), além da consulta de eventos de uso (c3fc8b2a). #60 recebe limpeza atômica de regras de reautenticação ao remover aplicativos e filtragem na inicialização (98914b64, a378b3ef, 79cbe7a1). #6 precisa de regressões instrumentadas; nenhuma mudança foi validada em telefone neste ciclo.

Risco residual: revogação de acesso de uso ou sobreposição continua impossibilitando bloqueio por aplicativo enquanto a permissão estiver ausente. O código deve informar estado degradado, jamais prometer proteção nesse intervalo. Revisar CI no SHA final e testar reativação, cancelamento biométrico e persistência das regras.

## Ciclo: persistência parental e notificações

Alterações novas: #47 e #52, gravação de perfis protegida contra falha de codificação/persistência (`58a951e3f`); #49, exclusão de perfil com retorno seguro em falha (`a51df29a7`); #54, string vazia de perfis tratada como armazenamento inválido, não lista vazia (`521152c4d`); #38, consulta de disponibilidade de notificações trata serviço indisponível (`22bcf8f3e`); #29, aviso de expiração do modo criança não interrompe sessão por falha do serviço de notificações (`e2cdd0373`). Estas são mitigações de caminhos de falha, não confirmação de critérios completos. Testar corrupção de armazenamento, falha de escrita, perfil editado, notificações desativadas e expiração no aparelho. Nenhuma issue encerrada.

## Ciclo de preparação para homologação

Mitigações novas de código: #52 (edição de perfil bloqueada durante erro de leitura: d146e5e87), #49 (exclusão bloqueada durante erro de leitura: 8ff1bea59), #47 e #54 (formulário de perfis suspenso enquanto armazenamento não foi validado: 801c8c4aa), #36 (consulta de permissões na tela da sessão infantil trata exceções: 786f9fc9e), #58 (reativação do monitoramento não derruba tela por consulta indisponível: 585368868). São mitigações parciais; nenhuma issue deve ser fechada antes da homologação.

Portão de homologação: confirmar Android CI e Android device tests no SHA final; gerar APK experimental assinado com workflow manual e versionCode maior que a versão instalada; verificar SHA-256, pacote e assinatura; instalar por cima sem perder dados; testar proteção, permissões, notificações, seleção, reautenticação, perfis, PIN, sessões infantis, launcher, compartilhamento e atualizador. Testes instrumentados em emulador não substituem telefone físico. Não publicar release estável.
