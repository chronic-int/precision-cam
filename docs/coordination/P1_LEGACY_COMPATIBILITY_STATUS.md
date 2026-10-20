# P1.9 — Estado de compatibilidade Android antiga

Data: 2026-10-20. Branch `p1/codex-camera-runtime`.

**minSdk 23 preservado. Compatibilidade física API 23–28: NOT RUN / UNVERIFIED.**
O proprietário não dispõe de um telefone antigo; isto não bloqueia o redesign nem
a preparação de investigação no aparelho moderno. Não se anuncia compatibilidade
universal com Android 6–9. Compilar com minSdk 23 não equivale a executar nesse SDK.

## Contratos preservados

- `com.precisioncam.app`, compile/target SDK 37, Java/JVM 17, dependências fixadas.
- CameraX 1.6.2, baseline Natural JPEG, capacidades independentes por câmara/geração.
- API 23–28 continua a exigir READ e WRITE concedidos para a publicação/validação
  legacy; concessão parcial conserva o JPEG privado e oferece SAF/recuperação.
- Sem permissão de armazenamento global em Android moderno; sem INTERNET, áudio
  ou localização. Os limites maxSdk existentes permanecem verificados no APK.
- ThermalState UNKNOWN em versões sem API térmica não se transforma em workload
  avançado seguro. Não se deduz temperatura/segurança a partir do modelo do telefone.
- A nova miniatura usa BitmapFactory, Matrix e ExifInterface, sem exigir API 28.
  O teste de ACTION_SET_PROGRESS usa a API apenas quando SDK >= 24.

## Finding API 28 que permanece OPEN

Histórico da implementação anterior: AVD Android 28/default/x86_64 em Windows/WHPX,
câmara emulada, capture/close com falha real no teste CameraRuntimeTest, timeouts
da fila HAL e posteriores tentativas sem conclusão. Uma tentativa de controlo
com a câmara stock encontrou um ANR de System UI. Isto não determina que a causa
seja exclusivamente a aplicação ou exclusivamente o emulador.

O teste independente de armazenamento, com JPEGs explicitamente sintéticos e
concessões READ/WRITE controladas, passou numa execução anterior. Esse resultado
não prova o percurso de sensor, o diálogo físico de permissões ou esta versão nova.
Ver [relatório histórico](P1_CODEX_IMPLEMENTATION_REPORT.md).

Reprodução recomendada, sempre em AVD descartável, com porta/serial explicitamente
seleccionados: arrancar Android 28/default/x86_64 sem snapshot, confirmar boot e
estabilidade do framework, instalar app e test APK com o mesmo certificado, executar
`CameraRuntimeTest` e depois `PhotoRepositoryTest` separadamente. Capturar apenas
diagnósticos técnicos sanitizados; limitar timeouts e não contar um processo
interrompido como PASS. Comparar com outro system image/API 28 e verificar a câmara
stock antes de atribuir causalidade. Uma tentativa num framework já bloqueado não
é um teste limpo da aplicação.

## Evidência desta entrega

Os resultados novos de JVM/Python/build/Lint e a execução de instrumentação
disponível estão no [relatório final](P1_PREMIUM_REDESIGN_REPORT.md), com o commit
correspondente. Os resultados antigos permanecem históricos.

Execução nova de armazenamento/feedback no AVD API 28, código
`e33f123d1c651594b347edcc2b7d3d23e16fb5a9`: **PASS**, 8 casos aprovados,
0 falhas, 2 excluídos por exigirem API >=29; 2,877s. READ/WRITE foram revogadas
antes da execução. Foi exercitada retenção privada com permissões ausentes/parciais,
publicação após concessão, recuperação de escrita e sanitização sem recompressão,
miniatura/orientação e privacidade do feedback. Os JPEGs de armazenamento eram
fixtures sintéticas. Não se executou o percurso de câmara API 28 nesta revisão:
**NOT RUN**, com o finding histórico ainda **OPEN**.

No AVD API 29 local, o conjunto final passou 11 casos e excluiu 1 caso legacy,
incluindo captura JPEG/publicação/troca/ciclo de vida e UI retrato/paisagem. Antes
desse passe houve ausência/inconsistência de câmaras, timestamps repetidos/inválidos
e timeouts JPEG; intermitência/causalidade permanecem **OPEN**. Não se deduz
compatibilidade física antiga destes resultados modernos.

| Plataforma | Estado físico desta entrega |
| --- | --- |
| API 23–28 | NOT RUN / UNVERIFIED; aparelho indisponível |
| API 29–35 | NOT RUN em hardware físico |
| API 36 / telefone anteriormente validado | NOT RUN nesta versão; telefone distante e em uso remoto |
| 16 KiB / outros OEMs / dobráveis | NOT RUN / UNVERIFIED |

As próximas acções são a comparação física moderna preparada no protocolo e a
reprodução legacy quando existir hardware/imagem estável. Não há alteração da
política de suporte nem aprovação implícita de release.
