# Modo criança: sessões, credencial e integração

Implementação das issues #28, #29 e #30. O modo criança está integrado à Guardsent Home opcional e ao monitoramento. Há uma proteção administrativa opcional contra desinstalação, ativada pelo responsável no Android. Ela não transforma o aplicativo em Device Owner nem substitui o bloqueio de tela nativo. Consulte [proteção contra desinstalação](protecao-contra-desinstalacao.md).

## Perfis de monitoramento

Perfis são modelos locais com nome, faixa etária, lista permitida, modo de contagem e duração. Salvar ou excluir exige PIN parental e sessão inativa. Carregar um perfil preenche a configuração, mas não inicia uma sessão nem autentica uma ação. Um perfil pode definir uma sessão sem limite de tempo, encerrada apenas por ação parental autenticada. Os perfis não fazem filtragem automática por idade. Dados de perfis ilegíveis não são sobrescritos durante uma tentativa de salvamento ou exclusão.

Carregar um perfil seleciona seu identificador para edição; renomeá-lo mantém o mesmo perfil. A opção de criar outro perfil reutiliza a seleção atual e exige um nome ainda não utilizado. Caso aplicativos salvos estejam ocultos ou indisponíveis, a tela exige que o responsável reconheça o aviso antes de salvar ou iniciar; a seleção efetiva contém somente os aplicativos disponíveis. O perfil armazenado só muda após a confirmação autenticada.

Também é possível iniciar diretamente um perfil salvo com PIN parental. Antes de iniciar, o controlador confere se o perfil continua igual ao selecionado e revalida a disponibilidade dos apps, a Guardsent Home e as permissões após a autenticação. Perfis alterados, removidos ou com apps indisponíveis são rejeitados; revise as regras antes de tentar novamente.

## Sessão

- Estado independente da seleção habitual de aplicativos, com ID único, revisão, modo de contagem, lista permitida e prazo restante.
- Modos contínuo e uso efetivo para sessões de 1 minuto a 24 horas; extensões de 5, 15, 30 e 60 minutos, limitadas a 24 horas restantes. A sessão sem limite não exibe contagem nem extensão de tempo e exige autenticação para encerrar.
- Avisos aos 15, 5 e 1 minutos. Ao atravessar vários limiares de uma vez, emitir apenas o mais urgente; os demais não são repetidos.
- A expiração preserva o estado de tempo encerrado. Somente uma ação parental autenticada poderá encerrá-lo ou estendê-lo.
- Durante uma sessão não expirada, o responsável pode editar os aplicativos permitidos com PIN parental. A alteração revalida a sessão e os aplicativos, preserva o relógio e invalida confirmações antigas. Se o tempo terminar enquanto o PIN é solicitado, a alteração é rejeitada. Uma sessão expirada continua restringindo os aplicativos até receber tempo ou ser encerrada.
- Relógio monotônico durante o mesmo boot. No reinício, recuperar pelo relógio de parede quando consistente. Se houver regressão suspeita do relógio entre boots, expirar de forma conservadora em vez de conceder tempo indevido. Sem fonte temporal externa confiável, não há garantia contra manipulação arbitrária do relógio.
- No modo de uso efetivo, registrar transições de tela interativa e desbloqueada. Após intervalo não observado (processo recriado ou reboot), cobrar o intervalo de forma conservadora; isso pode reduzir o tempo em caso de reinicialização ou suspensão.
- Persistência local em um único registro versionado. Falha de gravação ou dados corrompidos retornam erro explícito; não devem ser tratados como sessão encerrada.

## Credencial

