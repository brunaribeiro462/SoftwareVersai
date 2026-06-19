# Leitor Conferencia

App Android simples para leitura e exibicao de codigos.

## Funcionalidade atual

- Campo para digitar codigo manualmente.
- Botao `Ler QRCode`.
- Botao `Ler codigo de barras`.
- Abre a camera.
- Le o codigo com ML Kit Barcode Scanning.
- Preenche o campo e exibe o valor lido.

O app ainda nao se comunica com a API do sistema web.

## APK gerado

Arquivo:

```text
android_leitor/app/build/outputs/apk/debug/app-debug.apk
```

Tambem foi copiado para:

```text
LeitorConferencia-debug.apk
```

## Build

O projeto reaproveita o Gradle Wrapper e configuracoes do `ANDROID_BASE`.

Para buildar pelo terminal:

```powershell
cd D:\TCC_BRUNA\android_leitor
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat assembleDebug
```

Ou abra `D:\TCC_BRUNA\android_leitor` no Android Studio e execute o build por la.
