# Estado Vibracional

Aplicativo Android para a prática diária do EV: avisa a hora, registra a nota de cada EV e mostra a sua evolução. Os registros ficam numa planilha Excel sua.

**[Baixar a versão mais recente](https://github.com/edugouget/Estado-Vibracional/releases/latest)** · Android 10 ou mais novo

![Tela de registro e edição de um EV](imagens/registrar.png)

## O que o app faz

- **Registro:** nota de 0 a 4, com data, hora e comentário opcional.
- **Alarmes:** de 1 a 100 EVs por dia (o padrão é 20), distribuídos entre a hora de início e a final.
- **Tipo de aviso:** notificação curta ou alarme que só para quando você desliga, com o som que você escolher.
- **Resumo:** melhores e piores horários, dias da semana e datas, com gráficos.
- **Planilha editável:** o que você muda no Excel ou no Google Planilhas volta para o app.

| Nota | Significado |
|---|---|
| 0 | Tentei instalar o EV, mas não senti nada. |
| 1 | Percebi a energia circular com dificuldade. |
| 2 | Percebi a energia circular com facilidade. |
| 3 | Percebi o EV. |
| 4 | Percebi o EV intensamente. |

![Tela de alarmes e alarme tocando](imagens/alarmes.png)

![Resumo e gráficos](imagens/resumo.png)

## Instalar

1. Baixe o arquivo `.apk` do release no celular.
2. Toque nele e autorize a instalação.
3. Na primeira abertura, escolha onde guardar a planilha: no Google Drive ou no celular.

Para atualizar, instale por cima. Não desinstale a versão antiga: isso apaga os registros guardados no app.

![Escolha da planilha no primeiro uso](imagens/primeiro-uso.png)

O passo a passo completo está no [manual em PDF](Manual%20do%20app%20Estado%20Vibracional.pdf).

## Converter a planilha Conecta EV

A planilha Conecta EV não funciona direto no app. O script abaixo cria uma cópia no formato certo e não altera a original. Ele só precisa do Python 3.

```bash
python3 converter_conecta_ev.py "Conecta EV 2026-09.xlsx"
```

Depois, no app, escolha **Já tenho uma planilha** (no primeiro uso ou em **Histórico**, **Vincular**) e abra o arquivo criado.

Notas sem hora ficam de fora e são listadas na tela. Para estimar o horário pelos vizinhos, acrescente `--sem-hora estimar`.

## Compilar

O projeto Android está na pasta `EstadoVibracional`, em Kotlin com Jetpack Compose. Ele precisa do Android SDK 37.2 e de um JDK; foi compilado com o JDK 26.

```bash
cd EstadoVibracional
./gradlew testDebugUnitTest assembleRelease
```

O APK sai em `app/build/outputs/apk/release/`, assinado com a chave de teste do computador que compilou. Um APK assinado com outra chave não instala por cima do anterior.

A versão segue o formato A.B.C, explicado em [`versao.properties`](EstadoVibracional/versao.properties).

## Autor

© 2027 Eduardo Gouget