- PIN ASCII de 6 a 12 dígitos, sem armazenamento em texto puro. PBKDF2-HMAC-SHA256 com 600.000 iterações e salt aleatório de 32 bytes; o resultado é selado por HMAC-SHA256 com chave não exportável no Android KeyStore.
- A derivação deve ser executada fora da thread de interface. As entradas recebidas em CharArray são limpas após a operação.
- A tentativa é reservada e persistida antes da verificação, para que fechar o processo no meio da operação não apague tentativas. Cinco erros iniciam um intervalo de 30 segundos; falhas seguintes aumentam o intervalo até 15 minutos. Reiniciar ou alterar o relógio de parede não reduz o intervalo pendente.
- Nenhuma substituição silenciosa do PIN ou geração automática de nova chave quando um registro existente perde acesso à chave original.
- A configuração inicial é acessível após a autenticação habitual do Android e exige confirmação do novo PIN. A troca do PIN exige a credencial anterior e invalida o código de recuperação e a biometria parental anterior. A biometria parental é desativada por padrão; o modo estrito exige o PIN parental.
- O controlador valida o ticket da sessão antes da autenticação e novamente no repositório na mutação. Um sucesso de autenticação pertence somente à ação solicitada, não a um estado global de desbloqueio. Tickets obsoletos não alteram sessões novas ou já estendidas.

## Biometria parental opcional

