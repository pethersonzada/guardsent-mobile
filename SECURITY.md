# Política de segurança

## Escopo

A Guardsent é um aplicativo experimental de proteção de acesso a apps Android. O monitoramento por eventos de uso e sobreposição não oferece as garantias de uma política de segurança aplicada pelo sistema operacional.

## Reportar vulnerabilidades

Para problemas de segurança que permitam burlar bloqueio, acessar informações sensíveis ou comprometer a atualização, prefira a opção **Report a vulnerability** em GitHub → Security → Advisories deste repositório, se habilitada. Se indisponível, solicite ao mantenedor um canal privado antes de divulgar detalhes técnicos.

Não envie PIN, senhas, APKs modificados com dados pessoais ou informações bancárias.

## Princípios

- Não receber impressão digital nem credencial do dispositivo; essa autenticação pertence ao Android. O PIN parental do modo criança é digitado no app e verificado localmente, sem persistir o PIN em texto claro.
- Rejeitar sessões obsoletas e não liberar app após cancelamento.
- Validar origem, integridade, pacote, versão e certificado de APKs de atualização.
- Evitar promessas de proteção absoluta, ocultação universal ou anti-desinstalação impossível em apps comuns.
- Não publicar chaves de assinatura ou segredos em issues e logs.

## Testes recomendados

Troca rápida de apps, rotação, revogação de permissões, reinício do serviço, cancelamento de biometria, instalação de APK alterado, download interrompido, HTTP 403 e diferentes versões de Android.

## Aplicativos recentes

A Guardsent desativa as prévias de suas Activities principais e do launcher e usa `FLAG_SECURE` nas janelas de bloqueio, autenticação e diagnóstico. Ela não controla snapshots de tarefas de outros aplicativos: conteúdo protegido pode aparecer na visão de recentes, mesmo quando o retorno ao app exige nova autenticação. A homologação física deve verificar a troca de tarefas, cancelamento e retorno a aplicativos protegidos. Essas medidas não equivalem ao gerenciamento integral do dispositivo.
