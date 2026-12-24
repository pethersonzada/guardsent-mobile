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
