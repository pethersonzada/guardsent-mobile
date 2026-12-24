# Como contribuir com a Guardsent

Obrigado pelo interesse em melhorar a Guardsent.

## Antes de começar

Leia o [README](README.md), [arquitetura](docs/ARCHITECTURE.md), [análise de concorrentes](docs/COMPETITIVE_ANALYSIS.md) e [checklist de UX](docs/UX_ROADMAP_CHECKLIST.md). Consulte issues abertas e descreva o problema antes de propor mudanças extensas.

## Ambiente

- JDK 17, Android SDK 36 e Gradle wrapper versionado.
- Kotlin, Jetpack Compose, Material 3 e testes unitários.
- `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`

## Pull requests

1. Abra ou referencie uma issue para bug, melhoria ou documentação.
2. Limite o escopo; explique problema, solução e riscos.
3. Inclua testes para mudanças de estado, autenticação, atualização e segurança.
4. Para UI, anexe capturas em tema claro/escuro, fontes ampliadas e diferentes tamanhos de tela quando possível.
5. Descreva testes realizados e o que não pôde ser testado em aparelho físico.
6. Não inclua credenciais, keystores, tokens ou dados pessoais.

## Git e autoria

Commits devem ter mensagens claras em português. Autor e committer devem ser humanos e identificados corretamente. **Não configurar workflows ou bots para criar commits.** A publicação assinada depende de ação manual e confirmação explícita. Nunca reescrever histórico ou usar force-push sem autorização do mantenedor.

## Segurança

Não publique detalhes exploráveis de vulnerabilidades críticas em issues públicas. Use as instruções de `SECURITY.md` para relato responsável.

## Código e licença

Contribuições devem ser originais ou cumprir as licenças aplicáveis. Não copie implementações de outros AppLocks sem atribuição e compatibilidade de licença.
