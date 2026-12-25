# Homologação das melhorias de interface e atualização

Escopo: issues #19, #20, #21 e #22. Referência inicial: CI #219 aprovado. Release pública 0.3.11 permanece inalterada.

## Procedimento

Usar dispositivo Android 14 ou superior, build de teste compatível com a assinatura instalada e dados de teste. Registrar modelo, Android, commit, escala de fonte, resultado e evidência de cada cenário. Não substituir a instalação pessoal sem autorização.

| Issue | Cenário | Resultado esperado | Resultado |
| --- | --- | --- | --- |
| #19 | Ajustes em tela pequena, fontes padrão e ampliadas, temas claro e escuro | Sem cortes; opções legíveis e navegáveis | Pendente |
| #19 | Sobre, links e diagnóstico imersivo | Links corretos e teste acessível | Pendente |
| #20 | Sem atualização, offline, HTTP 403/429 | Estado e ação de recuperação coerentes | Pendente |
| #20 | Download incompleto, cancelado ou APK inválido | Sem instalação; nova tentativa disponível | Pendente |
| #20 | APK válido, rotação, retorno da permissão de instalação | APK revalidado; confirmação pelo Android | Pendente |
| #20 | Toques repetidos e alteração de release durante validação | Sem operações duplicadas ou instalação de arquivo incompatível | Pendente |
| #20 | Desativar verificação automática e reabrir | Sem consulta automática; verificação manual disponível | Pendente |
| #21 | Editar seleção, pesquisar, rotacionar e reautenticar | Rascunho preservado; proteção anterior intacta até salvar | Pendente |
| #21 | Navegar com alterações e escolher salvar, descartar ou continuar | Cada ação respeita a decisão do usuário | Pendente |
| #21 | Alterar seleção com monitoramento ativo e permissões revogadas | Estado real coerente com permissões e seleção confirmada | Pendente |
| #22 | Zero, um e vários apps; Ver mais e edição | Resumo limitado, lista completa acessível e estados corretos | Pendente |
| #22 | TalkBack, rolagem horizontal e fontes ampliadas | Elementos identificáveis e operáveis | Pendente |

## Evidências e encerramento

Anexar capturas antes/depois de Ajustes e Home, registrar falhas com passos de reprodução e vincular os commits corretivos. Não marcar cenários como aprovados apenas pelo CI. Encerrar cada issue somente após seus critérios serem comprovados. Não publicar release antes da homologação e autorização.

## Regressões posteriores à versão 0.3.14 (issues #32, #33 e #34)

| Issue | Cenário | Resultado esperado | Resultado |
| --- | --- | --- | --- |
| #34 | Ajustes > Aparência > Início > Ajustes | Retorna a Aparência, preservando a seção | Pendente em aparelho físico |
| #34 | Ajustes > Atualizações > Início > Ajustes | Retorna a Atualizações | Pendente em aparelho físico |
| #34 | Tocar na aba Ajustes quando uma subseção já está aberta | Permanece na subseção | Pendente em aparelho físico |
| #34 | Tela de Atualizações com changelog longo e fonte ampliada | Conteúdo rola; ações Verificar/Baixar/Instalar e Cancelar download ficam acessíveis no rodapé | Pendente em aparelho físico |
| #32 | Selecionar Experimental, fechar e reabrir o aplicativo | Canal experimental permanece selecionado sem pedir nova confirmação | Teste instrumentado aprovado em 8c71d7d; aparelho físico pendente |
| #33 | Selecionar apps ocultos mantendo outro launcher como padrão | Aviso explícito de que a seleção não oculta ícones nesse launcher | Pendente em aparelho físico |
| #33 | Ativar Guardsent Home, ocultar e depois restaurar aplicativos | Ícones somem apenas na Guardsent Home e reaparecem após restaurar | Pendente em aparelho físico |

Os workflows Android CI e Android 16 devem ser consultados pelo SHA **final** da candidata; execução cancelada por substituição de commit não é aprovação nem reprovação. Registrar URL e conclusão de cada workflow antes de distribuir APK. Não confundir teste instrumentado com homologação visual e funcional em aparelho físico.
