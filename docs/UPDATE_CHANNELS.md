# Canais de atualização

A distribuição continua pelo GitHub Releases, com o mesmo package `com.guardsent.app`, certificado de assinatura e formato de metadados.

- **Estável (padrão):** consulta `/releases/latest` e aceita somente tags `vX.Y.Z` publicadas como releases normais.
- **Experimental (adesão explícita):** também consulta as 20 releases mais recentes do repositório, aceita prereleases `vX.Y.Z-beta.N` e escolhe a versão com maior VersionCode entre as candidatas compatíveis. Rascunhos e tags incoerentes com o tipo da release são descartados.
- Trocar de canal invalida a seleção, os downloads em cache e resultados de verificações iniciadas no canal anterior. O Worker usa a mesma preferência.
- Voltar ao estável não desfaz uma instalação experimental. É necessário aguardar uma release estável com VersionCode superior. Não há downgrade automático.
- A instalação exige ação do usuário. O APK precisa corresponder ao SHA-256 publicado, package, VersionCode, VersionName e certificado do aplicativo instalado.

## Publicação

Use **Actions → Publish signed Android release → Run workflow** e confirme com `PUBLICAR`. Escolha a branch no seletor e informe canal, VersionName e VersionCode. Não publique enquanto houver P0 sem correção ou validação suficiente.

- **Experimental:** escolha uma branch diferente de `main`, canal `experimental` e versão `X.Y.Z-beta.N`. A publicação é uma pré-release pública e não se torna Latest.
- **Estável:** escolha `main`, canal `stable` e versão `X.Y.Z`. A publicação é uma release estável pública.

O mesmo workflow assina e publica. O fluxo antigo de APK assinado privado foi removido. Antes da assinatura e novamente antes da publicação, o workflow verifica o canal, a branch remota, o SHA do checkout e a versão. Uma atualização da branch durante a execução cancela o processo; execute novamente no novo commit. O VersionCode é global e deve superar o de todas as releases e rascunhos com metadados. Antes de assinar e publicar, o workflow exige CI e testes instrumentados aprovados para o mesmo commit e nenhuma issue P0 aberta; falhas de consulta bloqueiam a publicação. Versões, tags ou códigos já utilizados não podem ser reaproveitados.

São necessários os quatro Secrets de assinatura já existentes e o token de publicação `GUARDSENT_RELEASE_TOKEN`, pertencente a `pethersonzada`. O workflow verifica package, versão, assinatura, certificado contra a release anterior, SHA-256, tipo da release, tag, commit e cópia publicada. O arquivo `release-metadata.json` registra canal, ref e commit de origem. Nenhum workflow cria commits. Nunca exponha os valores dos Secrets.

A tag é criada atomicamente antes da release. Se o processo falhar depois dessa etapa, a tag pode permanecer sem release: investigue antes de qualquer limpeza manual. A geração automática de uma nova chave e a exclusão ou substituição automática de tags e releases existentes estão desativadas. A trava de concorrência cobre execuções deste workflow; publicações externas simultâneas exigem coordenação do mantenedor.

Essas regras entrarão em vigor na `main` somente após integração autorizada do PR. Uma validação local da matriz de canais está disponível com `bash scripts/test-release-policy.sh`.

## Homologação

1. Atualizar a partir de uma versão pública assinada, preservando configurações e proteção.
2. Confirmar que o canal estável ignora prereleases.
3. Ativar experimental, verificar a versão candidata e instalar com consentimento.
4. Voltar ao estável antes e depois do download; confirmar que não resta APK experimental pronto para instalar.
5. Simular resposta atrasada do Worker durante a troca de canal.
6. Verificar que uma versão de menor ou igual VersionCode não é oferecida.
7. Confirmar que o canal sobrevive à reinicialização e que a verificação periódica respeita a escolha.
8. Homologar no Motorola Edge 60 Neo e Galaxy A15.
