# Guardsent 02.2: assinatura no Android (Termux)

A etapa 02.2 prepara assinatura, **não cria credenciais nem publica releases**. A chave de distribuição precisa ser única, persistente e mantida sob controle do proprietário. Execute este roteiro somente após autorizar pessoalmente a geração.

## 1. Termux e keystore (execução local, sem enviar credenciais)

Instale Termux de uma fonte oficial [F-Droid](https://f-droid.org/packages/com.termux/) ou do [projeto Termux](https://github.com/termux/termux-app). Não misture instalações de origens diferentes. No Termux:

```sh
pkg update && pkg upgrade
pkg install openjdk-17 coreutils gnupg
mkdir -p "$HOME/guardsent-private"
chmod 700 "$HOME/guardsent-private"
cd "$HOME/guardsent-private"
keytool -genkeypair -v -keystore guardsent-release.jks \
  -storetype PKCS12 -alias guardsent-release \
  -keyalg RSA -keysize 3072 -validity 10000 \
  -dname "CN=Guardsent Release, O=Guardsent"
chmod 600 guardsent-release.jks
keytool -list -v -keystore guardsent-release.jks -alias guardsent-release
```

**Não digite senhas em argumentos.** O `keytool` solicitará as senhas interativamente. Escolha segredos fortes, diferentes de outras contas. Anote alias, impressão SHA-256 do certificado e senhas em gerenciador protegido. A chave deve continuar a mesma para 0.2.0, 0.2.1 e todas as próximas versões. O certificado gerado tem validade aproximada de 27 anos; planeje rotação bem antes de expirar.

## 2. Backup criptografado

Crie duas cópias independentes, protegidas por passphrase de backup distinta das senhas de assinatura:

```sh
cd "$HOME/guardsent-private"
gpg --symmetric --cipher-algo AES256 --output guardsent-release.jks.gpg guardsent-release.jks
chmod 600 guardsent-release.jks.gpg
sha256sum guardsent-release.jks.gpg
```

O GPG pedirá a passphrase interativamente. Copie **somente** `guardsent-release.jks.gpg` para dois locais privados e independentes, usando o seletor de arquivos Android; nunca faça commit, não anexe a issues e não cole conteúdo no chat. Teste a recuperação em ambiente protegido com `gpg --decrypt -o restaurado.jks guardsent-release.jks.gpg` e compare `sha256sum` do arquivo restaurado com o original; remova o arquivo de teste em seguida. Perda da keystore impede atualização de instalações assinadas com ela.

## 3. Secrets pelo navegador móvel

No Termux, para preparar o Base64 da keystore local:
```sh
cd "$HOME/guardsent-private"
base64 -w 0 guardsent-release.jks > keystore-base64.txt
chmod 600 keystore-base64.txt
```

Abra no navegador **GitHub → repositório → Settings → Secrets and variables → Actions → New repository secret**. Registre exatamente:

- `SIGNING_KEYSTORE_BASE64`: conteúdo completo de `keystore-base64.txt`.
- `SIGNING_STORE_PASSWORD`: senha do armazenamento.
- `SIGNING_KEY_ALIAS`: `guardsent-release` (ou o alias efetivamente escolhido).
- `SIGNING_KEY_PASSWORD`: senha da chave.

Use copiar/colar somente em ambiente privado e limpe a área de transferência depois. Não poste valores em chat, issues, PRs ou logs. Depois de criar os quatro Secrets, remova o arquivo temporário: `rm -f "$HOME/guardsent-private/keystore-base64.txt"`. Mantenha o JKS original no armazenamento privado do Termux, com backup criptografado separado. GitHub não mostra valores de Secrets posteriormente.

## 4. Controle de publicação

O workflow de publicação só deve ser executado após merge **autorizado** da branch do PR #1 na `main`, backup confirmado e Secrets configurados. Na ação manual, digite exatamente `PUBLICAR` no campo de confirmação; isso efetivamente cria uma release pública, portanto requer autorização explícita distinta desta etapa.

**0.2.0**: `versionName=0.2.0`, `versionCode=2`, tag `v0.2.0`, APK `guardsent-v0.2.0.apk`.

**0.2.1**: em commit posterior, `versionName=0.2.1` e `versionCode=3`; revisar changelog e repetir o mesmo workflow com a **mesma** keystore e certificado. Não criar tag/release se a anterior não foi homologada. O fluxo impede regressão de VersionCode, tag duplicada e mudança de certificado, quando existe release anterior verificável.

**Primeira instalação assinada:** APK debug usa certificado diferente. Se houver versão debug instalada no Galaxy A15, é necessário desinstalá-la antes de instalar a versão assinada, após salvaguardar quaisquer dados locais desejados. A atualização de 0.2.0 para 0.2.1 exige instalação assinada com a mesma chave.

## 5. Homologação física necessária

Instalar 0.2.0 assinado, confirmar `com.guardsent.app`, certificado e serviços de acessibilidade. Quando houver release autorizada 0.2.1 assinada com a mesma chave, verificar detecção pelo atualizador, checksum, confirmação de instalação pelo instalador oficial, preservação dos dados e impossibilidade de downgrade. Testar redirecionamento, conexão lenta, sem rede, tela bloqueada, WorkManager após reinício, ativação/desativação do serviço de acessibilidade e overlay sobre app não essencial.

As versões não serão publicadas nesta preparação. O tempo de execução de WorkManager é oportunista, sujeito a Doze e otimizações de bateria da One UI.
