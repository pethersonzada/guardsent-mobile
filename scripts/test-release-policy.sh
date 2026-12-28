#!/usr/bin/env bash
set -euo pipefail
policy="$(cd "$(dirname "$0")" && pwd)/validate-release-context.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
git init -q --bare "$tmp/origin.git"
git init -q -b main "$tmp/work"
git -C "$tmp/work" config user.name 'Teste'
git -C "$tmp/work" config user.email 'teste@example.invalid'
git -C "$tmp/work" remote add origin "$tmp/origin.git"
printf 'teste\n' > "$tmp/work/file"
git -C "$tmp/work" add file
git -C "$tmp/work" commit -qm 'Base'
git -C "$tmp/work" push -q origin main
git -C "$tmp/work" checkout -qb 'feature/teste'
printf 'branch\n' >> "$tmp/work/file"
git -C "$tmp/work" commit -qam 'Branch'
git -C "$tmp/work" push -q origin 'feature/teste'
branch_sha="$(git -C "$tmp/work" rev-parse HEAD)"
main_sha="$(git -C "$tmp/work" rev-parse main)"
run_policy() {
  (cd "$tmp/work" && GITHUB_REF_TYPE="$1" GITHUB_REF="$2" GITHUB_SHA="$3" \
    RELEASE_CHANNEL="$4" INPUT_VERSION_NAME="$5" INPUT_VERSION_CODE="$6" bash "$policy" >/dev/null 2>&1)
}
expect_pass() { if ! run_policy "$@"; then printf 'Deveria aceitar: %s\n' "$*"; exit 1; fi; }
expect_fail() { if run_policy "$@"; then printf 'Deveria rejeitar: %s\n' "$*"; exit 1; fi; }
expect_pass branch refs/heads/feature/teste "$branch_sha" experimental 1.2.3-beta.1 42
expect_fail branch refs/heads/feature/teste "$branch_sha" stable 1.2.3 42
expect_fail branch refs/heads/feature/teste "$branch_sha" experimental 1.2.3 42
expect_fail tag refs/tags/v1.2.3-beta.1 "$branch_sha" experimental 1.2.3-beta.1 42
expect_fail branch refs/heads/feature/teste "$main_sha" experimental 1.2.3-beta.1 42
expect_fail branch refs/heads/feature/teste "$branch_sha" experimental 1.2.3-beta.1 2100000001
printf 'novo commit\n' >> "$tmp/work/file"
git -C "$tmp/work" commit -qam 'Novo commit'
git -C "$tmp/work" push -q origin 'feature/teste'
git -C "$tmp/work" checkout -q --detach "$branch_sha"
expect_fail branch refs/heads/feature/teste "$branch_sha" experimental 1.2.3-beta.1 42
git -C "$tmp/work" checkout -q main
expect_pass branch refs/heads/main "$main_sha" stable 1.2.3 43
expect_pass branch refs/heads/main "$main_sha" experimental 1.2.3-beta.1 43
expect_fail branch refs/heads/main "$main_sha" stable 1.2.3-beta.1 43
printf 'alterado\n' >> "$tmp/work/file"
expect_fail branch refs/heads/main "$main_sha" stable 1.2.3 43
git -C "$tmp/work" checkout -q -- file
mkdir -p "$tmp/bin"
cat > "$tmp/bin/gh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
if [[ "$1" == api ]]; then
  [[ "${HISTORY_SCENARIO:-ok}" != api_error ]] || exit 1
  case "$*" in
    *issues\?*)
      if [[ "${GATE_SCENARIO:-ok}" == p0 ]]; then printf '62\n'; fi
      ;;
    *actions/runs\?*)
      printf '.github/workflows/android-ci.yml\t%s\tcompleted\tsuccess\t1\n' "$GITHUB_SHA"
      if [[ "${GATE_SCENARIO:-ok}" != missing ]]; then
        printf '.github/workflows/android-device-tests.yml\t%s\tcompleted\tsuccess\t2\n' "$GITHUB_SHA"
      fi
      if [[ "${GATE_SCENARIO:-ok}" == failed ]]; then
        printf '.github/workflows/android-ci.yml\t%s\tcompleted\tfailure\t3\n' "$GITHUB_SHA"
      fi
      ;;
    *) printf 'v1.2.2\n' ;;
  esac
