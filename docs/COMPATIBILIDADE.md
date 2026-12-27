# Compatibilidade e validação

Esta matriz descreve a configuração desta branch e as evidências disponíveis, não uma garantia de funcionamento. Os testes físicos devem registrar modelo, versão Android, versão do Guardsent e resultado sem dados pessoais.

- Android 10 a 13, APIs 29 a 33: instalação não suportada pelo `minSdk 34`.
- Android 14, API 34: compatível com a configuração de build; validação física da candidata pendente.
- Android 15, API 35: compatível com a configuração de build; validação física da candidata pendente.
- Android 16, API 36: versão alvo do build; validação física da candidata pendente.

A versão experimental 0.3.15-beta.1 foi testada no Motorola e gerou relatos de falhas, incluindo [permissões e bloqueio](https://github.com/pethersonzada/guardsent-mobile/issues/36) e [Guardsent Home](https://github.com/pethersonzada/guardsent-mobile/issues/37). Esses relatos não demonstram que a candidata posterior esteja corrigida em aparelho físico.

Priorizar Motorola Edge 60 Neo e Samsung Galaxy A15; registrar a versão real instalada em cada um. Em cada aparelho, verificar navegação por gestos e botões, escala de fonte, TalkBack, sensor biométrico, retomada do serviço, permissões, modo criança e atualização. Use os planos [Android 16](ANDROID_16_TEST_PLAN.md), [seleção e UX](SELECTION_AND_UX_TEST_PLAN.md) e [proteção contra desinstalação](protecao-contra-desinstalacao.md).

Testes instrumentados e unitários fornecem evidência automatizada, mas não substituem homologação física. Não reduzir `minSdk` apenas para ampliar a lista de versões: isso exige revisar APIs e testar os caminhos compatíveis.
