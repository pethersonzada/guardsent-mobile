# Análise de concorrentes e lacunas

Data: 24/12/2026. Comparação baseada nas funcionalidades publicamente descritas; não é auditoria de segurança do código de terceiros.

## AppLock de Pranav Purwar

Referências: https://github.com/PranavPurwar/AppLock e https://f-droid.org/packages/dev.pranav.applock/ .

| Recurso | Guardsent (atual) | AppLock (documentado publicamente) |
| --- | --- | --- |
| Bloqueio de aplicativos | Sim, via eventos de uso e sobreposição | Sim, com monitoramento e AccessibilityService |
| Biometria/PIN | BiometricPrompt nativo e credencial do Android | Biometria/PIN e opções adicionais |
| Proteção do próprio app | Sim, autenticação ao entrar | Verificar implementação atual do concorrente |
| Atualização | Atualizador interno via GitHub Releases com validação | Distribuição GitHub/F-Droid |
| Tempo de desbloqueio configurável | Não | Sim |
| Proteção contra desinstalação | Não implementada de forma efetiva | Anunciada; garantias dependem do Android |
| Interface | Compose/Material 3, reformulação em andamento | Material You/Material 3 Expressive |
| Ocultar apps do launcher | Não | Não confirmado |
| Filtragem de sites adultos | Não | Não confirmado |
| Telemetria e anúncios | Sem telemetria ou anúncios no código descrito | Declara não coletar dados/anúncios |

## Vantagens atuais da Guardsent

- Atualizador próprio com fluxo de validação de metadados, hash e assinatura.
- Máquina de estados com sessão de bloqueio e testes para rejeitar autenticações obsoletas.
- Experiência de diagnóstico imersivo e foco explícito em compatibilidade com Android 16.
- Interface e documentação em português brasileiro.

São diferenciais de implementação/experiência; não constituem prova de maior segurança ou superioridade global.

## Lacunas prioritárias

1. Refinar interface de Início, Bloquear, Ajustes e autenticação, com testes em dispositivos reais (#18–#22).
2. Corrigir confiabilidade de autenticação e atualização, incluindo erros HTTP 403 (#10, #16, #17).
3. Avaliar tempo de desbloqueio opcional sem reduzir a segurança por padrão.
4. Investigar proteção contra desinstalação, transparência das limitações e APIs oficiais (#8).
5. Preparar distribuição F-Droid com builds reproduzíveis, screenshots e política de privacidade.
6. Investigar modo criança, filtragem DNS e ocultação limitada a capacidades do sistema (#15, #23, #24).

## Outras referências

- MaxLock: https://github.com/Maxr1998/MaxLock
- AppLock-Revived: https://github.com/stellam-a/AppLock-Revived

Comparações adicionais exigem validação por versão e revisão das funcionalidades efetivas.

## Princípio de desenvolvimento

Implementar ideias com código próprio e identidade visual Guardsent. Documentar fontes de pesquisa; não copiar código, recursos visuais ou textos de terceiros sem cumprir licenças.
