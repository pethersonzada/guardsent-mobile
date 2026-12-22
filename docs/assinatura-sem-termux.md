# Assinatura permanente sem Termux

Este processo usa apenas o navegador do celular e o GitHub Actions. Execute **uma única vez**. A chave gerada será usada por todas as versões futuras. A perda da chave ou do backup impede atualizar instalações existentes com o mesmo pacote.

## Preparar credenciais no GitHub

1. Abra [Tokens de acesso](https://github.com/settings/personal-access-tokens/new) e crie um **fine-grained personal access token**, limitado ao repositório `pethersonzada/guardsent-mobile`, com permissão de repositório **Secrets: Read and write**. Defina expiração curta. Não envie o token por chat.
2. Abra [Secrets do repositório](https://github.com/pethersonzada/guardsent-mobile/settings/secrets/actions) e crie `SIGNING_BOOTSTRAP_TOKEN` com o token acima.
3. No mesmo local, crie `SIGNING_BACKUP_PASSPHRASE` com uma senha **única de pelo menos 20 caracteres**, guardada em um gerenciador de senhas. Essa senha será necessária para recuperar o backup. Não a envie pelo chat.

## Gerar e guardar a chave

4. Abra [Inicializar assinatura permanente](https://github.com/pethersonzada/guardsent-mobile/actions/workflows/initialize-signing.yml), selecione **Run workflow**, branch `main`, digite `CRIAR` e execute **uma única vez**.
5. Espere a execução ficar verde. Em **Artifacts**, baixe `guardsent-backup-assinatura-criptografado`. Guarde duas cópias do arquivo `.gpg` em locais independentes. **O artifact expira após 7 dias.** A senha do passo 3 precisa ser preservada separadamente.
6. Confirme em [Secrets do repositório](https://github.com/pethersonzada/guardsent-mobile/settings/secrets/actions) a existência de `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` e `SIGNING_KEY_PASSWORD`. O GitHub mostra os nomes, não os valores.
7. Exclua o secret `SIGNING_BOOTSTRAP_TOKEN` e revogue o token em [Tokens de acesso](https://github.com/settings/personal-access-tokens). Não execute novamente a inicialização.

## Publicar

8. Abra [Publicar release](https://github.com/pethersonzada/guardsent-mobile/actions/workflows/publish-release.yml), selecione branch `main`, digite `PUBLICAR` e execute. Aguarde a aprovação e consulte [Releases](https://github.com/pethersonzada/guardsent-mobile/releases).

**Segurança:** o backup contém a chave privada e sua senha, mas está criptografado com a senha escolhida no passo 3. O GitHub Actions não consegue garantir que o backup foi efetivamente salvo fora do GitHub; confirme as duas cópias antes de publicar. A configuração da assinatura é irreversível para instalações já distribuídas. Não compartilhe a senha, o backup ou o token.
