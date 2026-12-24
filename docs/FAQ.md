# Perguntas frequentes

## A Guardsent esconde aplicativos do celular?

Ainda não. O bloqueio exige autenticação ao abrir um aplicativo escolhido. Ocultar o ícone de outro app no launcher padrão não é uma capacidade universal concedida a aplicativos Android comuns. Estudos: issues #15 e #24.

## Ela protege contra roubo?

Pode adicionar uma barreira de acesso, mas não garante proteção contra uma pessoa com controle do aparelho desbloqueado. Use bloqueio de tela forte, recursos antifurto do Android e segurança própria dos bancos.

## Por que precisa de acesso ao uso e sobreposição?

O acesso ao uso permite observar mudanças de aplicativo em primeiro plano; a sobreposição cobre o aplicativo selecionado até a autenticação. São permissões sensíveis concedidas manualmente. O Android pode limitar execução em segundo plano.

## A biometria é armazenada pela Guardsent?

Não. A autenticação é realizada pelo sistema Android via BiometricPrompt. A Guardsent não recebe nem armazena a impressão digital ou o PIN.

## Por que aparece uma barra colorida ou a biometria demora?

Eventos de uso e abertura de telas são assíncronos. Em alguns aparelhos o Android pode atrasar a detecção, mostrar brevemente elementos do app subjacente ou restringir abertura automática da tela biométrica. Relate modelo, Android e versão na issue #10 ou #16.

## Como atualizar?

Use Ajustes → Atualizações ou a página oficial de releases. A instalação depende de confirmação do Android. Se surgir HTTP 403, a consulta à API ou ao arquivo da release pode ter sido recusada; veja issue #17. Não desative verificações de integridade para contornar o erro.

## Por que o app não inicia o monitoramento?

Confira acesso ao uso, sobreposição, restrições de bateria e se o monitoramento foi iniciado. Nem todos os fabricantes usam os mesmos nomes de menus.

## A Guardsent filtra pornografia ou tem modo criança?

Ainda não. Esses recursos estão em estudo na issue #23. Nenhum filtro de DNS garante bloqueio completo de todos os sites e aplicativos.

## Existe versão para iOS?

Não. Um estudo futuro está registrado na issue #25, sujeito às APIs e permissões da Apple.

## Como contribuir?

Leia [CONTRIBUTING.md](../CONTRIBUTING.md), abra uma issue com passos de reprodução e envie um pull request. Consulte [SECURITY.md](../SECURITY.md) para vulnerabilidades.
