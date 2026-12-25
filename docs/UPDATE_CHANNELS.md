# Canais de atualização

A distribuição continua pelo GitHub Releases, com o mesmo package `com.guardsent.app`, certificado de assinatura e formato de metadados.

- **Estável (padrão):** consulta `/releases/latest` e aceita somente tags `vX.Y.Z` publicadas como releases normais.
- **Experimental (adesão explícita):** também consulta as 20 releases mais recentes do repositório, aceita prereleases `vX.Y.Z-beta.N` e escolhe a versão com maior VersionCode entre as candidatas compatíveis. Rascunhos e tags incoerentes com o tipo da release são descartados.
- Trocar de canal invalida a seleção, os downloads em cache e resultados de verificações iniciadas no canal anterior. O Worker usa a mesma preferência.
- Voltar ao estável não desfaz uma instalação experimental. É necessário aguardar uma release estável com VersionCode superior. Não há downgrade automático.
- A instalação exige ação do usuário. O APK precisa corresponder ao SHA-256 publicado, package, VersionCode, VersionName e certificado do aplicativo instalado.

## Publicação

Use o workflow **Publish signed Android release** na main, com confirmação `PUBLICAR`.

Para uma versão experimental, selecione `experimental` e informe VersionName (por exemplo, `0.3.15-beta.1`) e VersionCode inteiro superior a todos os publicados. O workflow cria uma prerelease, sem promover a versão experimental a Latest. A release estável pode usar os valores do Gradle ou um par de valores explicitamente informado. O VersionCode é global entre os canais.

O workflow não cria commits. O token pessoal de publicação deve pertencer a `pethersonzada`; a verificação do login ocorre antes de criar a release. As chaves de assinatura não mudam.

## Homologação

1. Atualizar a partir de uma versão pública assinada, preservando configurações e proteção.
2. Confirmar que o canal estável ignora prereleases.
3. Ativar experimental, verificar a versão candidata e instalar com consentimento.
4. Voltar ao estável antes e depois do download; confirmar que não resta APK experimental pronto para instalar.
5. Simular resposta atrasada do Worker durante a troca de canal.
6. Verificar que uma versão de menor ou igual VersionCode não é oferecida.
7. Confirmar que o canal sobrevive à reinicialização e que a verificação periódica respeita a escolha.
8. Homologar no Motorola Edge 60 Neo e Galaxy A15.
