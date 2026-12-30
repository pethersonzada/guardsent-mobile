# Credenciais, assinatura e publicação

Kotlin/Compose offline, PR obrigatório; publicar apenas pré-releases públicas experimentais autorizadas, conferir identidade de assinatura com release anterior.

## Padrão de nomes

Use `GUARDSENT_<FINALIDADE>` em GitHub Actions, maiúsculas e sublinhados. Segredos de autenticação, keystore privado, senhas e chaves privadas ficam em Secrets. Certificados públicos SHA-256 e configurações não sensíveis ficam em Variables quando o contrato do workflow permitir. O nome da variável interna de processo (por exemplo, EXPO_PUBLIC_API_URL ou KEYSTORE_B64) não é renomeado por conveniência.

## Migração aditiva

| Referência legada | Referência canônica |
| --- | --- |
| `secrets.SIGNING_KEYSTORE_BASE64` | `secrets.GUARDSENT_ANDROID_KEYSTORE_BASE64` |
| `secrets.SIGNING_STORE_PASSWORD` | `secrets.GUARDSENT_ANDROID_KEYSTORE_PASSWORD` |
| `secrets.SIGNING_KEY_ALIAS` | `secrets.GUARDSENT_ANDROID_KEY_ALIAS` |
| `secrets.SIGNING_KEY_PASSWORD` | `secrets.GUARDSENT_ANDROID_KEY_PASSWORD` |

Durante a transição, o workflow seleciona a referência canônica não vazia e usa a legada como fallback. Cadastre os novos nomes no mesmo escopo da origem (repositório ou environment protegido); não mova secrets para um escopo mais amplo. Não remova nem revogue o nome antigo enquanto não houver backup testado e validação do fluxo novo. Nenhuma mudança no material criptográfico é necessária para renomear.

Referências ativas mantidas: `secrets.GUARDSENT_RELEASE_TOKEN`. Esta relação é a leitura do código revisado, não um inventário administrativo dos valores.

Nome do certificado público no cofre: `GUARDSENT_ANDROID_CERT_SHA256`. O pin público é complementar à obrigatória comparação com a release anterior.

## Backup e recuperação

Cofre local do proprietário: `Documents/Assinaturas/Guardsent/guardsent-mobile/`. Preservar o keystore original e seu alias, senha, certificado público, checksum e metadados de origem/escopo. Cifrar credenciais com o certificado de recuperação do proprietário; guardar a chave privada de recuperação e a senha separadamente. Não versionar ou imprimir valores; não executar exportação genérica de secrets; obter credenciais no provedor original ou cadastrar substitutas com menor privilégio quando não houver valor recuperável. Verificar a decifragem em ambiente independente antes de aposentar a credencial anterior. GitHub não disponibiliza valor plaintext das Actions secrets por API. Um inventário de nomes não é um backup dos valores.

## Publicação

Seguir o README, workflows ativos e gates do repositório. Não criar workflow de publicação alternativo sem justificativa, não usar artefato debug ou chave descartável como release, não contornar CI, pin, checksum, versionCode, aprovação ou restrição de canal. Registrar SHA aprovado, versão, código, certificado público, artefato, checks e destino. Nenhum token no histórico, no changelog, em issues ou logs.
