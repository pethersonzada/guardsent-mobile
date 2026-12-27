# Compatibilidade e validação

Esta matriz descreve a configuração desta branch e as evidências disponíveis, não uma garantia de funcionamento. Os testes físicos devem registrar modelo, versão Android, versão do Guardsent e resultado sem dados pessoais.

| Android | API | Situação nesta branch |
| --- | --- | --- |
| 10 a 13 | 29 a 33 | Instalação não suportada pelo `minSdk 34`. |
| 14 | 34 | Compatível com a configuração de build; validação física da candidata pendente. |
| 15 | 35 | Compatível com a configuração de build; validação física da candidata pendente. |
| 16 | 36 | Versão alvo do build; validação física da candidata pendente. |

A versão experimental 0.3.15-beta.1 foi testada no Motorola e gerou relatos de falhas, incluindo [permissões e bloqueio](https://github.com/pethersonzada/guardsent-mobile/issues/36) e [Guardsent Home](https://github.com/pethersonzada/guardsent-mobile/issues/37). Esses relatos não demonstram que a candidata posterior esteja corrigida em aparelho físico.

Priorizar Motorola Edge 60 Neo e Samsung Galaxy A15; registrar a versão real instalada em cada um. Em cada aparelho, verificar navegação por gestos e botões, escala de fonte, TalkBack, sensor biométrico, retomada do serviço, permissões, modo criança e atualização. Use os planos [Android 16](ANDROID_16_TEST_PLAN.md), [seleção e UX](SELECTION_AND_UX_TEST_PLAN.md) e [proteção contra desinstalação](protecao-contra-desinstalacao.md).

Testes instrumentados e unitários fornecem evidência automatizada, mas não substituem homologação física. Não reduzir `minSdk` apenas para ampliar a lista de versões: isso exige revisar APIs e testar os caminhos compatíveis.
