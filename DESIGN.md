# Design da Guardsent

Este documento registra decisões de interface do aplicativo Android. A Guardsent é um bloqueador local, sem contas, publicidade ou dependência de servidor para proteger aplicativos. A interface deve informar o estado real da proteção e oferecer caminhos diretos para configurar, iniciar e interromper o monitoramento.

## Princípios

- Priorizar conteúdo e ações sobre decoração. Evitar cartões dentro de cartões, rótulos duplicados e informações repetidas por aplicativo.
- Preservar os componentes aprovados em testes de uso. O catálogo validado na versão 0.3.12 mantém busca, seleção pendente, salvar e descartar.
- Usar Material 3 nativo, áreas de toque adequadas e contraste verificável. Não reproduzir interfaces de outros aplicativos.
- Não prometer bloqueio, ocultação ou proteção contra desinstalação além das capacidades realmente disponíveis no Android.

## Aparência

O modo de iluminação e a paleta são preferências independentes, armazenadas localmente em `appearance`. O modo Sistema acompanha o Android; Claro e Escuro substituem essa escolha. A cor é aplicada imediatamente, inclusive nos contêineres e na autenticação de entrada.

| Paleta | Cor primária no modo claro |
| --- | --- |
| Violeta | `#6244B5` |
| Azul | `#245DAB` |
| Verde | `#216B50` |
| Terracota | `#99452D` |
| Grafite | `#505B68` |

Fundos neutros: `#F7F8FA` no claro e `#121316` no escuro. No escuro, a cor primária é interpolada com branco; os contêineres seguem a paleta, sem herdar cores violetas nas funções secundárias e terciárias. As cores de erro permanecem com a função semântica do Material 3. Os pares principais de texto/contêiner e cor/contracor das cinco paletas nos modos claro e escuro foram avaliados numericamente na revisão de 24/12/2026; o menor contraste calculado foi 6,40:1. Isso não substitui a avaliação de cada tela e estado de controle.

A página Aparência apresenta modos e paletas em grupos de seleção única, amostras das cores e estado selecionado acessível. A entrada em Ajustes usa o ícone de pincel.

## Navegação e componentes

- **Início:** um resumo contextual do monitoramento, uma ação principal e lista vertical completa dos aplicativos selecionados. A tela usa uma única lista virtualizada; não há carrossel ou limite de oito itens.
- **Bloquear:** preservar o catálogo, a busca e o fluxo de confirmação de alterações. O monitoramento utiliza a seleção salva, não o rascunho.
- **Ajustes:** agrupamento de segurança, aparência e atualizações, seguido de sobre e suporte. Linhas de navegação têm altura mínima de 76 dp, ícones de 26 dp e texto que pode ocupar mais de uma linha.
- **Subpáginas:** manter Ajustes selecionado na navegação inferior e retornar pela seta do cabeçalho ou pelo botão Voltar do Android.
- **Autenticação:** manter a biometria e o PIN do Android, com informações posicionadas para evitar conflito com o prompt do sistema. A proteção e os fluxos de autenticação não devem mudar por causa de personalização visual.
- **Atualizações:** ação principal contextual e configuração de atualização automática separada; manter segurança de instalação e assinatura.

## Critérios para homologação

- Testar no Motorola Edge 60 Neo (Android 16), Galaxy A15 e em uma tela estreita, com fonte padrão e ampliada.
- Verificar cada combinação de modo e paleta; reiniciar o app e confirmar persistência, modo do sistema, contraste das barras e legibilidade da autenticação.
- Verificar Ajustes e telas secundárias com TalkBack, foco, rótulos, retorno por gesto/botão e áreas de toque.
- Testar Início com zero, um, oito e mais de oito aplicativos, nomes longos e aplicativo selecionado que já não aparece no catálogo.
- Validar início/parada do monitoramento, revogação de permissões, biometria e salvar/descartar da seleção, inclusive com monitoramento ativo.
- Executar CI no commit candidato e instalar APK de release assinado com a chave persistente antes de considerar a interface homologada.

## Guardsent Home

- O Android fornece o wallpaper original, incluindo wallpapers animados. A janela transparente usa apenas uma camada escura translúcida para preservar o contraste, com barras nativas claras.
- Relógio e data usam formato local do sistema, indicador de sessão infantil usa o tempo persistido (sem progresso inventado em sessões antigas), aplicativos em grade responsiva com ícones instalados e rótulos, busca inferior e acesso ao painel protegido pelo ícone de escudo.
- A troca voluntária de launcher mantém a autenticação existente. A tela de bloqueio não faz parte deste redesenho.
- Homologação: wallpaper claro/escuro/animado, busca com teclado e fonte grande, retrato/paisagem, sessão limitada/ilimitada/expirada, ocultar e restaurar Configurações, reiniciar o telefone e acesso de recuperação.

## Ocultação de aplicativos

Bloquear a abertura e ocultar o ícone do launcher são operações distintas. A Guardsent não deve apresentar um interruptor de ocultação do sistema sem um mecanismo efetivo e reversível. A investigação da ocultação real está nas issues #15 e #24. A seleção na Guardsent Home inclui o aplicativo Configurações resolvido pelo Android, retirando seu ícone da grade e da busca sem alterar a política de bloqueio ou impedir rotas externas e de recuperação. A ocultação é uma preferência de apresentação exclusiva do launcher, não uma garantia de privacidade no Android.

## Rastreabilidade

- Ajustes e personalização: #19 e #26.
- Catálogo e alterações pendentes: #21.
- Tela inicial: #22.
- Revisão candidata: `00da5549dda3c825fee7aec49dcfec609375ebc4`.

A homologação visual em dispositivos físicos permanece pendente.
