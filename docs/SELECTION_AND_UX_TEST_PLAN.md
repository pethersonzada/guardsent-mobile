# Plano de validação: seleção de apps e ajustes

Atualizado em 24/12/2026. Aplicável ao código em desenvolvimento após o commit `868539a`. Não equivale a teste físico concluído.

## Seleção com Salvar e Descartar (#21)

| Cenário | Passos | Resultado esperado |
| --- | --- | --- |
| Selecionar sem salvar | Abrir Bloquear, marcar app e navegar para outra aba | Nenhuma alteração persistida; ao retornar, a seleção salva é restaurada |
| Salvar | Marcar app e tocar Salvar alterações | App permanece selecionado após fechar e reabrir Guardsent |
| Descartar | Alterar seleção e tocar Descartar | Lista volta à seleção persistida |
| Pesquisar | Filtrar por nome/pacote e marcar um resultado | Seleção pendente é mantida ao limpar busca |
| Remover proteção | Desmarcar app protegido e salvar | Monitoramento deixa de bloquear o app removido |
| Serviço ativo | Salvar alterações durante monitoramento | Máquina de proteção atualiza sem liberar sessões obsoletas |
| Falha de gravação | Simular falha em SharedPreferences | Exibir erro; não atualizar lista nem máquina em memória |
| App crítico | Tentar incluir pacote do sistema/launcher | Filtro impede proteção de componentes essenciais |
| Acessibilidade | TalkBack, escala de fonte 200%, navegação por teclado | Itens e ações têm rótulos claros, botões alcançáveis |
| Tela pequena | Resolução compacta e teclado de pesquisa aberto | Salvar/Descartar permanecem acessíveis |

**Limitação conhecida:** sair da tela com alterações pendentes descarta silenciosamente. Antes de concluir #21, adicionar confirmação ou aviso explícito de descarte.

## Ajustes compactos (#19)

- Alternar Sistema, Claro e Escuro; fechar e reabrir, verificando persistência.
- Validar contraste e estados selecionados com TalkBack.
- Testar largura de 320 dp, fonte 200%, modo paisagem e tela grande. Se os chips cortarem rótulos, permitir adaptação de layout.
- Entrar em Atualizações pela linha compacta; voltar e verificar estado preservado.
- Confirmar que Sobre e Diagnóstico continuam acessíveis.

## Autenticação (#18)

- Motorola Edge 60 Neo (sensor sob a tela): o prompt do Android não deve cobrir título e CTA essenciais da Guardsent.
- Galaxy A15 (sensor lateral): verificar alinhamento, foco e instruções sem presumir posição do sensor.
- Testar biometria, PIN, cancelamento, erro, tela girada, gestos, navegação por três botões e fonte ampliada.
- Nunca desenhar teclado próprio para capturar credenciais. Usar BiometricPrompt.

## Evidência necessária

Para cada teste registrar: versão, commit, modelo, Android, navegação por gestos/botões, escala de fonte, resultado, screenshot sem dados pessoais e issue correspondente.

CI executa compilação, testes e lint; testes de hardware precisam de evidência separada.
