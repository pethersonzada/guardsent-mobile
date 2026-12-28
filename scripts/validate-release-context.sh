#!/usr/bin/env bash
set -euo pipefail

fail() { printf '::error::%s\n' "$*" >&2; exit 1; }
: "${GITHUB_REF:?GITHUB_REF ausente}"
: "${GITHUB_SHA:?GITHUB_SHA ausente}"
: "${RELEASE_CHANNEL:?Canal ausente}"
: "${INPUT_VERSION_NAME:?VersionName ausente}"
: "${INPUT_VERSION_CODE:?VersionCode ausente}"

[[ ${GITHUB_REF_TYPE:-} == branch && "$GITHUB_REF" == refs/heads/* ]] || fail 'Escolha uma branch; tags e pull requests não são permitidos.'
git check-ref-format "$GITHUB_REF" >/dev/null || fail 'Nome da branch inválido.'
case "$RELEASE_CHANNEL" in
  experimental)
    [[ "$GITHUB_REF" != refs/heads/main ]] || fail 'Experimental exige branch diferente de main.'
    [[ "$INPUT_VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+-beta\.[1-9][0-9]*$ ]] || fail 'Versão experimental deve usar X.Y.Z-beta.N.'
    ;;
  stable)
    [[ "$GITHUB_REF" == refs/heads/main ]] || fail 'Estável exige a branch main.'
    [[ "$INPUT_VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail 'Versão estável deve usar X.Y.Z.'
    ;;
  *) fail 'Canal inválido.' ;;
esac
[[ ${#INPUT_VERSION_NAME} -le 100 ]] || fail 'VersionName excede o limite.'
[[ "$INPUT_VERSION_CODE" =~ ^[1-9][0-9]{0,9}$ ]] || fail 'VersionCode deve ser inteiro positivo sem zeros à esquerda.'
(( 10#$INPUT_VERSION_CODE <= 2100000000 )) || fail 'VersionCode excede o limite Android.'
[[ "$GITHUB_SHA" =~ ^[a-f0-9]{40}$ ]] || fail 'SHA inválido.'
[[ "$(git rev-parse HEAD)" == "$GITHUB_SHA" ]] || fail 'O checkout não corresponde ao commit da execução.'
git diff --quiet HEAD -- || fail 'Arquivos versionados foram alterados após o checkout.'
remote_line="$(git ls-remote --exit-code origin "$GITHUB_REF")" || fail 'Não foi possível verificar a branch remota.'
remote_sha="${remote_line%%$'\t'*}"
[[ "$remote_sha" == "$GITHUB_SHA" ]] || fail 'A branch mudou desde o início; execute novamente no commit atual.'
printf 'Canal %s, branch %s e commit %s validados.\n' "$RELEASE_CHANNEL" "$GITHUB_REF" "$GITHUB_SHA"
