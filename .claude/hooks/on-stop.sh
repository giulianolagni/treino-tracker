#!/usr/bin/env bash
# Na nuvem, só deixa o Claude encerrar com scripts/check.sh verde. Desiste após 3 falhas seguidas.
[ "$CLAUDE_CODE_REMOTE" = "true" ] || exit 0
cd "$CLAUDE_PROJECT_DIR" || exit 2

if bash scripts/check.sh > /tmp/check.log 2>&1 < /dev/null; then rm -f /tmp/check.tries; exit 0; fi

tries=$(( $(cat /tmp/check.tries 2>/dev/null || echo 0) + 1 ))
echo "$tries" > /tmp/check.tries
if [ "$tries" -ge 3 ]; then
  rm -f /tmp/check.tries
  echo "Checks still failing after 3 tries; stopping anyway. See /tmp/check.log" >&2
  exit 0
fi

tail -n 80 /tmp/check.log | tail -c 8000 >&2
echo "Checks failed" >&2
exit 2
