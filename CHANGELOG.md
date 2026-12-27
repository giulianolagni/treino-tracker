# Changelog

Mudanças relevantes do projeto. O formato segue o [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/)
e as versões seguem o [Versionamento Semântico](https://semver.org/lang/pt-BR/).

## [Não lançado]

### Adicionado

- Link de apoio no Ko-fi na tela de Backup do celular, no README e no `FUNDING.yml`.
- Integração contínua com GitHub Actions: testes unitários, lint e build de debug.
- Este changelog.

## [1.0.0] - 2026-12-26

Primeira versão, para Android 8.0+ e Wear OS 3+.

### Adicionado

- App do celular com tela Início, execução de treino para uso com uma mão e cronômetro de descanso em
  serviço de primeiro plano.
- Gestão de fichas, histórico de sessões e gráficos de evolução.
- Backup em JSON, com envio opcional a um servidor próprio por HTTP.
- App Wear OS com sincronização bidirecional pela Wearable Data Layer.
- Armazenamento offline-first com Room.
- Assinatura de release compartilhada entre os dois apps e regras R8/ProGuard.

[Não lançado]: https://github.com/giulianolagni/treino-tracker/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/giulianolagni/treino-tracker/releases/tag/v1.0.0
