# Revisão

- **Grave** é o que perde ou corrompe o histórico, derruba o app ao atualizar da v1.0.0, quebra em silêncio a sincronização celular ↔ relógio ou vaza keystore, senha ou token de backup.
- Room: entidade alterada exige nova `version`, `Migration` e teste. `1.json` não muda, e `fallbackToDestructiveMigration` é grave.
- Data Layer: `applicationId` e assinatura iguais nos dois apps. Mensagem incompatível exige novo `PROTOCOL_VERSION`.
- Backup: JSON exportado por versões antigas continua importável, e arquivo incompleto é recusado antes de apagar dados.
- Todo achado cita arquivo e linha e descreve o cenário concreto da falha. Sem evidência, não relate.
- Se um bug segue um padrão, procure as outras ocorrências e relate tudo em um só achado.
- Ignore `mobile/schemas/` gerado (exceto mudança no `1.json`), o Gradle Wrapper e o que o CI já cobre.
- Style and naming are a Nit. Report five of those at most.
