# Homologação beta.4

- [ ] Notificações: abrir ajustes com permissão negada, conceder, voltar, revogar e repetir; capturar stack trace sanitizado se houver crash (#38).
- [ ] Ajustes > Aparência > Início > Ajustes: preservar subseção, voltar à raiz e verificar rolagem (#39).
- [ ] Indicador: X vermelho sem proteção operacional, escudo verde somente com proteção operacional (#22).
- [ ] Assistente: adiar, fechar e reabrir; pendências continuam acessíveis (#64).
- [ ] Launcher: cancelar autenticação, autenticar, trocar launcher; testar sessão infantil e mudança externa (#68).
- [ ] Wallpaper estático e animado, contraste, transições e navegação (#69).
- [ ] Modo criança: configurar PIN, administrar proteção antes de preparar sessão, iniciar perfil e encerrar com autorização (#67).
- [ ] Compartilhamento, recentes, latência, reinício e consumo (#62, #70, #63).

CI não substitui homologação física. Não registrar conteúdo pessoal. Não publicar antes de validar assinatura, versão e testes do SHA final.

## Regressão de autenticação e compartilhamento

- [ ] Abrir compartilhamento de comprovante de teste para aplicativo protegido; autenticar e confirmar que o destino original permanece aberto, sem relançamento da atividade principal.
- [ ] Cancelar biometria, alternar rapidamente entre dois aplicativos protegidos e verificar que callbacks antigos não liberam a sessão nova.
- [ ] Girar a tela durante autenticação e repetir com credencial do Android.
- [ ] Conferir recentes antes e depois de autenticar; FLAG_SECURE protege janelas próprias, não garante ocultação de snapshots de terceiros.
- [ ] Verificar barras de sistema na sobreposição e na atividade de autenticação separadamente.

## Auditoria de CI de 27/12/2026

- Android CI #348: sucesso no commit 7eedb592.
- Android device tests #118: falha de infraestrutura antes dos testes; Maven Central respondeu HTTP 429 ao resolver dependências Gradle (por exemplo kotlin-reflect e protobuf-java-util). Não classificar como regressão funcional.
- O script `scripts/run-device-tests.sh` repete no máximo três vezes somente falhas com HTTP 429; outras falhas permanecem imediatas. Verificar o próximo workflow, sem assumir sucesso antecipado.
- Resumo de perfis no Início: carregamento deslocado para Dispatchers.IO; confirmar no aparelho ausência de travamento e atualização após editar perfis.

## Configuração de bloqueios e escopo do filtro adulto

- [ ] Em Início e Ajustes, abrir **Configurar bloqueios**; voltar e alternar abas sem perder o destino.
- [ ] Selecionar aplicativo na tela **Bloquear**, salvar e reabrir a configuração. A engrenagem individual controla o tempo de reautenticação existente.
- [ ] Conferir estado ativo/inativo e permissões na tela de bloqueios, inclusive com monitoramento parado.
- [ ] Abrir sessões infantis pela nova tela, confirmar PIN, lista permitida e duração sem perder dados.
- [ ] Confirmar que **Filtrar conteúdo adulto** é apresentado como indisponível, sem chave funcional, sem prometer proteção de rede inexistente.

**Decisão de produto:** a área centraliza mecanismos já implementados. Filtro de conteúdo adulto (#23) permanece pendente e não é habilitado por esta interface. Implementação futura exige mecanismo de rede explícito (por exemplo VPN local ou DNS compatível), consentimento separado, testes em Wi-Fi/dados móveis, exceções, recuperação, privacidade, limites de DNS criptografado e compatibilidade com outras VPNs. Não adicionar coleta de URLs, histórico de navegação ou conteúdo pessoal para simular filtragem.

**Auditoria:** Android CI #353 e Android device tests #123 passaram no commit 979cd950. Os commits seguintes requerem nova validação.

## Central de bloqueios: ativação e transparência

- [ ] Iniciar monitoramento pela central com aplicativos selecionados e permissões concedidas; conferir indicador verde no Início e bloqueio real do aplicativo.
- [ ] Parar monitoramento pela central e confirmar indicador vermelho no Início; reativar sem perder a seleção.
- [ ] Sem aplicativos selecionados, o botão deve encaminhar à seleção; sem permissões, encaminhar à Segurança.
- [ ] Configurar reautenticação individual pela engrenagem na lista; testar retorno imediato e intervalos existentes.
- [ ] Distinguir acesso de uso/sobreposição de notificações. Revogar cada permissão separadamente e verificar os estados.
- [ ] A ocultação deve informar claramente que vale somente na Guardsent Home; verificar outro launcher e recuperação.
- [ ] A seção de conteúdo adulto deve continuar indisponível até existir implementação e testes reais de filtragem de rede.

**Escopo:** nenhum bloqueio de sites, DNS ou VPN foi ativado neste ciclo. A central só controla mecanismos existentes. Não ampliar permissões nem coletar dados de navegação.
