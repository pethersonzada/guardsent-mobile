# Guardsent — Etapa 02.1

## Distribuição e assinatura persistente

O aplicativo é `com.guardsent.app`, versão base `0.2.0` / versionCode `2`. Atualize `versionName` e aumente `versionCode` em `app/build.gradle.kts` em toda release; o atualizador instala somente versionCodes maiores.

O workflow `.github/workflows/publish-release.yml` só publica em uma execução manual na branch `main`. Ele falha antes da compilação se faltar qualquer um destes repository Secrets:

- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

O arquivo keystore é decodificado apenas no diretório temporário do runner. Senhas são passadas ao Gradle como variáveis de ambiente e não são colocadas em argumentos, artefatos ou logs. O build local sem Secrets continua sendo unsigned para permitir `assembleRelease`; não distribua esse APK.

### Criar os Secrets pelo navegador móvel

Nenhuma chave ou senha foi criada/configurada por esta implementação. Antes de criar ou guardar a chave, o proprietário deve autorizar essa operação e escolher um ambiente confiável para gerá-la. Não envie keystore, senha ou conteúdo dos Secrets em issue, chat, commit ou PR.

1. Em um computador confiável ou ambiente GitHub Codespaces privado e controlado, use `keytool` para criar **uma única vez** `guardsent-release.jks` com alias `guardsent-release`. Use RSA de pelo menos 2048 bits e uma validade longa; deixe o `keytool` solicitar as senhas interativamente, sem incluí-las no comando.
2. Faça pelo menos duas cópias de backup criptografadas do keystore, em locais independentes e protegidos. Guarde alias e senhas em um gerenciador de senhas; teste periodicamente que o backup pode ser lido. Nunca versione o arquivo. Perder essa chave impede atualizações sobre as instalações existentes.
3. Codifique o arquivo em Base64 localmente (`base64 -w0 guardsent-release.jks`) e copie o valor diretamente para o formulário de Secret. Apague cópias temporárias e o conteúdo da área de transferência após configurar. O keystore e as senhas devem permanecer apenas com o proprietário e nos Secrets do repositório.
4. No navegador móvel, abra `github.com/pethersonzada/guardsent-mobile` → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**. Cadastre os quatro nomes acima, cada valor em seu Secret; `SIGNING_KEYSTORE_BASE64` recebe o Base64 completo. Somente administradores devem ter acesso de escrita a Actions/Secrets.
5. Confira apenas os nomes cadastrados (o GitHub não permite ler os valores de volta). Não execute publicação até confirmar o backup.

Use sempre o mesmo keystore, alias e credenciais. A chave não pode ser regenerada para uma nova versão. Se for perdida, usuários precisarão desinstalar o pacote e instalar uma distribuição assinada por outra chave; dados privados do app seriam removidos.

**Recuperação:** restaure uma cópia criptografada em ambiente confiável, confira o fingerprint SHA-256 do certificado contra uma release assinada existente e recodifique o mesmo arquivo Base64. Pela página móvel de Secrets, recrie/atualize os quatro valores antes da próxima publicação. Se perder apenas os Secrets, o backup restaura a continuidade; se perder a chave privada, nenhum Secret novo pode recuperar a identidade anterior.

### Publicar uma release

Depois de configurar e verificar os Secrets e fazer merge autorizado para `main`, abra **Actions → Publish signed Android release → Run workflow** no navegador móvel e confirme a execução. O workflow executa testes unitários, Lint, assina o APK, verifica pacote e assinatura, cria SHA-256, metadados e changelog, e publica esses arquivos como assets do GitHub Release. A publicação não acontece por push/CI. A tag `v<versionName>` deve ser única; um versionCode crescente precisa estar no commit de `main`.

## Atualizador integrado

