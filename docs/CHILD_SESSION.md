# Modo criança: núcleo de sessão e credencial parental

Implementação interna das issues #28, #29 e #30. **Esta etapa não habilita o modo criança na interface nem promete bloquear todo o telefone.** A integração com a tela inicial opcional, o monitoramento e as telas de gerenciamento permanece pendente.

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
- A configuração inicial precisará de autenticação nativa do Android e confirmação do novo PIN. A recuperação deverá ser explícita e documentada. A biometria, quando integrada como alternativa, não distingue as digitais cadastradas; o modo estrito deverá exigir o PIN parental.
- O controlador valida o ticket da sessão antes da autenticação e novamente no repositório na mutação. Um sucesso de autenticação pertence somente à ação solicitada, não a um estado global de desbloqueio. Tickets obsoletos não alteram sessões novas ou já estendidas.

## Integração pendente

1. Criar tela de configuração, autenticação e seleção reaproveitando o catálogo aprovado.
2. Usar uma instância compartilhada do controlador por processo, com chamadas de credencial fora da thread principal e checkpoints em transições da tela e em intervalos controlados.
3. Exibir e restringir a lista de apps na Guardsent Home durante a sessão, sem modificar o launcher original.
4. Integrar a política ao monitoramento e à sobreposição, distinguindo a restrição parental do bloqueio comum. Nenhum fluxo biométrico de um app individual poderá encerrar a sessão parental.
5. Preservar rotas de emergência, chamadas e configurações de recuperação. A Guardsent é um aplicativo comum, não um administrador de dispositivo.
6. Validar reinicialização real, revogação de permissões, encerramento do processo, clock alterado e acessibilidade no Motorola Edge 60 Neo e Galaxy A15.

Os testes unitários usam armazenamento em memória e relógio injetado; testes instrumentados usam preferências e chave de teste isoladas no Android KeyStore. Não há configuração de PIN parental exposta ao usuário nesta revisão.
