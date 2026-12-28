#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_REPOSITORY:?Repositório ausente}"
: "${GH_TOKEN:?Token de leitura ausente}"
: "${ANDROID_HOME:?Android SDK ausente}"
apk="${1:?APK ausente}"
apksigner="$ANDROID_HOME/build-tools/36.0.0/apksigner"
[[ -s "$apk" && -x "$apksigner" ]] || { echo '::error::APK ou apksigner indisponível.'; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
history="$(gh api --paginate "repos/$GITHUB_REPOSITORY/releases?per_page=100" --jq '.[] | select(.draft == false) | .tag_name')"
highest=0
highest_tag=''
while IFS= read -r old_tag; do
  [[ -n "$old_tag" ]] || continue
  [[ "$old_tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+(-beta\.[1-9][0-9]*)?$ ]] || { echo '::error::Tag histórica inválida.'; exit 1; }
  mkdir -p "$tmp/$old_tag"
  gh release download "$old_tag" --pattern release-metadata.json --dir "$tmp/$old_tag"
  code="$(jq -er '.versionCode | select(type == "number" and . > 0 and floor == .)' "$tmp/$old_tag/release-metadata.json")"
  if (( code > highest )); then highest="$code"; highest_tag="$old_tag"; fi
done <<< "$history"
[[ -n "$highest_tag" ]] || { echo '::error::Não há release anterior para verificar a identidade de assinatura.'; exit 1; }
old_apk="guardsent-$highest_tag.apk"
gh release download "$highest_tag" --pattern "$old_apk" --pattern "$old_apk.sha256" --dir "$tmp/$highest_tag"
(cd "$tmp/$highest_tag" && sha256sum -c "$old_apk.sha256")
"$apksigner" verify --verbose --print-certs "$tmp/$highest_tag/$old_apk" > "$tmp/previous.txt"
"$apksigner" verify --verbose --print-certs "$apk" > "$tmp/current.txt"
sed -n 's/.*certificate SHA-256 digest: //p' "$tmp/previous.txt" | sort > "$tmp/previous-cert.txt"
sed -n 's/.*certificate SHA-256 digest: //p' "$tmp/current.txt" | sort > "$tmp/current-cert.txt"
[[ -s "$tmp/previous-cert.txt" && -s "$tmp/current-cert.txt" ]] || { echo '::error::Certificado de assinatura ausente.'; exit 1; }
cmp -s "$tmp/previous-cert.txt" "$tmp/current-cert.txt" || { echo '::error::Certificado diferente da release anterior.'; exit 1; }
printf 'Assinatura corresponde à release %s.\n' "$highest_tag"