- O padrão é exigir apenas o PIN parental. Em Ajustes > Modo criança > Biometria parental, o responsável pode ativar, reconfigurar ou desativar a opção após confirmar o PIN correto, fora de uma sessão. O início também exige PIN; somente encerramento e extensão admitem biometria opcional.
- A opção solicita exclusivamente biometria forte (Class 3). O PIN, senha ou padrão nativos do Android não autorizam a ação parental. **Qualquer biometria forte já cadastrada no aparelho pode autenticar**, inclusive a de uma criança. Se isso ocorrer, usar apenas PIN parental.
- A ativação cria uma chave AES-GCM no Android KeyStore, vinculada à autenticação a cada uso. O Android deve invalidá-la quando novos dados biométricos são cadastrados ou os existentes são removidos; o app não substitui uma chave ausente/inválida automaticamente. Reconfigurar exige o PIN.
- O registro v3 contém apenas o identificador da chave, sem imagem, impressão digital ou credencial biométrica. Registros v1 e v2 são lidos com a opção desativada; uma gravação válida os migra. Alterar ou recuperar o PIN revoga também a autorização biométrica.
- Cada solicitação associa a operação criptográfica a um ticket de sessão, ação exata, identificador da chave e prazo monotônico de 60 segundos. O controlador confirma o ticket e exige que a mesma operação criptográfica finalize com sucesso. Cancelamento, troca de sessão, revogação, prazo expirado, callback duplicado ou falta de operação criptográfica não conferem autorização.
- A etapa nativa usa `BiometricPrompt` com `CryptoObject`, sem uma autorização global reutilizável. Se a biometria estiver indisponível, o PIN parental continua sendo o método de recuperação e gerenciamento.
- Referências: [Autenticação biométrica no Android](https://developer.android.com/identity/sign-in/biometric-auth), [chaves do Android KeyStore e autenticação por uso](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder#setUserAuthenticationParameters(int,%20int)).
 
## Recuperação de PIN

- Em Ajustes > Modo criança > Recuperação do PIN, gerar um código de 32 caracteres hexadecimais (128 bits aleatórios de `SecureRandom`), guardar fora do aparelho e confirmar a ativação com o PIN existente. A tela do código é protegida contra captura pelo Android; não salva o código na instância da tela nem o copia automaticamente.
- O código é exibido antes da ativação, não depois. Se o diálogo for cancelado ou o app sair de primeiro plano antes de ativar, um código anterior continua válido. A ativação confirmada substitui o anterior de forma atômica.
- O registro de credencial v3 mantém compatibilidade com registros v1 (sem recuperação) e v2 (com recuperação, sem biometria). Guarda apenas salt e verificador do código, separados do verificador do PIN por domínio criptográfico e selados com a chave HMAC do Android KeyStore. A gravação do registro é única.
- Recuperar exige o código e a confirmação de um novo PIN. A tentativa de recuperação tem contador persistido independente do PIN, com a mesma política monotônica de cooldown. Uma pausa do PIN não impede a recuperação legítima; erros do código não bloqueiam a autenticação normal por PIN.
- O sucesso troca o PIN, zera o contador da nova credencial, desativa a biometria parental e consome o código na mesma gravação. Não altera a sessão, sua lista de aplicativos, seu tempo ou sua revisão; o novo PIN deve autenticar uma ação separada. Em uma sessão ativa ou expirada, a opção Esqueci meu PIN está no gerenciamento.
- O código também pode ser revogado com o PIN atual, em estado sem sessão; trocar o PIN normalmente revoga o código. Após recuperar, gerá-lo novamente quando a sessão terminar.
- Se a chave HMAC ou o registro de credencial foi perdido/corrompido, o código não pode reconstruí-los. Sem código previamente ativado e sem PIN, não há recuperação garantida nem bypass automático. O aplicativo não guarda uma credencial em servidor nem envia o código por e-mail. Revogar/desinstalar a Guardsent pelo Android segue possível em aparelho não administrado.

## Uso e limites da integração

1. Em Ajustes > Modo criança, é possível configurar o PIN, selecionar a Guardsent Home como launcher, verificar as permissões e iniciar o monitoramento.
2. Selecionar os aplicativos permitidos, duração e modo contínuo ou uso efetivo. Confirmar a ação com o PIN parental. O uso efetivo acompanha o tempo de tela interativa e desbloqueada, não apenas o tempo dentro de um aplicativo.
3. Durante a sessão, a Guardsent Home mostra os apps permitidos e o tempo restante. Apps ocultos previamente continuam ocultos. Ao expirar, a lista de apps de uso comum fica restrita, inclusive os anteriormente permitidos.
4. O monitoramento também aplica a política parental aos aplicativos elegíveis abertos por outros caminhos. A sobreposição distingue a restrição parental do bloqueio comum e encaminha ao gerenciamento; autenticar um aplicativo individual não libera a restrição parental.
5. Para encerrar ou estender, confirmar o PIN parental ou, se explicitamente habilitada, a biometria forte. Uma sessão expirada continua exigindo gerenciamento. A tela de gerenciamento sinaliza monitoramento indisponível; ao retomar a Guardsent Home, o app tenta restaurar o serviço quando as permissões estão disponíveis.
6. Os avisos dependem das permissões de notificação do Android. O tempo e o estado são recuperados localmente mesmo sem internet.

Chamadas, configurações de recuperação e o launcher padrão do sistema precisam permanecer acessíveis. O usuário pode trocar de launcher, revogar permissões, parar ou desinstalar o aplicativo pelo Android. Em particular, a Guardsent não pode garantir bloqueio de todo o telefone, nem recuperação automática em todos os cenários de reinício ou encerramento forçado. Não é um modo quiosque nem substitui o Family Link ou um dispositivo gerenciado. Uma sessão com armazenamento inacessível deve conservar a restrição até recuperação explícita, sem redefinir a credencial automaticamente.

## Validação

- Testes unitários com armazenamento em memória, relógio injetado e regras de restrição independentes da seleção habitual.
- Testes instrumentados de credenciais em preferências e chave de teste isoladas no Android KeyStore, além de interface do launcher com estados de sessão simulados.
- Homologação física ainda necessária: Motorola Edge 60 Neo e Galaxy A15, reinício real, expiração durante biometria, atalhos de outros apps, revogação de permissões, alteração de relógio, serviço encerrado e TalkBack.
- Testes de migração v1/v2/v3, código de uso único, alteração/revogação, limitação de tentativas, falha na gravação final, perda de chave e preservação de sessão expirada; teste instrumentado de recuperação com Android KeyStore e preferências reais.
- Testes da política biométrica com chaves simuladas: configuração autenticada, falha de persistência, cancelamento, callback obsoleto, repetição, expiração, revogação e operação criptográfica vinculada. No Android, testar chave ausente e, quando houver biometria forte cadastrada, negativa de uso sem autenticação. Aprovação de digital real, cancelamento do prompt e invalidação por novo cadastro ainda exigem homologação física.
- Não publicar a função como bloqueio integral do dispositivo.

## Validação da versão em desenvolvimento

Os recursos acima descrevem o código desta branch, não necessariamente a release pública instalada. Avisos de tempo dependem da permissão de notificações, do estado do app, do canal Tempo do modo criança e de seu grupo. A interface sinaliza bloqueios e atualiza o estado ao voltar dos Ajustes. Sessões sem limite não emitem avisos de contagem.
