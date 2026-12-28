# Treino Tracker

Aplicativo offline-first de acompanhamento de treinos de musculação, em PT-BR, para Android e Wear OS.

## Arquitetura

Projeto multi-módulo em Gradle Kotlin DSL. Plugins e dependências são declarados no Version Catalog
(`gradle/libs.versions.toml`); não escreva versões soltas nos `build.gradle.kts`.

| Módulo    | Tipo                | Namespace                           | minSdk | Responsabilidade |
|-----------|---------------------|-------------------------------------|--------|------------------|
| `:shared` | biblioteca Android  | `com.giuliano.treinotracker.shared` | 26     | Lógica, modelos e protocolo comuns aos dois apps |
| `:mobile` | aplicativo Android  | `com.giuliano.treinotracker.mobile` | 26     | App do celular (Compose Material 3, Room, Navigation) |
| `:wear`   | aplicativo Wear OS  | `com.giuliano.treinotracker.wear`   | 30     | App do relógio (Wear Compose) |

Todos usam `compileSdk`/`targetSdk` 35 e Java/Kotlin com target 17. `:mobile` e `:wear` dependem de
`:shared`; nunca dependem um do outro.

## Regra crítica: Wearable Data Layer

`:mobile` e `:wear` **DEVEM** usar:

1. exatamente o mesmo `applicationId = "com.giuliano.treinotracker"`;
2. a mesma assinatura (a mesma chave de release para os dois APKs/AABs).

Se qualquer um dos dois divergir, a Wearable Data Layer API (Google Play Services) não entrega dados
entre os apps em dispositivos reais, e a falha é silenciosa: o projeto compila normalmente.

- Os `namespace` são diferentes de propósito; o `applicationId` não pode ser.
- Não adicione `applicationIdSuffix` (nem em build types, nem em flavors) a só um dos módulos.
- A assinatura de release dos dois módulos vem do mesmo `keystore.properties` (ou das variáveis
  `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD`). Sem keystore, o build de release
  cai na chave de debug, só para CI; não distribua esses APKs. Keystore e senhas nunca vão para o git.
- Em debug, os dois APKs precisam ser gerados na mesma máquina (mesma `debug.keystore`).
- O `versionCode` do `:wear` usa a faixa `1_000_000+`, porque a Play Store exige códigos únicos entre
  os artefatos do mesmo pacote. Incremente os dois a cada release.
- Caminhos e capabilities da Data Layer ficam em `:shared` (`WearProtocolConstants.kt`); a versão do
  protocolo, em `SharedConstants.kt`.
  Mudanças incompatíveis no formato das mensagens incrementam `PROTOCOL_VERSION`.

## Banco de dados (Room)

A v1.0.0 já está instalada com o schema 1, e o celular guarda a única cópia do histórico
(`allowBackup="false"`). Uma mudança de entidade sem migração passa nos testes, que criam o banco do
zero, e derruba o app na atualização. Por isso:

- Não altere `mobile/schemas/**/1.json`: ele descreve o banco que está nos aparelhos.
- Ao mudar uma entidade, incremente `version` em `TreinoDatabase`, escreva a `Migration`, teste-a a
  partir do schema anterior com dados e versione o novo JSON gerado.
- Não use `fallbackToDestructiveMigration`: ele apaga o histórico em vez de migrar.

## Convenções de código

- **Kotlin idiomático**: `val` por padrão, `data class`/`sealed interface` para modelos e estados,
  sem `!!` onde houver alternativa segura.
- **UI**: Jetpack Compose. Material 3 no `:mobile`; Wear Compose Material no `:wear` (não use
  `androidx.compose.material3` no relógio).
- **Assincronia**: Coroutines e Flow; estado de tela exposto por `ViewModel` como `StateFlow`.
- **Persistência**: Room com KSP. Os schemas exportados ficam em `mobile/schemas/` e são versionados.
- **Serialização**: `kotlinx.serialization`.
- **Idioma**: interface 100% em PT-BR natural. Textos visíveis ficam em `res/values/strings.xml`.
- **Tema**: escuro, amigável a telas AMOLED (fundo preto puro).
- **Offline-first**: os dados locais são a fonte da verdade; nenhuma funcionalidade depende de rede.
- **Acabamento**: sem `TODO`, `FIXME` ou placeholders esquecidos.

## Ambiente

- JDK 17 e o Gradle Wrapper do repositório (8.10.2).
- Android SDK com `platforms;android-35` e `build-tools;34.0.0`.
- `local.properties` (ignorado pelo git) aponta o `sdk.dir`.
- As versões do catálogo formam um conjunto compatível. Atualize-as juntas e revalide tudo: AGP 8.7.x
  não funciona com Gradle 9.

## Validação

Comandos em PowerShell, executados na raiz. Todos devem terminar com exit code 0.

### Fase 0 (bootstrap)

```powershell
.\gradlew.bat tasks
.\gradlew.bat :shared:assemble :mobile:assembleDebug :wear:assembleDebug
```

### Fases seguintes

Além dos comandos da Fase 0, rode os testes unitários e o lint:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
```

Para validar só o módulo alterado:

```powershell
.\gradlew.bat :shared:testDebugUnitTest
.\gradlew.bat :mobile:testDebugUnitTest :mobile:assembleDebug
.\gradlew.bat :wear:testDebugUnitTest :wear:assembleDebug
```

Mudanças em `:shared` afetam os dois apps: nesse caso, valide tudo.

### `clean` no Windows

Depois do lint, o daemon do Gradle pode manter JARs abertos e o `clean` falhar com
`Unable to delete directory`. Pare o daemon antes:

```powershell
.\gradlew.bat --stop
.\gradlew.bat clean
```
