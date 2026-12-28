# Protocolo de medição de desempenho e proteção

Objetivo: reduzir custo de CPU, memória e bateria sem aumentar indevidamente a latência do bloqueio. Nenhuma economia percentual deve ser publicada sem dados de dispositivo real.

## Ambiente controlado

Registrar modelo, versão do Android, versão/build do Guardsent, modo de bateria, permissões, quantidade de apps protegidos, modo criança, brilho, rede e estado de carregamento. Repetir as mesmas condições na versão-base e na versão candidata. Reiniciar o aparelho entre rodadas, aguardar estabilização e executar pelo menos cinco repetições por cenário. Registrar mediana e pior caso, além de valores individuais.

## Cenários

1. Tela apagada por 30 minutos, serviço ativo, sem interações.
2. Tela ligada por 15 minutos, sem troca de aplicativo.
3. Alternar 30 vezes entre aplicativo livre e protegido; medir do evento de abertura até o overlay bloquear a interação.
4. Despertar a tela e abrir imediatamente um app protegido; verificar que o monitoramento retomou sem esperar o intervalo de reserva.
5. Desbloquear o keyguard e abrir app protegido, incluindo desbloqueio biométrico.
6. Revogar/restaurar acesso de uso e permissão de sobreposição; verificar recuperação e ausência de liberações indevidas.
7. Modo criança ativo com catálogo grande, instalação e remoção de aplicativos; verificar atualização de restrições.
8. Reiniciar o processo/serviço e testar recuperação após períodos longos com a tela apagada.

## Coleta com ADB

Substituir o identificador do aparelho quando houver mais de um conectado. Capturar as saídas com data, versão e cenário.

```bash
adb shell dumpsys meminfo com.guardsent.app
adb shell dumpsys cpuinfo
adb shell dumpsys batterystats --charged
adb shell dumpsys activity services com.guardsent.app
adb logcat -d -v threadtime
```

O consumo de bateria de um único aplicativo pode ser estimado de maneira imprecisa pelo Android. Preferir ensaios longos e comparação repetida, registrar ruído de processos externos e não converter diretamente frequência de polling em porcentagem de economia energética. Para latência, usar gravação de tela de alta taxa de quadros ou instrumentação de timestamps monotônicos em build de teste; não registrar conteúdo sensível de aplicativos protegidos.

## Critérios de aceite

- Nenhum caso de abertura de aplicativo protegido sem bloqueio nos cenários de regressão.
- Nenhuma sessão autenticada reutilizada após perda de permissão, apagamento de tela ou reinício do serviço.
- Comparação de P50/P95/pior latência, CPU, memória PSS e consumo estimado de bateria entre base e candidato.
- Ganhos só são considerados comprovados quando acompanhados de logs, metodologia e resultados reproduzíveis.
- Se a latência de bloqueio piorar ou ocorrer falha de proteção, reverter a alteração mesmo que CPU e bateria melhorem.

## Estado

Protocolo definido. Resultados de aparelho físico ainda pendentes. Os testes automatizados de CI e emulador não substituem esta homologação.