elif [[ "$1" == release && "$2" == download ]]; then
  arguments="$*"
  while [[ $# -gt 0 && "$1" != --dir ]]; do shift; done
  [[ $# -ge 2 ]] || exit 1
  if [[ "${HISTORY_SCENARIO:-ok}" == missing ]]; then exit 1; fi
  if [[ "$arguments" == *release-metadata.json* ]]; then
    printf '{"versionCode":41}\n' > "$2/release-metadata.json"
  else
    printf 'apk anterior' > "$2/guardsent-v1.2.2.apk"
    (cd "$2" && sha256sum guardsent-v1.2.2.apk > guardsent-v1.2.2.apk.sha256)
  fi
else
  exit 1
fi
MOCK
chmod +x "$tmp/bin/gh"
history_policy="$(dirname "$policy")/check-release-history.sh"
run_history() {
  (cd "$tmp/work" && PATH="$tmp/bin:$PATH" GH_TOKEN=mock GITHUB_REPOSITORY=example/repo \
    INPUT_VERSION_NAME=1.2.3 INPUT_VERSION_CODE="$1" HISTORY_SCENARIO="$2" bash "$history_policy" >/dev/null 2>&1)
}
run_history 42 ok || { echo 'Histórico válido rejeitado.'; exit 1; }
if run_history 41 ok; then echo 'Código repetido aceito.'; exit 1; fi
if run_history 42 api_error; then echo 'Falha da API aceita.'; exit 1; fi
if run_history 42 missing; then echo 'Metadados ausentes aceitos.'; exit 1; fi
gate_policy="$(dirname "$policy")/check-release-gates.sh"
run_gate() {
  (cd "$tmp/work" && PATH="$tmp/bin:$PATH" GH_TOKEN=mock GITHUB_REPOSITORY=example/repo \
    GITHUB_SHA="$main_sha" RELEASE_CHANNEL=experimental GATE_SCENARIO="$1" bash "$gate_policy" >/dev/null 2>&1)
}
run_gate ok || { echo 'Portões válidos rejeitados.'; exit 1; }
run_gate p0 || { echo 'P0 aberta bloqueou a versão experimental.'; exit 1; }
if run_gate missing; then echo 'Teste instrumentado ausente foi aceito.'; exit 1; fi
if run_gate failed; then echo 'CI mais recente com falha foi aceito.'; exit 1; fi
mkdir -p "$tmp/sdk/build-tools/36.0.0"
cat > "$tmp/sdk/build-tools/36.0.0/apksigner" <<'SIGNER'
#!/usr/bin/env bash
set -euo pipefail
if [[ "${CERT_SCENARIO:-same}" == mismatch && "$*" == *current.apk* ]]; then
  printf 'Signer #1 certificate SHA-256 digest: different\n'
else
  printf 'Signer #1 certificate SHA-256 digest: matching\n'
fi
SIGNER
chmod +x "$tmp/sdk/build-tools/36.0.0/apksigner"
printf 'apk atual' > "$tmp/current.apk"
certificate_policy="$(dirname "$policy")/verify-signing-certificate.sh"
run_certificate() {
  (cd "$tmp/work" && PATH="$tmp/bin:$PATH" GH_TOKEN=mock GITHUB_REPOSITORY=example/repo \
    ANDROID_HOME="$tmp/sdk" CERT_SCENARIO="$1" bash "$certificate_policy" "$tmp/current.apk" >/dev/null 2>&1)
}
run_certificate same || { echo 'Certificado correspondente rejeitado.'; exit 1; }
if run_certificate mismatch; then echo 'Certificado incompatível aceito.'; exit 1; fi
git -C "$tmp/work" tag v1.2.3
git -C "$tmp/work" push -q origin v1.2.3
if run_history 42 ok; then echo 'Tag existente aceita.'; exit 1; fi
printf 'Política de assinatura e publicação: cenários aprovados.\n'
