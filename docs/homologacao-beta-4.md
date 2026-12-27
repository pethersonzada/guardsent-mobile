# Homologação beta.4

- [ ] Notificações: abrir ajustes com permissão negada, conceder, voltar, revogar e repetir; capturar stack trace sanitizado se houver crash (#38).
- [ ] Ajustes > Aparência > Início > Ajustes: preservar subseção, voltar à raiz e verificar rolagem (#39).
- [ ] Indicador: X vermelho sem proteção operacional, escudo verde somente com proteção operacional (#22).
- [ ] Assistente: adiar, fechar e reabrir; pendências continuam acessíveis (#64).
- [ ] Launcher: cancelar autenticação, autenticar, trocar launcher; testar sessão infantil e mudança externa (#68).
- [ ] Wallpaper estático e animado, contraste, transições e navegação (#69).
- [ ] Modo criança: configurar PIN, administrar proteção antes de preparar sessão, iniciar perfil e encerrar com autorização (#67).
- [ ] Compartilhamento, recentes, latência, reinício e consumo (#62, #70, #63).

CI não substitui homologação física. Não registrar conteúdo pessoal. Não publicar antes de validar assinatura, versão e testes do SHA final.

## Regressão de autenticação e compartilhamento

- [ ] Abrir compartilhamento de comprovante de teste para aplicativo protegido; autenticar e confirmar que o destino original permanece aberto, sem relançamento da atividade principal.
- [ ] Cancelar biometria, alternar rapidamente entre dois aplicativos protegidos e verificar que callbacks antigos não liberam a sessão nova.
- [ ] Girar a tela durante autenticação e repetir com credencial do Android.
- [ ] Conferir recentes antes e depois de autenticar; FLAG_SECURE protege janelas próprias, não garante ocultação de snapshots de terceiros.
- [ ] Verificar barras de sistema na sobreposição e na atividade de autenticação separadamente.