- Consulta `https://api.github.com/repos/pethersonzada/guardsent-mobile/releases/latest` sem token.
- Confere package, tag, nomes e origem oficial dos assets, versão e checksum antes de apresentar/download.
- Baixa somente do caminho público oficial de Releases; exige o SHA-256 publicado, package `com.guardsent.app`, VersionCode superior e conjunto idêntico de certificados de assinatura.
- O Package Manager do Android verifica o conteúdo/assinatura APK. Antes de abrir o instalador oficial, o aplicativo repete a checagem de hash, package, versão e certificado contra o APK instalado.
- Downloads são gravados em cache privado. Cancelamento/interrupção remove o `.part`; uma falha permite tentar novamente. O Android exibe a confirmação normal de instalação e pode pedir para permitir instalações dessa origem.
- A verificação ao abrir o app é independente da preferência. WorkManager também verifica diariamente ou semanalmente quando conectado; o resultado é armazenado localmente e não há download/instalação automática.
- Apenas o pacote `updates` faz requests. O serviço de bloqueio e o restante do app não consultam rede e continuam funcionando offline.

### Instalação inicial e atualização

**Instalação inicial:** baixe o APK de uma GitHub Release oficial (`guardsent-vX.Y.Z.apk`) pelo navegador e confirme o SHA-256 disponibilizado. Abra o APK e autorize o instalador Android para essa origem. Um APK debug instalado anteriormente terá certificado diferente e não pode ser atualizado pela assinatura de distribuição: desinstale-o antes da primeira instalação assinada. A etapa 02 mantém seleção de apps apenas em memória, mas desinstalar remove preferências locais.

**Atualização:** abra Guardsent e entre em **Atualizações**. O app também verifica automaticamente ao iniciar. Veja versão/changelog, toque **Baixar atualização**, aguarde a validação e toque **Instalar atualização**. Se solicitado, habilite “Permitir desta origem” nas configurações do Android e repita a instalação. O instalador oficial mostra a confirmação; não existe instalação silenciosa. O Android preserva dados privados se assinatura e package forem compatíveis.

## Permissões e manifesto mesclado

- `android.permission.INTERNET`: necessário para a API pública do GitHub e assets do atualizador; não é usado pelo serviço de bloqueio.
- `android.permission.REQUEST_INSTALL_PACKAGES`: necessário para iniciar o instalador Android para um APK baixado pelo próprio app. O usuário ainda confirma a instalação e pode controlar “Permitir desta origem”.
- O manifesto mesclado no CI inclui `WAKE_LOCK` (execução do trabalho agendado), `ACCESS_NETWORK_STATE` (restrição `CONNECTED`), `RECEIVE_BOOT_COMPLETED` (restauração do agendamento após reinício) e `FOREGROUND_SERVICE` (permissão declarada pela infraestrutura WorkManager para workers em foreground; este atualizador não inicia um worker foreground). `com.guardsent.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` é interna do AndroidX Startup/WorkManager e não é uma permissão concedida ao usuário.
- `BIND_ACCESSIBILITY_SERVICE` continua sendo apenas a proteção de binding do serviço da etapa 02, não um `uses-permission` solicitado ao usuário. `queries` e FileProvider não são permissões. Não foram adicionadas permissões para overlay, uso de apps ou acesso a conteúdo.
- FileProvider é privado/exportado como `false` e concede URI apenas ao instalador. O acesso de rede não é necessário para bloquear apps; desligar a rede não altera a etapa 02.

## Riscos e limites

O checksum é publicado junto com o APK e não constitui uma raiz de confiança independente. A validação do certificado instalado protege contra um Release/asset trocado por outro pacote assinado com certificado diferente, mas a segurança depende da proteção do keystore e da conta GitHub. Não há assinatura por Play App Signing, atualização automática, bypass de confirmação Android ou notificação de sistema. GitHub API pode limitar requests anônimos; erro de rede é apresentado e pode ser repetido.

Não é possível comprovar em CI uma atualização real preservando dados no Galaxy A15. Isso depende de duas releases assinadas consecutivas com a mesma chave e de homologação física. Esta entrega prepara o atualizador e a publicação, mas não gera chave, não publica release e não fornece o segundo APK: tais ações exigem os Secrets e autorização explícita do proprietário.
