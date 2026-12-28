#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_REPOSITORY:?Repositório ausente}"
: "${INPUT_VERSION_NAME:?VersionName ausente}"
: "${INPUT_VERSION_CODE:?VersionCode ausente}"
: "${GH_TOKEN:?Token de leitura ausente}"
tag="v$INPUT_VERSION_NAME"
remote_tags="$(git ls-remote --tags origin "refs/tags/$tag")" || { echo '::error::Não foi possível verificar tags remotas.'; exit 1; }
[[ -z "$remote_tags" ]] || { echo '::error::A tag solicitada já existe.'; exit 1; }
history="$(gh api --paginate "repos/$GITHUB_REPOSITORY/releases?per_page=100" --jq '.[] | select(.draft == false) | .tag_name')"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
while IFS= read -r old_tag; do
  [[ -n "$old_tag" ]] || continue
  [[ "$old_tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-beta\.[1-9][0-9]*)?$ ]] || { echo "::error::Tag histórica fora do padrão: $old_tag"; exit 1; }
  mkdir -p "$tmp/$old_tag"
  gh release download "$old_tag" --pattern release-metadata.json --dir "$tmp/$old_tag"
  old_code="$(jq -er '.versionCode | select(type == "number" and . > 0 and floor == .)' "$tmp/$old_tag/release-metadata.json")"
  (( 10#$INPUT_VERSION_CODE > old_code )) || { echo "::error::VersionCode não supera o publicado em $old_tag."; exit 1; }
done <<< "$history"
printf 'Tag inédita e VersionCode superior às releases publicadas.\n'
