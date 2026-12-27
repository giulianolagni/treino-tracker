# Treino Tracker

Acompanhamento de treinos de musculação para **Android** e **Wear OS**, em português. Funciona offline
e o relógio controla o treino junto com o celular.

[![CI](https://github.com/giulianolagni/treino-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/giulianolagni/treino-tracker/actions/workflows/ci.yml)
![Versão](https://img.shields.io/badge/vers%C3%A3o-1.0.0-blue)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Wear OS 3+](https://img.shields.io/badge/Wear%20OS-3%2B-4285F4?logo=wearos&logoColor=white)
![Kotlin 2.0.21](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/giulianochiochetta)

## Recursos principais

- **Offline-first:** os dados ficam no celular e são a fonte da verdade. Nada depende de internet.
- **Feito para usar com uma mão:** ajustes de carga e repetições e conclusão de série em poucos toques.
- **Tema escuro AMOLED:** fundo preto puro.

### Celular

| Tela | O que faz |
|------|-----------|
| **Início** | Mostra o treino de hoje (ou o próximo), retoma um treino em andamento, resume a última sessão e permite iniciar outros dias da rotina. |
| **Execução** | Séries com carga e repetições, referência da última vez, destaque quando você supera a marca, séries extras e, ao final, resumo com duração, volume, comparação e recordes pessoais. |
| **Cronômetro de descanso** | Roda em um serviço em primeiro plano, com notificação, -15s/+15s e pular. |
| **Fichas** | Cria e edita dias e exercícios, reordena, desativa fichas, arquiva e restaura exercícios. |
| **Histórico** | Sessões concluídas e gráficos de evolução (carga máxima, 1RM estimado e volume total) desenhados em Canvas. |
| **Backup** | Exporta e importa JSON e, opcionalmente, envia o backup a um servidor seu por HTTP. |

### Relógio (Wear OS)

Inicia o treino do dia, mostra a série atual, ajusta carga e repetições, conclui a série e controla o
descanso (+15s e pular). O relógio **depende do app do celular**: comandos e estado trafegam pela
Wearable Data Layer API.

## Estrutura e stack

Kotlin, Jetpack Compose (Material 3 no celular, Wear Compose no relógio), Room, Coroutines/Flow,
`kotlinx.serialization` e Wearable Data Layer. Projeto multi-módulo em Gradle Kotlin DSL, com dependências no Version Catalog
(`gradle/libs.versions.toml`).

| Módulo | Tipo | minSdk | Responsabilidade |
|--------|------|--------|------------------|
| `:shared` | biblioteca Android | 26 | Modelos, regras de progressão, backup e protocolo celular ↔ relógio |
| `:mobile` | app Android | 26 | Interface (Compose Material 3), Room, Navigation, cronômetro |
| `:wear` | app Wear OS | 30 | Interface do relógio (Wear Compose) |

`:mobile` e `:wear` dependem de `:shared` e nunca um do outro.

## Como compilar e rodar

Requisitos: JDK 17, Android SDK com `platforms;android-35` e `build-tools;34.0.0`, e um
`local.properties` com `sdk.dir`. Os comandos são para PowerShell, na raiz do projeto.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
.\gradlew.bat :mobile:assembleRelease :wear:assembleRelease
```

Os APKs saem com nomes genéricos. Para distribuí-los com a versão no nome, copie-os:

```powershell
Copy-Item mobile\build\outputs\apk\release\mobile-release.apk treino-tracker-mobile-v1.0.0.apk
Copy-Item wear\build\outputs\apk\release\wear-release.apk treino-tracker-wear-v1.0.0.apk
```

### Assinatura de release

Crie o keystore uma única vez (o `keytool` pede a senha):

```powershell
New-Item -ItemType Directory -Force keystore
keytool -genkeypair -keystore keystore\release.jks -alias treino-tracker -keyalg RSA -keysize 2048 -validity 10000
```

E grave `keystore.properties` na raiz, em UTF-8 **sem BOM** (ou ASCII):

```properties
storeFile=keystore/release.jks
storePassword=SUA_SENHA
keyAlias=treino-tracker
keyPassword=SUA_SENHA
```

Como alternativa (CI), use as variáveis de ambiente `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`
e `KEY_PASSWORD`, que têm prioridade sobre o arquivo. Caminhos relativos partem da raiz do projeto.

Se o keystore ou algum dos valores faltar, o build avisa e **assina com a chave de debug**. Isso serve
para validar em CI, não para distribuir.

> **Faça backup de `keystore/release.jks` e `keystore.properties` fora do repositório.** Os dois são
> ignorados pelo git. Sem a mesma chave, não é possível atualizar um app já instalado.

## Mesma assinatura e mesmo `applicationId`

A Wearable Data Layer API só entrega dados entre apps que tenham:

1. o mesmo `applicationId` (`com.giuliano.treinotracker`); e
2. a mesma chave de assinatura.

Se um dos dois divergir, tudo compila e instala, mas a sincronização **falha em silêncio**. Gere os
dois APKs com o mesmo keystore (em debug, na mesma máquina). O `versionCode` do relógio usa a faixa
`1000000+` para não colidir com o do celular.

## Instalação

> **Vindo de uma versão de debug?** O Android não atualiza um app assinado com outra chave: é preciso
> desinstalar antes, o que **apaga os dados**. Exporte um backup JSON primeiro e importe depois.

### No celular

- **APK direto:** copie `treino-tracker-mobile-v1.0.0.apk` para o celular, abra o arquivo e autorize a
  instalação de fontes desconhecidas.
- **Via ADB** (com a Depuração USB ativada):

  ```powershell
  adb install treino-tracker-mobile-v1.0.0.apk
  ```

  Com mais de um aparelho conectado, use `adb -s <serial> install ...` (veja `adb devices`).

### No Galaxy Watch via ADB Wi-Fi

O relógio e o computador precisam estar na mesma rede Wi-Fi. O `adb` faz parte do
`platform-tools` do Android SDK.

1. **Ative as opções do desenvolvedor:** no relógio, abra *Configurações > Sobre o relógio >
   Informações de software* e toque várias vezes em *Versão do software*.
2. Em *Configurações > Opções do desenvolvedor*, ative **Depuração ADB** e **Depuração por Wi-Fi**
   (ou *Depuração sem fio*).
3. Dentro de *Depuração sem fio*, toque em **Parear novo dispositivo**. O relógio mostra um endereço
   `IP:porta` e um código de 6 dígitos.
4. No computador, pareie com esse endereço e digite o código:

   ```powershell
   adb pair <ip:porta-de-pareamento>
   ```

5. Volte à tela *Depuração sem fio* e anote o `IP:porta` principal. **A porta é diferente** da usada no
   pareamento.

   ```powershell
   adb connect <ip:porta>
   adb devices
   ```

6. Instale o app do relógio:

   ```powershell
   adb -s <ip:porta> install treino-tracker-wear-v1.0.0.apk
   ```

7. Ao terminar, desligue a depuração no relógio para poupar bateria.

Os nomes dos menus podem variar conforme a versão do Wear OS e do One UI Watch.

## Backup HTTP (opcional)

Na tela **Backup**, informe a URL (`http://` ou `https://`) e, se quiser, um token. Com `http://`, o
token e os dados trafegam sem criptografia do app; use apenas em rede confiável ou em uma VPN como o
Tailscale.

Quando há token, todas as requisições levam `Authorization: Bearer <token>`. Redirecionamentos não são
seguidos.

### Testar Conexão

O app envia `HEAD`. Se o servidor responder `405` ou `501`, tenta `GET`. Se o `GET` também responder
`405` ou `501`, o endpoint é considerado acessível (só aceita `POST`).

| Resposta | Resultado no app |
|----------|------------------|
| `2xx` | Sucesso |
| `401` ou `403` | Token recusado |
| Outros códigos | Erro, com o código |
| Sem resposta | Falha de conexão |

### Enviar Backup

```http
POST /backup HTTP/1.1
Content-Type: application/json
Authorization: Bearer <token>
```

Responda com `2xx` para confirmar o recebimento. Exemplo de corpo:

```json
{
  "schemaVersion": 1,
  "exportedAtEpochMs": 1767225600000,
  "workoutDays": [
    {
      "id": 1,
      "dayOfWeek": 1,
      "name": "Peito e Tríceps",
      "description": "",
      "orderIndex": 0,
      "isActive": true
    }
  ],
  "exercises": [
    {
      "id": 1,
      "workoutDayId": 1,
      "name": "Supino reto",
      "muscleGroup": "Peito",
      "targetSets": 4,
      "minReps": 8,
      "maxReps": 12,
      "defaultRestSeconds": 90,
      "weightIncrementKg": 2.5,
      "orderIndex": 0,
      "isArchived": false
    }
  ],
  "sessions": [
    {
      "id": 1,
      "workoutDayId": 1,
      "workoutDayName": "Peito e Tríceps",
      "startedAtEpochMs": 1767220000000,
      "finishedAtEpochMs": 1767223600000,
      "notes": ""
    }
  ],
  "setLogs": [
    {
      "id": 1,
      "sessionId": 1,
      "exerciseId": 1,
      "exerciseName": "Supino reto",
      "setNumber": 1,
      "weightKg": 60.0,
      "reps": 10,
      "isCompleted": true,
      "completedAtEpochMs": 1767220300000,
      "restSeconds": 90
    }
  ]
}
```

`dayOfWeek` vai de 1 (segunda) a 7 (domingo). `finishedAtEpochMs` nulo indica treino em andamento. A
importação substitui todos os dados locais, por isso um arquivo incompleto é recusado.

## Histórico de versões

Veja o [CHANGELOG.md](CHANGELOG.md).

## Apoie o projeto

Se o Treino Tracker ajuda nos seus treinos, considere apoiar o desenvolvimento com um café.

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/giulianochiochetta)
