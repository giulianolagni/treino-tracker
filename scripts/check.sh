#!/usr/bin/env bash
# Checagem rápida, usada pelo CI e pelo Stop hook: regras do repo e testes unitários.
# Ficam só no CI, por serem lentos: lintDebug, assembleDebug e assembleRelease.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2

failures=()
fail() { failures+=("$1"); }

finish() {
  echo
  if [ "${#failures[@]}" -eq 0 ]; then
    echo "OK: todas as checagens passaram."
    exit 0
  fi
  echo "FALHAS (${#failures[@]}):"
  printf ' - %s\n' "${failures[@]}"
  exit 1
}

# Data Layer: applicationId diferente compila, mas a sincronização para em silêncio.
for module in mobile wear; do
  grep -qE '^[[:space:]]*applicationId = "com\.giuliano\.treinotracker"[[:space:]]*$' "$module/build.gradle.kts" ||
    fail "$module/build.gradle.kts: applicationId deve ser com.giuliano.treinotracker"
  if grep -n 'applicationIdSuffix' "$module/build.gradle.kts"; then
    fail "$module/build.gradle.kts: applicationIdSuffix quebra a Data Layer"
  fi
done

if grep -nE 'project\(":(mobile|wear)"\)|projects\.(mobile|wear)' {shared,mobile,wear}/build.gradle.kts; then
  fail "Nenhum módulo pode depender de :mobile ou :wear"
fi

if grep -rnE '(androidx|libs)\.compose\.material3' wear/build.gradle.kts wear/src; then
  fail ":wear deve usar Wear Compose Material, não material3"
fi

# Erro estrutural: não vale esperar o Gradle.
[ "${#failures[@]}" -eq 0 ] || finish

./gradlew testDebugUnitTest --continue --console=plain || fail "Testes unitários (./gradlew testDebugUnitTest)"

# Depois do Gradle, porque o Room reescreve o JSON ao compilar.
schemas=mobile/schemas/com.giuliano.treinotracker.mobile.data.local.TreinoDatabase
if [ "$(git hash-object "$schemas/1.json")" != "81ce6f14ccc6fdf8b981b3bb5611d5b2e088520a" ]; then
  fail "$schemas/1.json mudou: é o banco da v1.0.0. Restaure-o, incremente a versão e escreva uma Migration"
fi
if [ "${CI:-}" = "true" ] && [ -n "$(git status --porcelain -- mobile/schemas)" ]; then
  git status --short -- mobile/schemas
  fail "mobile/schemas/ difere do commit: versione o schema gerado pelo build"
fi

finish
