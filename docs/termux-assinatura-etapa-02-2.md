# Assinatura permanente: procedimento histórico substituído

O Guardsent já possui chave de distribuição. Não execute a antiga inicialização por GitHub Actions ou geração via Termux: isso poderia gerar uma chave incompatível e impedir atualizações. As instruções antigas continuam recuperáveis no histórico Git.

O procedimento atual está no [README](../README.md) e no [guia de credenciais e recuperação](credenciais-e-publicacao.md). Recupere e valide o keystore original antes de cadastrar os quatro nomes GUARDSENT_ANDROID_* no mesmo escopo das secrets legadas. Mantenha o backup cifrado e o certificado confiável. Não coloque passphrases, Base64 privado ou chaves em logs, chat ou arquivos versionados. O workflow de publicação exige CI, identidade de assinatura, versão e canal aprovados.
