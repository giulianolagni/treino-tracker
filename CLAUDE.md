# Treino Tracker

App offline-first de treinos de musculação, em PT-BR, para Android (`:mobile`) e Wear OS (`:wear`), com
código comum em `:shared`. Os dois apps dependem de `:shared` e nunca um do outro.

## Comandos

Em Windows (PowerShell), troque `./gradlew` por `.\gradlew.bat`.

```bash
bash scripts/check.sh                  # checagens do repo + testes unitários
./gradlew :mobile:testDebugUnitTest    # só um módulo
./gradlew lintDebug :mobile:assembleDebug :wear:assembleDebug
```

O CI também roda lint e os builds de debug e de release. Use JDK 17, como o CI. No Windows, se o `clean`
falhar com `Unable to delete directory`, rode `.\gradlew.bat --stop` antes: o daemon segura os JARs.

## Definição de pronto

- `bash scripts/check.sh` passa. Mudanças em recursos, manifestos ou Gradle também passam no lint e nos
  builds de debug, que o script não roda.
- Comportamento novo ou corrigido tem teste.
- O que só dá para provar em aparelho real (sincronização com o relógio, atualização por cima da
  v1.0.0) é informado como não verificado.

## Wearable Data Layer

O Google Play Services só entrega dados entre apps com o mesmo `applicationId`
(`com.giuliano.treinotracker`) e a mesma assinatura. Se um deles divergir, tudo compila e a
sincronização falha em silêncio.

- Os `namespace` são diferentes de propósito; o `applicationId` não pode ser. Não use
  `applicationIdSuffix`.
- A assinatura de release dos dois vem do mesmo `keystore.properties` ou das variáveis `KEYSTORE_*` e
  `KEY_*`. Sem keystore, o release cai na chave de debug: serve para CI, não para distribuir, porque
  não atualiza o app já instalado.
- Em debug, gere os dois APKs na mesma máquina, pois cada uma tem sua `debug.keystore`.
- O `versionCode` do `:wear` usa a faixa `1_000_000+`, porque a Play Store exige códigos únicos no mesmo
  pacote. Incremente os dois a cada release.
- Caminhos e capabilities ficam em `WearProtocolConstants.kt`. Celular e relógio atualizam em momentos
  diferentes, então mudança incompatível nas mensagens incrementa `PROTOCOL_VERSION`.

## Banco de dados (Room)

A v1.0.0 já está instalada com o schema 1, e o celular guarda a única cópia do histórico
(`allowBackup="false"`). Uma mudança de entidade sem migração passa nos testes, que criam o banco do
zero, e derruba o app na atualização. Por isso:

- Não altere `mobile/schemas/**/1.json`: ele descreve o banco que está nos aparelhos.
- Ao mudar uma entidade, incremente `version` em `TreinoDatabase`, escreva a `Migration`, teste-a a
  partir do schema anterior com dados e versione o novo JSON gerado.
- Não use `fallbackToDestructiveMigration`: ele apaga o histórico em vez de migrar.

## Convenções

- No `:wear`, use Wear Compose Material, não `androidx.compose.material3`: os componentes de celular não
  são feitos para tela redonda e pequena.
- Textos visíveis em PT-BR natural, em `res/values/strings.xml`. O app é todo em português.
- Fundo preto puro, para poupar bateria em telas AMOLED.
- Os dados locais são a fonte da verdade, e o treino funciona sem rede. A única exceção é o envio de
  backup por HTTP, opcional.
- Versões ficam em `gradle/libs.versions.toml` e formam um conjunto compatível: atualize-as juntas. O
  AGP 8.7.x não funciona com Gradle 9.
