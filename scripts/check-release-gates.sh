#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_REPOSITORY:?Repositório ausente}"
: "${GITHUB_SHA:?SHA ausente}"
: "${GH_TOKEN:?Token de leitura ausente}"
p0="$(gh api --paginate "repos/$GITHUB_REPOSITORY/issues?state=open&labels=P0&per_page=100" --jq '.[] | select(.pull_request == null) | .number')"
if [[ -n "$p0" ]]; then
  printf '::warning::Issues P0 abertas: %s\n' "$(tr '\n' ' ' <<< "$p0")" >&2
  if [[ "${RELEASE_CHANNEL:-}" != experimental ]]; then
    printf '::error::Publicação estável bloqueada por P0 abertas.\n' >&2
    exit 1
  fi
fi
runs="$(gh api --paginate "repos/$GITHUB_REPOSITORY/actions/runs?head_sha=$GITHUB_SHA&per_page=100" \
  --jq '.workflow_runs[] | [.path, .head_sha, .status, (.conclusion // "pending"), (.run_number | tostring)] | @tsv')"
for workflow in .github/workflows/android-ci.yml .github/workflows/android-device-tests.yml; do
  latest="$(printf '%s\n' "$runs" | awk -F '\t' -v path="$workflow" -v sha="$GITHUB_SHA" \
    '$1 == path && $2 == sha && $5 > max { max=$5; result=$3 " " $4 } END { print result }')"
  [[ "$latest" == 'completed success' ]] || { printf '::error::Última execução de %s para o commit não está aprovada.\n' "$workflow" >&2; exit 1; }
done
printf 'CI e testes em dispositivo aprovados para este commit.\n'
