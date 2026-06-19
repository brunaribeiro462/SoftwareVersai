# ARMONI_APP Android

App Android nativo do ARMONI migrado para Kotlin/XML.

## Gerar APK no Windows

Use o script portavel:

```powershell
.\build-apk.bat
```

O script usa, nesta ordem:

1. `JAVA_HOME`, se estiver configurado.
2. `java.exe` do `PATH`, se existir.
3. Um JDK instalado em locais comuns do Windows, incluindo o JDK embutido do Android Studio como fallback.

O APK debug fica em:

```text
app\build\outputs\apk\debug\app-debug.apk
```

Para build release:

```powershell
.\build-apk.bat -Variant Release
```

## Recomendacao de ambiente

Para maior portabilidade entre maquinas, instale um JDK 17 ou superior e configure:

```powershell
JAVA_HOME=C:\Program Files\Java\jdk-17
PATH=%JAVA_HOME%\bin;%PATH%
```

O projeto nao fixa `org.gradle.java.home` no `gradle.properties`, porque esse valor normalmente aponta para um caminho local de uma maquina especifica.
